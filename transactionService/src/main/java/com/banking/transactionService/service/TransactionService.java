package com.banking.transactionService.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import com.banking.transactionService.client.AccountServiceClient;
import com.banking.transactionService.dto.TransactionResponse;
import com.banking.transactionService.dto.TransferRequest;
import com.banking.transactionService.entity.Transaction;
import com.banking.transactionService.entity.TransactionStatus;
import com.banking.transactionService.entity.TransactionType;
import com.banking.transactionService.event.TransactionCompletedEvent;
import com.banking.transactionService.event.TransactionInitiatedEvent;
import com.banking.transactionService.repository.TransactionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service 
@Slf4j 
@RequiredArgsConstructor 
public class TransactionService {
    private final TransactionRepository transactionRepository;
    private final AccountServiceClient accountServiceClient;
    private final KafkaTemplate <String, Object> kafkaTemplate;
    private final RedisTemplate <String, String> redisTemplate;

    private static final String TRANSACTION_INITIATED_TOPIC = "transaction.initiated";
    private static final String TRANSACTION_COMPLETED_TOPIC = "transaction.completed";
    private static final String TRANSACTION_REFUNDED_TOPIC = "transaction.refunded";
    private static final String FRAUD_DETECTED_TOPIC = "fraud.detected";

    // Saga Step 1: Initiate Transfer
    // Deduct Money from Sender via Feing Client
    // Saves Transaction as PROCESSING
    // publish the event to Kafka to Detect Fraud
    // return

    public TransactionResponse transfer(TransferRequest request) {
        log.info("SAGA START -> Transfer: {} --> {}, amount: {}",
            request.getSenderAccountNumber(),
            request.getReceiverAccountNumber(),
            request.getAmount()
        );

        // Saga Step 1: Deduct from sender
        accountServiceClient.deductBalance(
            request.getSenderAccountNumber(),
            request.getAmount()
        );

        Transaction transaction = new Transaction();
        transaction.setSenderAccountNumber(request.getSenderAccountNumber());
        transaction.setReceiverAccountNumber(request.getReceiverAccountNumber());
        transaction.setAmount(request.getAmount());
        transaction.setType(TransactionType.TRANSFER);
        transaction.setStatus(TransactionStatus.PROCESSING);
        transaction.setDescription(request.getDescription());
        transaction.setReferenceNumber(UUID.randomUUID().toString());

        Transaction savedTransaction = transactionRepository.save(transaction);
        log.info("Transaction saved as PROCESSING: {}", savedTransaction.getId());

        // Saga Step 2: Publish for Fraud Check
        TransactionInitiatedEvent event = new TransactionInitiatedEvent(
            savedTransaction.getId(),
            savedTransaction.getSenderAccountNumber(),
            savedTransaction.getReceiverAccountNumber(),
            savedTransaction.getAmount(),
            savedTransaction.getDescription()
        );

        // kafkaTemplate.send() parameters = (kafka topic name where event will be sent to, transaction id, the event itself)
        kafkaTemplate.send(TRANSACTION_INITIATED_TOPIC, savedTransaction.getId(), event);
        log.info("Saga Step 2 - TransactionInitiatedEvent published: {}", savedTransaction.getId());

        return mapToResponse(savedTransaction);
    }

    private TransactionResponse mapToResponse(Transaction transaction) {
        TransactionResponse response = new TransactionResponse();
        response.setId(transaction.getId());
        response.setSenderAccountNumber(transaction.getSenderAccountNumber());
        response.setReceiverAccountNumber(transaction.getReceiverAccountNumber());
        response.setAmount(transaction.getAmount());
        response.setType(transaction.getType());
        response.setStatus(transaction.getStatus());
        response.setDescription(transaction.getDescription());
        response.setFailureReason(transaction.getFailureReason());
        response.setReferenceNumber(transaction.getReferenceNumber());
        response.setCreatedAt(transaction.getCreatedAt());
        response.setCompletedAt(transaction.getCompletedAt());
        return response;
    }

    public TransactionResponse getTransaction(String transactionId) {
        return mapToResponse(
            transactionRepository
            .findById(transactionId)
            .orElseThrow(() -> new RuntimeException("Transaction Not Found: " + transactionId))
        );
    }

    public List<TransactionResponse> getTransactionHistory(String accountNumber) {
        return transactionRepository.
                findBySenderAccountNumberOrderByCreatedAtDesc(accountNumber)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public TransactionResponse verifyOTP(String transactionID, String otp) {
        log.info("OTP verfication for the transaction: {}", transactionID);

        Transaction transaction = transactionRepository.findById(transactionID)
        .orElseThrow(()-> new RuntimeException(
            "Transaction not Found: " + transactionID 
        ));

        String otpKey = "verification:otp" + transactionID;
        String storedOtp = redisTemplate.opsForValue().get(otpKey);

        if(storedOtp == null) {
            // OTP EXPIRED
            log.warn("OTP Expired for transaction {}", transactionID);
            compensateTransaction(transaction, "OTP expired - Transaction Cancelled and Amount Refunded");
            return mapToResponse(transaction);
        }

        if(!storedOtp.equals(otp)) {
            // BLOCK ACCOUNT AND REFUND
            log.warn("Wrong OTP - Blocking Account and Refunding: {}", transactionID);
            redisTemplate.delete(otpKey);
            blockAccountAndCompensate(
                transaction,
                """
                Wrong OTP entered - Transaction Cancelled,
                Account Blocked for Security
                """
            );
            return mapToResponse(transaction);
        }

        // OTP correct - Complete Transaction
        log.info("OTP verified, Completing Transaction: {}", transactionID);
        redisTemplate.delete(otpKey);
        completeTransaction(transaction);
        return mapToResponse(transaction);

    }

    private void compensateTransaction(Transaction transaction, String reason) {
        log.warn(
            "SAGA COMPENSATION - refunding: {}, amount: {}",
            transaction.getSenderAccountNumber(),
            transaction.getAmount()
        );

        // CREDIT MONEY BACK TO SENDER SYNCHRONOUSLY
        accountServiceClient.creditBalance(
            transaction.getSenderAccountNumber(),
            transaction.getAmount()
        );

        transaction.setStatus(TransactionStatus.FLAGGED);
        transaction.setFailureReason(
            reason + " - SAGA Compensation Executed, amount Refunded at " + LocalDateTime.now() 
        );
        transactionRepository.save(transaction);

        // PUBLISH the REFUND event in Kafka
        Map <String, Object> refundEvent = new HashMap<>();
        refundEvent.put("transactionId", transaction.getId());
        refundEvent.put("senderAccountNumber", transaction.getSenderAccountNumber());
        refundEvent.put("amount", transaction.getAmount());
        refundEvent.put("reason", reason);

        kafkaTemplate.send(TRANSACTION_REFUNDED_TOPIC, transaction.getId(), refundEvent);
        log.info(
            """
            SAGA COMPENSATION COMPLETE - {} refunded to {}
            """,
            transaction.getAmount(),
            transaction.getSenderAccountNumber()
        );

    }

    private void blockAccountAndCompensate(Transaction transaction, String reason) {
        // Publish fraud.detected -> Account Service WILL Block Account
        Map <String, Object> fraudEvent = new HashMap<>();
        fraudEvent.put("transactionId", transaction.getId());
        fraudEvent.put("accountNumber", transaction.getSenderAccountNumber());
        fraudEvent.put("reason", reason);

        kafkaTemplate.send(FRAUD_DETECTED_TOPIC, transaction.getSenderAccountNumber(), fraudEvent);
        log.warn("fraud.detected published - account: {} will be Blocked, Kindly contact to the Bank", transaction.getSenderAccountNumber());

        // SAGA COMPENSATION - refund Sender
        compensateTransaction(transaction, reason);
    }

    private void completeTransaction(Transaction transaction) {
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(LocalDateTime.now());
        transactionRepository.save(transaction);

        TransactionCompletedEvent completedEvent = new TransactionCompletedEvent(
            transaction.getId(),
            transaction.getSenderAccountNumber(),
            transaction.getReceiverAccountNumber(),
            transaction.getAmount(),
            transaction.getDescription()
        );

        kafkaTemplate.send(TRANSACTION_COMPLETED_TOPIC, transaction.getId(), completedEvent);

        log.info(
            "SAGA COMPLETED - Transaction {} completed",
            transaction.getId()
        );
    }

    public void processCleanResult(String transactionID) {
        Transaction transaction = transactionRepository.findById(transactionID)
        .orElseThrow(()-> new RuntimeException(
            "Transaction not Found: " + transactionID 
        ));

        // Idempotency Guard
        if(transaction.getStatus() != TransactionStatus.PROCESSING) {
            log.warn("Transaction {} NOT PROCESSING - skipping", transactionID);
            return;
        }

        completeTransaction(transaction);
    }

}
