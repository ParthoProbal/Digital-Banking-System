package com.banking.transactionService.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.banking.transactionService.entity.Transaction;

public interface TransactionRepository extends JpaRepository<Transaction, String>{
    List <Transaction> findBySenderAccountNumberOrderByCreatedAtDesc(String accountNumber);
}
