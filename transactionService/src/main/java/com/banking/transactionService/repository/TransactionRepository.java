package com.banking.transactionService.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.banking.transactionService.entity.Transaction;

public interface TransactionRepository extends JpaRepository<Transaction, String>{

    
}
