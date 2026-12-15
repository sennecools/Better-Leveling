package com.betterleveling.core.service;

/** Outcome of a player or admin action; expected failures are values, never exceptional completion. */
public enum ActionResult {
    SUCCESS,
    UNKNOWN_PLAYER,
    UNKNOWN_TARGET,
    NOT_ELIGIBLE,
    ALREADY_DONE,
    LIMIT_REACHED,
    INSUFFICIENT_FUNDS,
    ECONOMY_UNAVAILABLE,
    IN_PROGRESS,
    INVALID,
    BUSY,
    UNAVAILABLE,
    FAILED
}
