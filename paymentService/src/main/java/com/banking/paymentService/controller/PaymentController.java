package com.banking.paymentService.controller;

import java.net.URI;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.banking.paymentService.dto.CreatePaymentRequest;
import com.banking.paymentService.dto.PaymentOrderResponse;
import com.banking.paymentService.service.PaymentService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController 
@RequestMapping("/api/v1/payments")
@Slf4j 
@RequiredArgsConstructor 

public class PaymentController {
    private final PaymentService paymentService;

    @PostMapping("/create-order")
    public ResponseEntity <PaymentOrderResponse> createPaymentOrder(
        @Valid @RequestBody CreatePaymentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
        .body(paymentService.createPaymentOrder(request));
    }

    //sslcommerz webhook endpoint
    @PostMapping("/webhook")
    public ResponseEntity <String> handleWebhook(
        @RequestParam Map <String, String> payload
    ) {
        paymentService.handleWebhook(payload);
        return ResponseEntity.ok("Webhook processed");
    }

    @RequestMapping(value = "/success", method = {RequestMethod.POST, RequestMethod.GET})
    public ResponseEntity<Void> handleSuccess(@RequestParam Map<String, String> payload) {
        if (payload != null && payload.containsKey("tran_id")) {
            paymentService.handleWebhook(payload);
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("http://localhost:5500/?payment=success"))
                .build();
    }

    @RequestMapping(value = {"/fail", "/cancel"}, method = {RequestMethod.POST, RequestMethod.GET})
    public ResponseEntity<Void> handleFailOrCancel(@RequestParam Map<String, String> payload) {
        if (payload != null && payload.containsKey("tran_id")) {
            paymentService.handleWebhook(payload);
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("http://localhost:5500/?payment=fail"))
                .build();
    }
}
