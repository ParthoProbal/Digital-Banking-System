package com.banking.transactionService.service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import com.banking.transactionService.entity.Transaction;
import com.banking.transactionService.entity.TransactionStatus;
import com.banking.transactionService.repository.TransactionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service 
@Slf4j 
@RequiredArgsConstructor 
public class TransactionEventConsumer {

    private final TransactionRepository transactionRepository;
    private final RedisTemplate <String, String> redisTemplate;
    private final TransactionService transactionService;
    private static final long OTP_EXPITY_MINUTES = 5;
    private final KafkaTemplate <String, Object> kafkaTemplate;

    private static final String TRANSACTION_OTP_GENERATED_TOPIC = "transaction.otp.generated";

    // consume verification.required
    // generate otp and ask user to verify

    @KafkaListener(topics = "verification.required")
    public void consumerVerificationRequired(
        @Payload Map<String, Object> payload
    ) {
        try {
            String transactionId = (String) payload.get("transactionId");
            String accountNumber = (String) payload.get("accountNumber");
            String reason = (String) payload.get("reason");

            log.info("Verification required - transaction: {}, reason: {}",
                transactionId, reason
            );

            Transaction transaction = transactionRepository.findById(transactionId)
            .orElseThrow(
                () -> new RuntimeException("Transaction not found " + transactionId)
            );

            if(transaction.getStatus() != TransactionStatus.PROCESSING) {
                log.warn("Transaction {} not PROCESSING - skipping", transactionId);
                return;
            }

            // generate 6 digit otp
            String otp = String.format("%06d", (int) (Math.random() * 900000) + 100000);

            // Store OTP in Redis - expires in 5 minutes
            String otpKey = "verification:otp" + transactionId;
            redisTemplate.opsForValue().set(otpKey, otp, Duration.ofMinutes(OTP_EXPITY_MINUTES));

            // update Status
            transaction.setStatus(TransactionStatus.PENDING_VERIFICATION);
            transactionRepository.save(transaction);

            log.info("OTP generated for Transaction: {} expires in {} min",
                transactionId, OTP_EXPITY_MINUTES
            );

            // notify user
            Map <String, Object> otpEvent = new HashMap<>();
            otpEvent.put("transactionId", transactionId);
            otpEvent.put("accountNumber", accountNumber);
            otpEvent.put("reason", reason);
            otpEvent.put("otp", otp);
            otpEvent.put("amount", payload.get("amount"));

            kafkaTemplate.send(TRANSACTION_OTP_GENERATED_TOPIC, transactionId, otpEvent);

        } catch(Exception e) {
            log.error("Error Handling verification required: {}", e.getMessage());
        }
    }

    @KafkaListener(topics = "fraud.check.clean")
    public void consumeFraudCheckClean(
        @Payload Map <String, Object> payload
    ) {
        try {
            String transactionId = (String) payload.get("transactionId");
            transactionService.processCleanResult(transactionId);
        } catch (Exception e) {
            log.error("""
                    Error Processing Fraud check Result: {}
                """, e.getMessage());
        }
    }
}
