package com.betterleveling.runtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** §13.3 guard: enabled in config, mod loaded, then wiring; the wiring supplier is touched only past both checks. */
final class IntegrationGate {

    private static final Logger LOG = LoggerFactory.getLogger(IntegrationGate.class);

    private final Predicate<String> modLoaded;

    IntegrationGate(Predicate<String> modLoaded) {
        this.modLoaded = modLoaded;
    }

    <T> Optional<T> wire(String name, boolean enabled, String modId, Supplier<Optional<T>> wiring) {
        if (!enabled) {
            LOG.info("Better Leveling: {} integration disabled in config", name);
            return Optional.empty();
        }
        if (!modLoaded.test(modId)) {
            LOG.info("Better Leveling: {} integration inactive, mod '{}' is not loaded", name, modId);
            return Optional.empty();
        }
        try {
            Optional<T> wired = wiring.get();
            if (wired.isEmpty()) {
                LOG.warn("Better Leveling: {} integration could not be wired; continuing without it", name);
            } else {
                LOG.info("Better Leveling: {} integration active", name);
            }
            return wired;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Better Leveling: {} integration failed to wire; continuing without it", name, e);
            return Optional.empty();
        }
    }
}
