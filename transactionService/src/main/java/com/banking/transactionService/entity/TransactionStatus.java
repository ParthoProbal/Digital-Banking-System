package com.banking.transactionService.entity;

// Transaction LifeCycle Flow
// PENDING -> PROCESSING -> COMPLETED (Clean Transaction)
//                       -> PENDING_VERIFICATION (Suspicious Detected)
//                                ->  COMPLETED (verified)
//                                ->  FLAGGED (SAGA REFUND)
//                       -> FAILED
//                       -> FLAGGED

public enum TransactionStatus {
    PENDING,
    PROCESSING,
    PENDING_VERIFICATION,
    COMPLETED,
    FAILED,
    FLAGGED
}
