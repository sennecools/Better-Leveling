package com.betterleveling.core.cosmetic;

import com.betterleveling.core.Checks;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Equipped cosmetic id per category plus disabled toggles; absent toggles are enabled. */
public record Loadout(Map<CosmeticCategory, String> equipped, Set<CosmeticToggle> disabledToggles) {

    public static final Loadout EMPTY = new Loadout(Map.of(), Set.of());

    public Loadout {
        equipped.forEach((category, id) -> {
            Objects.requireNonNull(category, "category");
            Checks.id(id, "equipped id");
        });
        equipped = Map.copyOf(equipped);
        disabledToggles = Set.copyOf(disabledToggles);
    }

    public Optional<String> equipped(CosmeticCategory category) {
        return Optional.ofNullable(equipped.get(category));
    }

    public boolean enabled(CosmeticToggle toggle) {
        return !disabledToggles.contains(toggle);
    }

    public Loadout withEquipped(CosmeticCategory category, Optional<String> cosmeticId) {
        EnumMap<CosmeticCategory, String> next = new EnumMap<>(CosmeticCategory.class);
        next.putAll(equipped);
        cosmeticId.ifPresentOrElse(id -> next.put(category, id), () -> next.remove(category));
        return new Loadout(next, disabledToggles);
    }

    public Loadout withToggle(CosmeticToggle toggle, boolean enabled) {
        EnumSet<CosmeticToggle> next = EnumSet.noneOf(CosmeticToggle.class);
        next.addAll(disabledToggles);
        if (enabled) {
            next.remove(toggle);
        } else {
            next.add(toggle);
        }
        return new Loadout(equipped, next);
    }
}
