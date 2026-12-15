package com.betterleveling.core.economy;

/** Persisted by name in coin_transactions.purpose; append only. Target format per purpose in CONTRACTS.md 9. */
public enum CoinPurpose {
    MILESTONE_REWARD(CoinDirection.DEPOSIT),
    CHALLENGE_REWARD(CoinDirection.DEPOSIT),
    REFUND(CoinDirection.DEPOSIT),
    COSMETIC_PURCHASE(CoinDirection.WITHDRAW),
    REROLL_PURCHASE(CoinDirection.WITHDRAW),
    BONUS_PURCHASE(CoinDirection.WITHDRAW);

    private final CoinDirection direction;

    CoinPurpose(CoinDirection direction) {
        this.direction = direction;
    }

    public CoinDirection direction() {
        return direction;
    }
}
