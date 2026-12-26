package com.betterleveling.bridge;

import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.daily.TargetLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Immutable copy of every item, block and entity id and non-empty tag; readable from any thread. */
public final class RegistryTargets implements TargetLookup {

    private final Index items;
    private final Index blocks;
    private final Index entities;

    private RegistryTargets(Index items, Index blocks, Index entities) {
        this.items = items;
        this.blocks = blocks;
        this.entities = entities;
    }

    /** Server thread only, once datapack tags are bound. */
    public static RegistryTargets capture() {
        return new RegistryTargets(Index.of(BuiltInRegistries.ITEM, GameIds::item),
                Index.of(BuiltInRegistries.BLOCK, GameIds::block),
                Index.of(BuiltInRegistries.ENTITY_TYPE, GameIds::entity));
    }

    @Override
    public Set<String> resolve(ChallengeType type, String token) {
        return switch (type) {
            case CRAFT_ITEM, OBTAIN_ITEM -> items.resolve(token);
            case MINE_BLOCK -> blocks.resolve(token);
            case KILL_MOB -> entities.resolve(token);
            default -> Set.of();
        };
    }

    private record Index(Set<String> ids, Map<String, Set<String>> tags) {

        static <T> Index of(Registry<T> registry, Function<T, String> idOf) {
            Set<String> ids = new HashSet<>();
            Map<TagKey<T>, List<String>> members = new HashMap<>();
            for (T value : registry) {
                String id = idOf.apply(value);
                ids.add(id);
                registry.wrapAsHolder(value).tags()
                        .forEach(tag -> members.computeIfAbsent(tag, key -> new ArrayList<>()).add(id));
            }
            Map<String, Set<String>> tags = new HashMap<>();
            members.forEach((tag, tagged) -> tags.put("#" + tag.location(), Set.copyOf(tagged)));
            return new Index(Set.copyOf(ids), Map.copyOf(tags));
        }

        Set<String> resolve(String token) {
            if (token.startsWith("#")) {
                return tags.getOrDefault(token, Set.of());
            }
            return ids.contains(token) ? Set.of(token) : Set.of();
        }
    }
}
