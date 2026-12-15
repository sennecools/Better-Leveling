package com.betterleveling.core.config;

import com.betterleveling.core.Checks;

import java.util.Map;

/** entities overrides by id (0 disables); otherwise hostile mobs give hostileDefaultXp and others none. */
public record CombatXp(long hostileDefaultXp, Map<String, Long> entities) {

    public CombatXp {
        Checks.nonNegative(hostileDefaultXp, "hostileDefaultXp");
        entities.forEach((id, xp) -> {
            Checks.resourceId(id, "entity id");
            Checks.nonNegative(xp, "entity xp");
        });
        entities = Map.copyOf(entities);
    }

    public static CombatXp defaults() {
        return new CombatXp(2, DefaultContent.combatXp());
    }
}
