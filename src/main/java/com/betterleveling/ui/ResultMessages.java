package com.betterleveling.ui;

import com.betterleveling.core.service.ActionResult;

public final class ResultMessages {

    public static final String UNAVAILABLE = "Better Leveling is unavailable";

    private ResultMessages() {
    }

    public static String describe(ActionResult result) {
        return switch (result) {
            case SUCCESS -> "Done";
            case UNKNOWN_PLAYER -> "Unknown player";
            case UNKNOWN_TARGET -> "That no longer exists";
            case NOT_ELIGIBLE -> "Not eligible right now";
            case ALREADY_DONE -> "Already done";
            case LIMIT_REACHED -> "Limit reached";
            case INSUFFICIENT_FUNDS -> "Not enough money";
            case ECONOMY_UNAVAILABLE -> "The economy is unavailable";
            case IN_PROGRESS -> "Already in progress";
            case INVALID -> "Invalid value";
            case BUSY -> "Busy, try again";
            case UNAVAILABLE -> UNAVAILABLE;
            case FAILED -> "Something went wrong";
        };
    }
}
