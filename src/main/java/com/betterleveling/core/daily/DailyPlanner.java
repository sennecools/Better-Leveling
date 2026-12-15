package com.betterleveling.core.daily;

import com.betterleveling.core.event.BattleKind;
import com.betterleveling.core.event.GameplayEvent;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Pure, immutable, thread-safe. Implemented by daily.ConfiguredDailyPlanner. CONTRACTS.md section 8. */
public interface DailyPlanner {

    /** picksPerDay distinct regular assignments in slots 0..picksPerDay-1, progress 0, unpaid. */
    DailyDay generate(UUID player, LocalDate day, DailyContext context, RandomGenerator random);

    /** Replacement for an incomplete regular slot, different from every current assignment; same slot. */
    DailyAssignment reroll(DailyDay day, int slot, DailyContext context, RandomGenerator random);

    /** The bonus assignment, slot picksPerDay, bonus=true. */
    DailyAssignment bonus(DailyDay day, DailyContext context, RandomGenerator random);

    /** Applies the event to every matching incomplete assignment. Unchanged input returns an equal day. */
    DailyProgress apply(DailyDay day, GameplayEvent event);

    /** SplittableRandom seed; salt 0 generates, rerollsUsed + 1 (pre-increment) rerolls, -1 is the bonus. */
    static long seed(UUID player, LocalDate day, int salt) {
        long h = player.getMostSignificantBits() * 31 + player.getLeastSignificantBits();
        h = h * 31 + day.toEpochDay();
        return h * 31 + salt;
    }

    static List<ChallengeType> matchableBy(GameplayEvent event) {
        return switch (event) {
            case GameplayEvent.ItemCrafted e -> List.of(ChallengeType.CRAFT_ITEM);
            case GameplayEvent.ItemObtained e -> List.of(ChallengeType.OBTAIN_ITEM);
            case GameplayEvent.BlockMined e -> List.of(ChallengeType.MINE_BLOCK);
            case GameplayEvent.MobKilled e -> List.of(ChallengeType.KILL_MOB);
            case GameplayEvent.ActivePlaytime e -> List.of(ChallengeType.ACTIVE_TIME);
            case GameplayEvent.PokemonCaught e -> List.of(ChallengeType.CATCH_POKEMON, ChallengeType.CATCH_TYPE);
            case GameplayEvent.PokemonBattleWon e ->
                    List.of(e.kind() == BattleKind.WILD ? ChallengeType.DEFEAT_WILD : ChallengeType.DEFEAT_NPC);
            case GameplayEvent.PokemonEvolved e -> List.of(ChallengeType.EVOLVE_POKEMON);
            case GameplayEvent.EggHatched e -> List.of(ChallengeType.HATCH_EGG);
            case GameplayEvent.QuestCompleted e -> List.of(ChallengeType.COMPLETE_QUEST);
            case GameplayEvent.PlayerJoined e -> List.of();
            case GameplayEvent.PlayerLeft e -> List.of();
            case GameplayEvent.PokedexEntryAdded e -> List.of();
        };
    }
}
