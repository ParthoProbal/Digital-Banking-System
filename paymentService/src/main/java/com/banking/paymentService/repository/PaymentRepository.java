package com.banking.paymentService.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.banking.paymentService.entity.Payment;
import java.util.Optional;


public interface PaymentRepository extends JpaRepository<Payment, String>{
    Optional <Payment> findBySslcommerzTranId(String sslcommerzTranId);
    
}
