package com.betterleveling.core.economy;

/** Mapped from SimpleEconomy TransactionResult.Status; a replayed SUCCESS is SUCCESS. */
public enum CoinResult {
    SUCCESS,
    INSUFFICIENT_FUNDS,
    REJECTED,
    BUSY,
    UNAVAILABLE,
    FAILED;

    /** Terminal for a deposit: retrying the same key cannot succeed. */
    public boolean terminal() {
        return this == SUCCESS || this == INSUFFICIENT_FUNDS || this == REJECTED;
    }
}
