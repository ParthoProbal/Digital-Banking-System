package com.banking.paymentService.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.banking.paymentService.entity.Payment;

public interface PaymentRepository extends JpaRepository<Payment, String>{

    
}
