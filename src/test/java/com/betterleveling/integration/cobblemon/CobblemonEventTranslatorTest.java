package com.betterleveling.integration.cobblemon;

import com.betterleveling.core.event.BattleKind;
import com.betterleveling.core.event.GameplayEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CobblemonEventTranslatorTest {

    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID SAM = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private final List<GameplayEvent> emitted = new ArrayList<>();
    private final CobblemonEventTranslator translator =
            new CobblemonEventTranslator(player -> ((FakePlayer) player).uuid(), emitted::add);

    @Test
    void captureEmitsSpeciesLowercaseTypesAndShiny() {
        Pokemon charizard = new Pokemon("cobblemon:charizard", true, ALEX,
                List.of(new ElementalType("fire"), new ElementalType("Flying")));

        translator.captured(new PokemonCapturedEvent(charizard, new FakePlayer(ALEX)));

        assertEquals(List.of(new GameplayEvent.PokemonCaught(ALEX, "cobblemon:charizard", List.of("fire", "flying"), true)),
                emitted);
    }

    @Test
    void typeNamesDropInvalidIdsAndDuplicates() {
        assertEquals(List.of("water"), CobblemonEventTranslator.typeNames(
                List.of(new ElementalType("water"), new ElementalType("WATER"), new ElementalType("bad type!"))));
    }

    @Test
    void captureWithUnsupportedSpeciesIdIsIgnored() {
        translator.captured(new PokemonCapturedEvent(new Pokemon("not an id", false, ALEX, List.of()), new FakePlayer(ALEX)));

        assertTrue(emitted.isEmpty());
    }

    @Test
    void wildVictoryCreditsEveryPlayerWinnerOnce() {
        BattleVictoryEvent event = new BattleVictoryEvent(
                List.of(new BattleActor(ActorType.PLAYER, Set.of(ALEX)), new BattleActor(ActorType.PLAYER, Set.of(ALEX, SAM)),
                        new BattleActor(ActorType.NPC, Set.of())),
                List.of(new BattleActor(ActorType.WILD, Set.of())), false);

        translator.battleVictory(event);

        assertEquals(Set.of(new GameplayEvent.PokemonBattleWon(ALEX, BattleKind.WILD),
                new GameplayEvent.PokemonBattleWon(SAM, BattleKind.WILD)), Set.copyOf(emitted));
        assertEquals(2, emitted.size());
    }

    @Test
    void npcVictoryIsNpcKind() {
        translator.battleVictory(new BattleVictoryEvent(List.of(new BattleActor(ActorType.PLAYER, Set.of(ALEX))),
                List.of(new BattleActor(ActorType.NPC, Set.of())), false));

        assertEquals(List.of(new GameplayEvent.PokemonBattleWon(ALEX, BattleKind.NPC)), emitted);
    }

    @Test
    void wildCaptureEndingAndPvpAreIgnored() {
        translator.battleVictory(new BattleVictoryEvent(List.of(new BattleActor(ActorType.PLAYER, Set.of(ALEX))),
                List.of(new BattleActor(ActorType.WILD, Set.of())), true));
        translator.battleVictory(new BattleVictoryEvent(List.of(new BattleActor(ActorType.PLAYER, Set.of(ALEX))),
                List.of(new BattleActor(ActorType.PLAYER, Set.of(SAM))), false));

        assertTrue(emitted.isEmpty());
    }

    @Test
    void battleKindFromLoserActorTypes() {
        assertEquals(Optional.of(BattleKind.WILD), CobblemonEventTranslator.battleKind(List.of("WILD", "WILD")));
        assertEquals(Optional.of(BattleKind.NPC), CobblemonEventTranslator.battleKind(List.of("WILD", "NPC")));
        assertEquals(Optional.empty(), CobblemonEventTranslator.battleKind(List.of("NPC", "PLAYER")));
        assertEquals(Optional.empty(), CobblemonEventTranslator.battleKind(List.of()));
        assertEquals(Optional.empty(), CobblemonEventTranslator.battleKind(List.of("RAID_BOSS")));
    }

    @Test
    void evolutionCreditsPlayerOwnerOnly() {
        translator.evolutionComplete(new EvolutionCompleteEvent(new Pokemon("cobblemon:ivysaur", false, ALEX, List.of())));
        translator.evolutionComplete(new EvolutionCompleteEvent(new Pokemon("cobblemon:ivysaur", false, null, List.of())));

        assertEquals(List.of(new GameplayEvent.PokemonEvolved(ALEX, "cobblemon:ivysaur")), emitted);
    }

    @Test
    void hatchEmitsEggHatched() {
        translator.eggHatched(new HatchEggPost(new FakePlayer(SAM), new Pokemon("cobblemon:togepi", false, SAM, List.of())));

        assertEquals(List.of(new GameplayEvent.EggHatched(SAM, "cobblemon:togepi")), emitted);
    }

    @Test
    void firstCatchOfSpeciesAddsPokedexEntry() {
        FormDexRecord record = new FormDexRecord(new SpeciesDexRecord("cobblemon:eevee", PokedexEntryProgress.ENCOUNTERED));
        PokedexDataChangedEvent event = new PokedexDataChangedEvent(PokedexEntryProgress.CAUGHT, ALEX, record);

        translator.pokedexPre(event);
        translator.pokedexPost(event);
        translator.pokedexPost(event);

        assertEquals(List.of(new GameplayEvent.PokedexEntryAdded(ALEX, "cobblemon:eevee")), emitted);
    }

    @Test
    void alreadyCaughtSpeciesOrSeenOnlyIsNotNew() {
        FormDexRecord caught = new FormDexRecord(new SpeciesDexRecord("cobblemon:eevee", PokedexEntryProgress.CAUGHT));
        PokedexDataChangedEvent newForm = new PokedexDataChangedEvent(PokedexEntryProgress.CAUGHT, ALEX, caught);
        FormDexRecord unseen = new FormDexRecord(new SpeciesDexRecord("cobblemon:mew", null));
        PokedexDataChangedEvent seen = new PokedexDataChangedEvent(PokedexEntryProgress.ENCOUNTERED, ALEX, unseen);

        translator.pokedexPre(newForm);
        translator.pokedexPost(newForm);
        translator.pokedexPre(seen);
        translator.pokedexPost(seen);

        assertTrue(emitted.isEmpty());
    }

    @Test
    void postWithoutMatchingPreIsIgnored() {
        FormDexRecord canceled = new FormDexRecord(new SpeciesDexRecord("cobblemon:eevee", PokedexEntryProgress.NONE));
        FormDexRecord other = new FormDexRecord(new SpeciesDexRecord("cobblemon:mew", PokedexEntryProgress.NONE));

        translator.pokedexPre(new PokedexDataChangedEvent(PokedexEntryProgress.CAUGHT, ALEX, canceled));
        translator.pokedexPost(new PokedexDataChangedEvent(PokedexEntryProgress.CAUGHT, ALEX, other));

        assertTrue(emitted.isEmpty());
    }

    @Test
    void missingGetterFailsLoudly() {
        assertThrows(IllegalStateException.class, () -> translator.captured(new Object()));
    }

    public enum ActorType { WILD, PLAYER, NPC }

    public enum PokedexEntryProgress { NONE, ENCOUNTERED, CAUGHT }

    public record FakePlayer(UUID uuid) {
    }

    public record ResourceLocation(String id) {
        @Override
        public String toString() {
            return id;
        }
    }

    public record ElementalType(String name) {
        public String getName() {
            return name;
        }
    }

    public record Species(ResourceLocation id) {
        public ResourceLocation getResourceIdentifier() {
            return id;
        }
    }

    public record Pokemon(String speciesId, boolean shiny, UUID owner, List<ElementalType> types) {
        public Species getSpecies() {
            return new Species(new ResourceLocation(speciesId));
        }

        public boolean getShiny() {
            return shiny;
        }

        public Iterable<ElementalType> getTypes() {
            return types;
        }

        public boolean isPlayerOwned() {
            return owner != null;
        }

        public UUID getOwnerUUID() {
            return owner;
        }
    }

    public record PokemonCapturedEvent(Pokemon pokemon, FakePlayer player) {
        public Pokemon getPokemon() {
            return pokemon;
        }

        public FakePlayer getPlayer() {
            return player;
        }
    }

    public record BattleActor(ActorType type, Set<UUID> players) {
        public ActorType getType() {
            return type;
        }

        public Iterable<UUID> getPlayerUUIDs() {
            return players;
        }
    }

    public record BattleVictoryEvent(List<BattleActor> winners, List<BattleActor> losers, boolean wasWildCapture) {
        public List<BattleActor> getWinners() {
            return winners;
        }

        public List<BattleActor> getLosers() {
            return losers;
        }

        public boolean getWasWildCapture() {
            return wasWildCapture;
        }
    }

    public record EvolutionCompleteEvent(Pokemon pokemon) {
        public Pokemon getPokemon() {
            return pokemon;
        }
    }

    public record HatchEggPost(FakePlayer player, Pokemon pokemon) {
        public FakePlayer getPlayer() {
            return player;
        }

        public Pokemon getPokemon() {
            return pokemon;
        }
    }

    public record SpeciesDexRecord(String id, PokedexEntryProgress knowledge) {
        public ResourceLocation getId() {
            return new ResourceLocation(id);
        }

        public PokedexEntryProgress getKnowledge() {
            return knowledge;
        }
    }

    public static final class FormDexRecord {
        private final SpeciesDexRecord species;

        FormDexRecord(SpeciesDexRecord species) {
            this.species = species;
        }

        public SpeciesDexRecord getSpeciesDexRecord() {
            return species;
        }
    }

    public record PokedexDataChangedEvent(PokedexEntryProgress knowledge, UUID player, FormDexRecord record) {
        public PokedexEntryProgress getKnowledge() {
            return knowledge;
        }

        public UUID getPlayerUUID() {
            return player;
        }

        public FormDexRecord getRecord() {
            return record;
        }
    }
}
