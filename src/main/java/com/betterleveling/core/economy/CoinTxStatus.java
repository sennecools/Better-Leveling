package com.betterleveling.core.economy;

/** Persisted by name; append only. PENDING is the only non-terminal state. */
public enum CoinTxStatus {
    PENDING,
    COMPLETED,
    FAILED,
    REFUNDED
}
