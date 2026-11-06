package com.example.fraud_detection_service.service;

import java.util.Map;

import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j  
public class FraudDetectionEventConsumer {
    public void consumeTransactionInitiated(
        @Payload Map<String, Object> payload
    ) {
        log.info()
    }
}
