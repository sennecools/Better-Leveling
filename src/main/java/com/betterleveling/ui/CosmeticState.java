package com.betterleveling.ui;

import com.betterleveling.core.cosmetic.PurchaseEligibility;

enum CosmeticState {
    EQUIPPED,
    OWNED,
    PURCHASABLE,
    ECONOMY_UNAVAILABLE,
    LEVEL_LOCKED,
    NOT_FOR_SALE;

    static CosmeticState of(boolean equipped, PurchaseEligibility eligibility, boolean economy) {
        return switch (eligibility) {
            case ALREADY_OWNED -> equipped ? EQUIPPED : OWNED;
            case OK -> economy ? PURCHASABLE : ECONOMY_UNAVAILABLE;
            case LEVEL_TOO_LOW -> LEVEL_LOCKED;
            case NOT_FOR_SALE -> NOT_FOR_SALE;
            case UNKNOWN -> throw new IllegalStateException("catalog entry reported as unknown");
        };
    }
}
