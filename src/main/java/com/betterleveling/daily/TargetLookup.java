package com.betterleveling.daily;

import com.betterleveling.core.daily.ChallengeType;

import java.util.Set;

/** Registry ids behind one namespaced id or #tag; empty when unknown. Called from storage threads. */
@FunctionalInterface
public interface TargetLookup {

    Set<String> resolve(ChallengeType type, String token);
}
