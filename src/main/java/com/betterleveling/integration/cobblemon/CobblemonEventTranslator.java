package com.betterleveling.integration.cobblemon;

import com.betterleveling.core.Checks;
import com.betterleveling.core.event.BattleKind;
import com.betterleveling.core.event.GameplayEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** Turns Cobblemon 1.7 event objects (verified against Cobblemon-neoforge-1.7.3+1.21.1) into gameplay events. */
final class CobblemonEventTranslator {

    private static final Logger LOG = LoggerFactory.getLogger("betterleveling");

    private static final String API = "com.cobblemon.mod.common.api.";
    private static final String CAUGHT = "CAUGHT";

    /** Every getter this class calls, by the Cobblemon type that declares it; checked before subscribing. */
    static final Map<String, List<String>> REQUIRED_GETTERS = Map.ofEntries(
            Map.entry(API + "events.pokemon.PokemonCapturedEvent", List.of("getPokemon", "getPlayer")),
            Map.entry(API + "events.battles.BattleVictoryEvent", List.of("getWinners", "getLosers", "getWasWildCapture")),
            Map.entry(API + "battles.model.actor.BattleActor", List.of("getType", "getPlayerUUIDs")),
            Map.entry(API + "events.pokemon.evolution.EvolutionCompleteEvent", List.of("getPokemon")),
            Map.entry(API + "events.pokemon.HatchEggEvent$Post", List.of("getPlayer", "getPokemon")),
            Map.entry(API + "events.pokemon.PokedexDataChangedEvent", List.of("getKnowledge", "getPlayerUUID", "getRecord")),
            Map.entry(API + "pokedex.FormDexRecord", List.of("getSpeciesDexRecord")),
            Map.entry(API + "pokedex.SpeciesDexRecord", List.of("getId", "getKnowledge")),
            Map.entry(API + "types.ElementalType", List.of("getName")),
            Map.entry("com.cobblemon.mod.common.pokemon.Pokemon",
                    List.of("getSpecies", "getShiny", "getTypes", "isPlayerOwned", "getOwnerUUID")),
            Map.entry("com.cobblemon.mod.common.pokemon.Species", List.of("getResourceIdentifier")));

    private final Function<Object, UUID> playerId;
    private final Consumer<GameplayEvent> out;
    private final ThreadLocal<Object> pendingFirstCatch = new ThreadLocal<>();

    /** playerId maps a Cobblemon-supplied ServerPlayer to its UUID. */
    CobblemonEventTranslator(Function<Object, UUID> playerId, Consumer<GameplayEvent> out) {
        this.playerId = playerId;
        this.out = out;
    }

    void captured(Object event) {
        Object pokemon = Reflect.get(event, "getPokemon");
        UUID player = playerId.apply(Reflect.get(event, "getPlayer"));
        speciesId(pokemon).ifPresent(species -> out.accept(new GameplayEvent.PokemonCaught(
                player, species, typeNames((Iterable<?>) Reflect.get(pokemon, "getTypes")),
                Reflect.getBoolean(pokemon, "getShiny"))));
    }

    void battleVictory(Object event) {
        if (Reflect.getBoolean(event, "getWasWildCapture")) {
            return;
        }
        List<String> loserTypes = new ArrayList<>();
        for (Object loser : (Iterable<?>) Reflect.get(event, "getLosers")) {
            loserTypes.add(Reflect.enumName(Reflect.get(loser, "getType")));
        }
        Optional<BattleKind> kind = battleKind(loserTypes);
        if (kind.isEmpty()) {
            return;
        }
        Set<UUID> winners = new LinkedHashSet<>();
        for (Object winner : (Iterable<?>) Reflect.get(event, "getWinners")) {
            if ("PLAYER".equals(Reflect.enumName(Reflect.get(winner, "getType")))) {
                for (Object uuid : (Iterable<?>) Reflect.get(winner, "getPlayerUUIDs")) {
                    winners.add((UUID) uuid);
                }
            }
        }
        winners.forEach(player -> out.accept(new GameplayEvent.PokemonBattleWon(player, kind.get())));
    }

    void evolutionComplete(Object event) {
        Object pokemon = Reflect.get(event, "getPokemon");
        if (!Reflect.getBoolean(pokemon, "isPlayerOwned")) {
            return;
        }
        UUID owner = (UUID) Reflect.get(pokemon, "getOwnerUUID");
        if (owner != null) {
            speciesId(pokemon).ifPresent(species -> out.accept(new GameplayEvent.PokemonEvolved(owner, species)));
        }
    }

    void eggHatched(Object event) {
        Object pokemon = Reflect.get(event, "getPokemon");
        UUID player = playerId.apply(Reflect.get(event, "getPlayer"));
        speciesId(pokemon).ifPresent(species -> out.accept(new GameplayEvent.EggHatched(player, species)));
    }

    /** Pre runs synchronously before its Post on the same thread; remember the record whose species is first caught. */
    void pokedexPre(Object event) {
        pendingFirstCatch.remove();
        if (!CAUGHT.equals(Reflect.enumName(Reflect.get(event, "getKnowledge")))) {
            return;
        }
        Object record = Reflect.get(event, "getRecord");
        Object speciesRecord = Reflect.get(record, "getSpeciesDexRecord");
        if (!CAUGHT.equals(Reflect.enumName(Reflect.get(speciesRecord, "getKnowledge")))) {
            pendingFirstCatch.set(record);
        }
    }

    void pokedexPost(Object event) {
        Object pending = pendingFirstCatch.get();
        pendingFirstCatch.remove();
        Object record = Reflect.get(event, "getRecord");
        if (pending == null || pending != record) {
            return;
        }
        UUID player = (UUID) Reflect.get(event, "getPlayerUUID");
        Object speciesRecord = Reflect.get(record, "getSpeciesDexRecord");
        resourceId(Reflect.get(speciesRecord, "getId"))
                .ifPresent(species -> out.accept(new GameplayEvent.PokedexEntryAdded(player, species)));
    }

    /** Kind from the losing actors' ActorType names; empty for PvP, no losers or an unknown actor type. */
    static Optional<BattleKind> battleKind(Collection<String> loserActorTypes) {
        if (loserActorTypes.isEmpty()) {
            return Optional.empty();
        }
        boolean npc = false;
        for (String type : loserActorTypes) {
            if ("NPC".equals(type)) {
                npc = true;
            } else if (!"WILD".equals(type)) {
                return Optional.empty();
            }
        }
        return Optional.of(npc ? BattleKind.NPC : BattleKind.WILD);
    }

    /** Lowercased ElementalType names, deduplicated; names that are not valid ids are dropped. */
    static List<String> typeNames(Iterable<?> elementalTypes) {
        Set<String> names = new LinkedHashSet<>();
        for (Object type : elementalTypes) {
            String name = String.valueOf(Reflect.get(type, "getName")).toLowerCase(Locale.ROOT);
            if (Checks.ID.matcher(name).matches()) {
                names.add(name);
            }
        }
        return List.copyOf(names);
    }

    private static Optional<String> speciesId(Object pokemon) {
        return resourceId(Reflect.get(Reflect.get(pokemon, "getSpecies"), "getResourceIdentifier"));
    }

    /** ResourceLocation.toString(); empty when it does not fit the core namespaced-id rule. */
    static Optional<String> resourceId(Object resourceLocation) {
        if (resourceLocation == null) {
            return Optional.empty();
        }
        String id = resourceLocation.toString();
        if (Checks.RESOURCE_ID.matcher(id).matches()) {
            return Optional.of(id);
        }
        LOG.debug("Ignoring Cobblemon event for unsupported species id {}", id);
        return Optional.empty();
    }
}
