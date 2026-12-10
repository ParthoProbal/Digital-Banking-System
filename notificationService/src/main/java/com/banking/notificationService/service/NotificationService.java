package com.banking.notificationService.service;

import java.util.Map;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class NotificationService {

    @KafkaListener(topics = "transaction.otp.generated")
    public void consumeOtpGenerated(
        @Payload Map <String, Object> payload
    ) {
        try {
            String accountNumber = (String) payload.get("accountNumber");
            String otp = (String) payload.get("otp");
            String transactionId = (String) payload.get("transactionId");
            String amount = payload.get("amount").toString();
            String reason = (String) payload.get("reason");

            sendAlert(
                accountNumber,
                "TRANSACTION VERIFICATION REQUIRED",
                String.format(
                    """
                    Suspicious Activity detected on your Account.
                    Reason: %s
                    A Transaction of %s is pending Verification.
                    Your OTP is: %s, valid for 5 minutes.
                    If this wasn't you - Ignore this message.
                    """,
                    reason, amount, otp
                )
            );
        } catch (Exception e) {
            log.error("Error send OTP notificaition: {}", e.getMessage());
        } 
    }


    @KafkaListener(topics = "transaction.completed")
    public void consumeTransactionCompleted(
        @Payload Map <String, Object> payload
    ) {
        
        try {
            String senderAccount = (String) payload.get("senderAccountNumber");
            String receiverAccount = (String) payload.get("receiverAccountNumber");
            String amount = payload.get("amount").toString();
            
            // DEBIT ALERT
            sendAlert(
                senderAccount,
                "DEBIT ALERT",
                String.format(
                    """
                        %s debited from account %s
                        """, amount, senderAccount
                    )
                );
                
                // CREDIT ALERT
                sendAlert(
                    receiverAccount,
                    "CREDIT ALERT",
                    String.format(
                        """
                            %s credited to account %s
                            """, amount, receiverAccount
                        )
                    );
                } catch(Exception e) {
                    log.error("Error sending transaction notification: {}", e.getMessage());
                }
            }
            
            
    @KafkaListener(topics = "fraud.detected")
    public void consumeFraudDetected(
        @Payload Map<String, Object> payload
    ) {
        try {
            String accountNumber = (String) payload.get("accountNumber");
            String reason = (String) payload.get("reason");

            sendAlert(
                accountNumber,
                "SUSPICIOUS ACTIVITY DETECTED",
                String.format(
                    """
                    Your account %s has been Blocked.
                    Reason: %s.
                    Please contact your Bank Immediately
                    """, accountNumber, reason
                )
            );
        } catch (Exception e) {
            log.error("Error sending Fraud Alert: {}", e.getMessage());
        }
    }

    @KafkaListener(topics = "transaction.refunded")
    public void consumeTransactionRefunded(
        @Payload Map <String, Object> payload
    ) {
        try {
            String senderAccount = (String) payload.get("senderAccountNumber");
            String amount = payload.get("amount").toString();
            String reason = (String) payload.get("reason");

            sendAlert(
                senderAccount,
                "REFUND PROCESSED",
                String.format(
                    """
                    Your Transaction of %s has been Cancelled.
                    Reason: %s.
                    %s has been refunded to account %s
                    """, amount, reason, amount, senderAccount
                )
            );

        } catch(Exception e) {
            log.error("Error sending Refund notification: {}", e.getMessage());
        }
    }

    @KafkaListener(topics = "payment.completed")
    public void consumePaymentCompleted(
        @Payload Map <String, Object> payload
    ) {
        try {
            String accountNumber = (String) payload.get("accountNumber");
            String amount = payload.get("amount").toString();

            sendAlert(
                accountNumber,
                "PAYMENT SUCCESSFUL",
                String.format(
                    """
                    Payment of %s BDT completed.
                    SslCommerz Transaction ID: %s
                    """, amount, payload.get("sslcommerzTranId")
                )
            );

        } catch (Exception e) {
            log.error("Error sending Payment Notification: {}", e.getMessage());
        }
    }

    @KafkaListener(topics = "payment.failed")
    public void consumePaymentFailed(
        @Payload Map<String, Object> payload
    ) {
        try {
            String accountNumber = (String) payload.get("accountNumber");
            String amount = payload.get("amount").toString();

            sendAlert(
                accountNumber,
                "PAYMENT FAILED",
                String.format(
                    """
                    Your Payment of %s could not be Processed.
                    Please try again or contact Support
                    """, amount
                )
            );

        } catch (Exception e) {
            log.error("Error Sending Payment Failure Notification: {}", e.getMessage());
        }
    }

    private void sendAlert(String accountNumber, String subject, String message) {
        log.info("---------------------------------");
        log.info("Account: {}", accountNumber);
        log.info("Subject: {}", subject);
        log.info("Message: {}", message);
        log.info("---------------------------------");
    }
}
