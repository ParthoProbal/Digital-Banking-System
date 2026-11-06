package com.example.fraud_detection_service.service;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.example.fraud_detection_service.client.AccountServiceClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service 
@Slf4j 
@RequiredArgsConstructor 
public class FraudDetectionService {

    private final AccountServiceClient accountServiceClient;

    public void checkTransaction(Map <String, Object> payload) {
        String transactionId = (String) payload.get("transactionId");
        String accountNumber = (String) payload.get("senderAccountNumber");
        BigDecimal amount = new BigDecimal(payload.get("amount").toString());

        // Fetch Real balance from Account Service
        BigDecimal senderBalance = accountServiceClient.getBalance(accountNumber);
        log.info("Checking Transaction: {} account: {} amount: {} balance: {}",
            transactionId, accountNumber, amount, senderBalance
        );
    }
}
