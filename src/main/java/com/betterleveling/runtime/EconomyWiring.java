package com.betterleveling.runtime;

import com.betterleveling.core.economy.CoinGateway;
import com.betterleveling.integration.economy.SimpleEconomyCoinGateway;

import java.util.Optional;

/** Loaded only after the simpleeconomy guard passed (§13.3). */
final class EconomyWiring {

    private EconomyWiring() {
    }

    static Optional<CoinGateway> create() {
        return Optional.of(new SimpleEconomyCoinGateway());
    }
}
