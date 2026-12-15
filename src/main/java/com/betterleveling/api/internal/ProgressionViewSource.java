package com.betterleveling.api.internal;

import com.betterleveling.api.PlayerProgressionView;

import java.util.Optional;
import java.util.UUID;

/** Implemented by the service lane; must never block or do I/O. */
@FunctionalInterface
public interface ProgressionViewSource {

    Optional<PlayerProgressionView> view(UUID player);
}
