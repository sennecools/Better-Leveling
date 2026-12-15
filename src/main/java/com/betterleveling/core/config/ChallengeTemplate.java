package com.betterleveling.core.config;

import com.betterleveling.core.Checks;
import com.betterleveling.core.daily.ChallengeType;

import java.util.Objects;

/** A configurable daily challenge; COMPLETE_QUEST is generated from the quest frontier, never templated. */
public record ChallengeTemplate(String id, ChallengeType type, String target, int amount, int weight,
                                String description) {

    public ChallengeTemplate {
        Checks.id(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(target, "target");
        Checks.positive(amount, "amount");
        Checks.positive(weight, "weight");
        Checks.notBlank(description, "description");
        switch (type) {
            case CRAFT_ITEM, OBTAIN_ITEM, MINE_BLOCK, KILL_MOB, CATCH_POKEMON -> Checks.target(target, "target");
            case CATCH_TYPE -> Checks.id(target, "target");
            case ACTIVE_TIME, DEFEAT_WILD, DEFEAT_NPC, EVOLVE_POKEMON, HATCH_EGG -> {
                if (!"*".equals(target)) {
                    throw new IllegalArgumentException(type + " target must be *");
                }
            }
            case COMPLETE_QUEST -> throw new IllegalArgumentException("COMPLETE_QUEST cannot be templated");
        }
    }
}
