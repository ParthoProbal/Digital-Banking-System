package com.banking.paymentService.service;

import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import com.banking.paymentService.dto.CreatePaymentRequest;
import com.banking.paymentService.dto.PaymentOrderResponse;
import com.banking.paymentService.entity.Payment;
import com.banking.paymentService.entity.PaymentStatus;
import com.banking.paymentService.repository.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service 
@Slf4j 
@RequiredArgsConstructor 
public class PaymentService {
    private final PaymentRepository paymentRepository;


    @Value("${sslcommerz.store-id}")
    private String store_id;

    @Value("${sslcommerz.store-password}")
    private String store_password;


    private static final String PAYMENT_COMPLETED_TOPIC = "payment.completed";
    private static final String PAYMENT_FAILED_TOPIC = "payment.failed";

    // Create sslCommerz payment order

    // FLOW:
    // 1. Generate tran_id and initiate session in SSLCommerz (get GatewayPageURL)
    // 2. Save payment (CREATED) in DB
    // 3. Return order details (including gatewayUrl) to frontend
    // 4. Frontend redirects user to SSLCommerz checkout page (GatewayPageURL)
    // 5. User pays (SSLCommerz redirects user to success/fail/cancel URL)
    // 6. SSLCommerz calls IPNwebhook with tran_id and val_id
    // 7. Backend validates val_id with SSLCommerz Validation API, updates DB, and publishes event

    public PaymentOrderResponse createPaymentOrder(CreatePaymentRequest request) {
        log.info("Creating payment request for account: {} amount {}", request.getAccountNumber(), request.getAmount());

        String tranId = UUID.randomUUID().toString();

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();

        body.add("store_id", store_id);
        body.add("store_passwd", store_password);
        body.add("total_amount", request.getAmount().toString());
        body.add("currency", "BDT");
        body.add("tran_id", tranId);
        body.add("success_url", "http://localhost:8080/api/v1/payments/success");
        body.add("fail_url", "http://localhost:8080/api/v1/payments/fail");
        body.add("cancel_url", "http://localhost:8080/api/v1/payments/cancel");
        body.add("ipn_url", "http://localhost:8080/api/v1/payments/webhook");
        body.add("cus_name", request.getAccountNumber());
        body.add("cus_email", "customer@example.com");
        body.add("cus_add1", "Dhaka");
        body.add("cus_city", "Dhaka");
        body.add("cus_postcode", "1000");
        body.add("cus_country", "Bangladesh");
        body.add("cus_phone", "01700000000");
        body.add("shipping_method", "NO");
        body.add("product_name", "Account Deposit");
        body.add("product_category", "Banking");
        body.add("product_profile", "general");

        Map<?, ?> sslResponse = RestClient.create()
                .post()
                .uri("https://sandbox.sslcommerz.com/gwprocess/v4/api.php")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (sslResponse == null || !"SUCCESS".equals(sslResponse.get("status"))) {
            throw new RuntimeException("Failed to create SSLCommerz session: " +
                    (sslResponse != null ? sslResponse.get("failedreason") : "empty response"));
        }

        String gatewayUrl = String.valueOf(sslResponse.get("GatewayPageURL"));

        Payment payment = new Payment();
        payment.setSslcommerzTranId(tranId);
        payment.setAccountNumber(request.getAccountNumber());
        payment.setAmount(request.getAmount());
        payment.setCurrency("BDT");
        payment.setStatus(PaymentStatus.CREATED);
        payment.setDescription(request.getDescription());

        Payment savedPayment = paymentRepository.save(payment);

        return new PaymentOrderResponse(
                savedPayment.getId(),
                savedPayment.getSslcommerzTranId(),
                savedPayment.getAmount(),
                savedPayment.getCurrency(),
                savedPayment.getStatus().name(),
                gatewayUrl
        );
    }
}
