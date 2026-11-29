package com.banking.paymentService.service;

import org.springframework.stereotype.Service;

import com.banking.paymentService.dto.CreatePaymentRequest;
import com.banking.paymentService.dto.PaymentOrderResponse;
import com.banking.paymentService.repository.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service 
@Slf4j 
@RequiredArgsConstructor 
public class PaymentService {
    private final PaymentRepository paymentRepository;

    private static final String PAYMENT_COMPLETED_TOPIC = "payment.completed";
    private static final String PAYMENT_FAILED_TOPIC = "payment.failed";

    // Create sslCommerz payment order

    // FLOW:
    // 1. Generate tran_id and initiate session in SSLCommerz (get GatewayPageURL)
    // 2. Save payment (PENDING) in DB
    // 3. Return order details (including gatewayUrl) to frontend
    // 4. Frontend redirects user to SSLCommerz checkout page (GatewayPageURL)
    // 5. User pays (SSLCommerz redirects user to success/fail/cancel URL)
    // 6. SSLCommerz calls IPNwebhook with tran_id and val_id
    // 7. Backend validates val_id with SSLCommerz Validation API, updates DB, and publishes event

    public PaymentOrderResponse createPaymentOrder(CreatePaymentRequest request) {
        
    }
}
