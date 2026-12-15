package com.betterleveling.core.config;

import com.betterleveling.core.cosmetic.CosmeticDefinition;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Root of config/betterleveling/config.json; CONTRACTS.md section 4. */
public record BetterLevelingConfig(int configVersion, ProgressionConfig progression, XpConfig xp, DailyConfig daily,
                                   CosmeticsConfig cosmetics, PresentationConfig presentation,
                                   IntegrationsConfig integrations, StorageSettings storage) {

    public static final int CURRENT_VERSION = 1;

    public BetterLevelingConfig {
        if (configVersion != CURRENT_VERSION) {
            throw new IllegalArgumentException("unsupported configVersion " + configVersion);
        }
        Objects.requireNonNull(progression, "progression");
        Objects.requireNonNull(xp, "xp");
        Objects.requireNonNull(daily, "daily");
        Objects.requireNonNull(cosmetics, "cosmetics");
        Objects.requireNonNull(presentation, "presentation");
        Objects.requireNonNull(integrations, "integrations");
        Objects.requireNonNull(storage, "storage");
        Set<String> ids = cosmetics.catalog().stream().map(CosmeticDefinition::id).collect(Collectors.toSet());
        for (LevelMilestone m : progression.milestones()) {
            for (String id : m.cosmeticIds()) {
                if (!ids.contains(id)) {
                    throw new IllegalArgumentException("milestone " + m.level() + " references unknown cosmetic " + id);
                }
            }
        }
        for (CosmeticDefinition def : cosmetics.catalog()) {
            if (def.requiredLevel() > progression.maxLevel()) {
                throw new IllegalArgumentException("cosmetic " + def.id() + " requiredLevel exceeds maxLevel");
            }
        }
    }

    public static BetterLevelingConfig defaults() {
        return new BetterLevelingConfig(CURRENT_VERSION, ProgressionConfig.defaults(), XpConfig.defaults(),
                DailyConfig.defaults(), CosmeticsConfig.defaults(), PresentationConfig.defaults(),
                IntegrationsConfig.defaults(), StorageSettings.defaults());
    }
}
