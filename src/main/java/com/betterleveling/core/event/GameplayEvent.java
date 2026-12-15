package com.betterleveling.core.event;

import com.betterleveling.core.Checks;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Pure gameplay facts emitted by MC adapters on the main thread; ids are lowercase namespaced. */
public sealed interface GameplayEvent {

    UUID player();

    record PlayerJoined(UUID player, String name) implements GameplayEvent {
        public PlayerJoined {
            Checks.uuid(player, "player");
            Checks.notBlank(name, "name");
        }
    }

    record PlayerLeft(UUID player) implements GameplayEvent {
        public PlayerLeft {
            Checks.uuid(player, "player");
        }
    }

    /** One non-AFK interval of {@code minutes}; emitted once per completed interval. */
    record ActivePlaytime(UUID player, int minutes) implements GameplayEvent {
        public ActivePlaytime {
            Checks.uuid(player, "player");
            Checks.positive(minutes, "minutes");
        }
    }

    record ItemCrafted(UUID player, String itemId, int count) implements GameplayEvent {
        public ItemCrafted {
            Checks.uuid(player, "player");
            Checks.resourceId(itemId, "itemId");
            Checks.positive(count, "count");
        }
    }

    record ItemObtained(UUID player, String itemId, int count) implements GameplayEvent {
        public ItemObtained {
            Checks.uuid(player, "player");
            Checks.resourceId(itemId, "itemId");
            Checks.positive(count, "count");
        }
    }

    /** Only blocks that passed runtime anti-farm checks. */
    record BlockMined(UUID player, String blockId) implements GameplayEvent {
        public BlockMined {
            Checks.uuid(player, "player");
            Checks.resourceId(blockId, "blockId");
        }
    }

    /** Only kills that passed runtime anti-farm checks. */
    record MobKilled(UUID player, String entityTypeId, boolean hostile) implements GameplayEvent {
        public MobKilled {
            Checks.uuid(player, "player");
            Checks.resourceId(entityTypeId, "entityTypeId");
        }
    }

    /** questId is the FTB Quests hex code string; tier is 1-based, clamped by consumers. */
    record QuestCompleted(UUID player, String questId, int tier) implements GameplayEvent {
        public QuestCompleted {
            Checks.uuid(player, "player");
            Checks.notBlank(questId, "questId");
            Checks.positive(tier, "tier");
        }
    }

    /** types are lowercase Cobblemon elemental type names, e.g. "fire". */
    record PokemonCaught(UUID player, String speciesId, List<String> types, boolean shiny) implements GameplayEvent {
        public PokemonCaught {
            Checks.uuid(player, "player");
            Checks.resourceId(speciesId, "speciesId");
            types = List.copyOf(types);
            types.forEach(t -> Checks.id(t, "type"));
        }
    }

    record PokemonBattleWon(UUID player, BattleKind kind) implements GameplayEvent {
        public PokemonBattleWon {
            Checks.uuid(player, "player");
            Objects.requireNonNull(kind, "kind");
        }
    }

    record PokemonEvolved(UUID player, String speciesId) implements GameplayEvent {
        public PokemonEvolved {
            Checks.uuid(player, "player");
            Checks.resourceId(speciesId, "speciesId");
        }
    }

    record EggHatched(UUID player, String speciesId) implements GameplayEvent {
        public EggHatched {
            Checks.uuid(player, "player");
            Checks.resourceId(speciesId, "speciesId");
        }
    }

    /** A species newly registered in the player's Pokedex. */
    record PokedexEntryAdded(UUID player, String speciesId) implements GameplayEvent {
        public PokedexEntryAdded {
            Checks.uuid(player, "player");
            Checks.resourceId(speciesId, "speciesId");
        }
    }
}
