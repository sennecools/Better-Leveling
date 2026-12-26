package com.betterleveling.daily;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.ChallengeTemplate;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyContext;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.daily.DailyPlanner;
import com.betterleveling.core.daily.DailyProgress;
import com.betterleveling.core.daily.QuestRef;
import com.betterleveling.core.event.GameplayEvent;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Config-driven daily challenge planner; CONTRACTS.md section 8. */
public final class ConfiguredDailyPlanner implements DailyPlanner {

    public static final int MAX_QUEST_BONUS_CHOICES = 3;

    private static final String ANY = "*";
    private static final List<String> TIERS = List.of("medium", "hard", "expert");

    private final DailyConfig daily;
    private final ChallengeTargets targets;
    private final List<ChallengeTemplate> templates;
    private final DailyConfig.Reward flatReward;
    private final DailyConfig.Reward bonusReward;

    public ConfiguredDailyPlanner(BetterLevelingConfig config) {
        this(config, (type, token) -> Set.of(token), message -> { });
    }

    public ConfiguredDailyPlanner(BetterLevelingConfig config, TargetLookup targets, Consumer<String> warn) {
        Objects.requireNonNull(config, "config");
        this.daily = config.daily();
        this.targets = new ChallengeTargets(Objects.requireNonNull(targets, "targets"),
                Objects.requireNonNull(warn, "warn"));
        this.templates = this.targets.filter(daily.templates());
        this.flatReward = new DailyConfig.Reward(config.xp().dailyChallengeXp(), daily.challengeCoins());
        this.bonusReward = new DailyConfig.Reward(config.xp().dailyBonusXp(), daily.bonusCoins());
    }

    @Override
    public DailyDay generate(UUID player, LocalDate day, DailyContext context, RandomGenerator random) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(random, "random");
        List<ChallengeTemplate> pool = candidates(templates, context, Set.of());
        List<DailyAssignment> picked = new ArrayList<>();
        int picksPerDay = daily.picksPerDay();
        for (int slot = 0; slot < picksPerDay && !pool.isEmpty(); slot++) {
            List<ChallengeTemplate> tiered = ofTier(pool, TIERS.get(slot % TIERS.size()));
            ChallengeTemplate choice = draw(preferDistinct(tiered.isEmpty() ? pool : tiered, picked), random)
                    .orElseThrow();
            pool.remove(choice);
            picked.add(fromTemplate(choice, slot, false));
        }
        List<QuestRef> quests = eligibleQuests(context, Set.of());
        int slot = picksPerDay;
        while (!quests.isEmpty() && slot < picksPerDay + MAX_QUEST_BONUS_CHOICES) {
            picked.add(fromQuest(quests.remove(random.nextInt(quests.size())), slot++));
        }
        if (slot == picksPerDay) {
            templateBonus(picked, t -> true, slot, context, random).ifPresent(picked::add);
        }
        return new DailyDay(player, day, 0, picked.stream().anyMatch(DailyAssignment::bonus), picked);
    }

    @Override
    public DailyAssignment reroll(DailyDay day, int slot, DailyContext context, RandomGenerator random) {
        return tryReroll(day, slot, context, random)
                .orElseThrow(() -> new IllegalStateException("no replacement available for slot " + slot));
    }

    @Override
    public Optional<DailyAssignment> tryReroll(DailyDay day, int slot, DailyContext context,
                                               RandomGenerator random) {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(random, "random");
        DailyAssignment current = day.slot(slot)
                .orElseThrow(() -> new IllegalArgumentException("no assignment in slot " + slot));
        if (current.completed()) {
            throw new IllegalArgumentException("slot " + slot + " is completed");
        }
        String tier = daily.tierFor(current.templateId());
        if (current.bonus()) {
            if (bonusClaimed(day)) {
                throw new IllegalArgumentException("a bonus challenge was already completed today");
            }
            boolean quest = current.type() == ChallengeType.COMPLETE_QUEST;
            return bonusChoice(day, t -> quest || t.tier().equals(tier), slot, context, random);
        }
        List<ChallengeTemplate> pool = candidates(templates, context, templateIds(day.assignments()));
        return draw(preferDistinct(ofTier(pool, tier), except(day.assignments(), slot)), random)
                .map(t -> fromTemplate(t, slot, false));
    }

    @Override
    public DailyAssignment bonus(DailyDay day, DailyContext context, RandomGenerator random) {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(random, "random");
        int next = day.assignments().stream().mapToInt(DailyAssignment::slot).max().orElse(-1) + 1;
        int slot = Math.max(daily.picksPerDay(), next);
        return bonusChoice(day, t -> true, slot, context, random)
                .orElseThrow(() -> new IllegalStateException("no bonus challenge available"));
    }

    @Override
    public DailyProgress apply(DailyDay day, GameplayEvent event) {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(event, "event");
        List<ChallengeType> matchable = DailyPlanner.matchableBy(event);
        if (matchable.isEmpty()) {
            return new DailyProgress(day, List.of());
        }
        boolean bonusLocked = bonusClaimed(day);
        DailyDay next = day;
        List<DailyAssignment> newlyCompleted = new ArrayList<>();
        for (DailyAssignment assignment : day.assignments()) {
            if (assignment.completed() || (assignment.bonus() && bonusLocked)
                    || !matchable.contains(assignment.type())) {
                continue;
            }
            int amount = increment(assignment, event);
            if (amount <= 0) {
                continue;
            }
            DailyAssignment updated = assignment.withAddedProgress(amount);
            next = next.with(updated);
            if (updated.completed()) {
                newlyCompleted.add(updated);
                bonusLocked |= updated.bonus();
            }
        }
        return new DailyProgress(next, newlyCompleted);
    }

    private static boolean bonusClaimed(DailyDay day) {
        return day.assignments().stream().anyMatch(a -> a.bonus() && a.completed());
    }

    private Optional<DailyAssignment> bonusChoice(DailyDay day, Predicate<ChallengeTemplate> preferred, int slot,
                                                  DailyContext context, RandomGenerator random) {
        Set<String> shownQuests = day.assignments().stream()
                .filter(a -> a.type() == ChallengeType.COMPLETE_QUEST)
                .map(DailyAssignment::target)
                .collect(Collectors.toSet());
        List<QuestRef> quests = eligibleQuests(context, shownQuests);
        if (!quests.isEmpty()) {
            return Optional.of(fromQuest(quests.get(random.nextInt(quests.size())), slot));
        }
        return templateBonus(day.assignments(), preferred, slot, context, random);
    }

    /** Vanilla before Cobblemon among the preferred templates, then any other supported template. */
    private Optional<DailyAssignment> templateBonus(List<DailyAssignment> shown,
                                                    Predicate<ChallengeTemplate> preferred, int slot,
                                                    DailyContext context, RandomGenerator random) {
        Predicate<ChallengeTemplate> vanilla = t -> t.type().requirement() == ChallengeType.Requirement.NONE;
        List<ChallengeTemplate> pool = preferDistinct(candidates(templates, context, templateIds(shown)),
                except(shown, slot));
        return Stream.of(preferred.and(vanilla), preferred, (Predicate<ChallengeTemplate>) t -> true)
                .map(rule -> pool.stream().filter(rule).toList())
                .filter(choices -> !choices.isEmpty())
                .findFirst()
                .flatMap(choices -> draw(choices, random))
                .map(t -> fromTemplate(t, slot, true));
    }

    private List<QuestRef> eligibleQuests(DailyContext context, Set<String> shown) {
        if (daily.questChallengeWeight() <= 0 || !context.supports(ChallengeType.COMPLETE_QUEST)) {
            return new ArrayList<>();
        }
        return context.questFrontier().stream()
                .filter(q -> !shown.contains(q.questId()))
                .collect(Collectors.toMap(QuestRef::questId, q -> q, (a, b) -> a, LinkedHashMap::new))
                .values().stream()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static List<ChallengeTemplate> candidates(List<ChallengeTemplate> source, DailyContext context,
                                                      Set<String> used) {
        return source.stream()
                .filter(t -> context.supports(t.type()) && t.eligibleAt(context.level()) && !used.contains(t.id()))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static List<ChallengeTemplate> ofTier(List<ChallengeTemplate> source, String tier) {
        return source.stream().filter(t -> t.tier().equals(tier)).toList();
    }

    private static Set<String> templateIds(List<DailyAssignment> assignments) {
        return assignments.stream().map(DailyAssignment::templateId).collect(Collectors.toSet());
    }

    private static List<DailyAssignment> except(List<DailyAssignment> assignments, int slot) {
        return assignments.stream().filter(a -> a.slot() != slot).toList();
    }

    /** The templates sharing no type and target with another assignment, or all when every template does. */
    private static List<ChallengeTemplate> preferDistinct(List<ChallengeTemplate> source,
                                                          List<DailyAssignment> others) {
        List<ChallengeTemplate> distinct = source.stream()
                .filter(t -> others.stream().noneMatch(a -> a.type() == t.type() && a.target().equals(t.target())))
                .toList();
        return distinct.isEmpty() ? source : distinct;
    }

    private static Optional<ChallengeTemplate> draw(List<ChallengeTemplate> pool, RandomGenerator random) {
        if (pool.isEmpty()) {
            return Optional.empty();
        }
        long total = 0;
        for (ChallengeTemplate template : pool) {
            total = Math.addExact(total, template.weight());
        }
        long roll = random.nextLong(total);
        for (ChallengeTemplate template : pool) {
            roll -= template.weight();
            if (roll < 0) {
                return Optional.of(template);
            }
        }
        throw new IllegalStateException("weighted draw out of range");
    }

    private DailyAssignment fromTemplate(ChallengeTemplate t, int slot, boolean bonus) {
        DailyConfig.Reward reward = bonus ? bonusReward : daily.tierRewards().getOrDefault(t.tier(), flatReward);
        return new DailyAssignment(slot, t.id(), t.type(), t.target(), t.description(), t.amount(), 0, bonus,
                reward.xp(), reward.coins(), false);
    }

    private DailyAssignment fromQuest(QuestRef quest, int slot) {
        return new DailyAssignment(slot, DailyAssignment.QUEST_TEMPLATE_ID, ChallengeType.COMPLETE_QUEST,
                quest.questId(), "Complete quest: " + quest.title(), 1, 0, true, bonusReward.xp(),
                bonusReward.coins(), false);
    }

    private int increment(DailyAssignment assignment, GameplayEvent event) {
        ChallengeType type = assignment.type();
        String target = assignment.target();
        return switch (event) {
            case GameplayEvent.ItemCrafted e -> targets.matches(type, target, e.itemId()) ? e.count() : 0;
            case GameplayEvent.ItemObtained e -> targets.matches(type, target, e.itemId()) ? e.count() : 0;
            case GameplayEvent.BlockMined e -> targets.matches(type, target, e.blockId()) ? 1 : 0;
            case GameplayEvent.MobKilled e ->
                    (e.hostile() || !ANY.equals(target)) && targets.matches(type, target, e.entityTypeId()) ? 1 : 0;
            case GameplayEvent.ActivePlaytime e -> e.minutes();
            case GameplayEvent.PokemonCaught e -> switch (type) {
                case CATCH_POKEMON -> targets.matches(type, target, e.speciesId()) ? 1 : 0;
                case CATCH_TYPE -> e.types().contains(target) ? 1 : 0;
                default -> 0;
            };
            case GameplayEvent.PokemonBattleWon e -> 1;
            case GameplayEvent.PokemonEvolved e -> 1;
            case GameplayEvent.EggHatched e -> 1;
            case GameplayEvent.QuestCompleted e -> target.equals(e.questId()) ? 1 : 0;
            case GameplayEvent.PlayerJoined e -> 0;
            case GameplayEvent.PlayerLeft e -> 0;
            case GameplayEvent.PokedexEntryAdded e -> 0;
        };
    }
}
