package com.betterleveling.daily;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.ChallengeTemplate;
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
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/** Config-driven daily challenge planner; CONTRACTS.md section 8. */
public final class ConfiguredDailyPlanner implements DailyPlanner {

    public static final int MAX_QUEST_BONUS_CHOICES = 3;

    private static final String ANY = "*";

    private final List<ChallengeTemplate> templates;
    private final List<ChallengeTemplate> generic;
    private final int picksPerDay;
    private final boolean questBonuses;
    private final long challengeXp;
    private final long challengeCoins;
    private final long bonusXp;
    private final long bonusCoins;

    public ConfiguredDailyPlanner(BetterLevelingConfig config) {
        Objects.requireNonNull(config, "config");
        this.templates = config.daily().templates();
        this.generic = templates.stream()
                .filter(t -> t.type().requirement() == ChallengeType.Requirement.NONE)
                .toList();
        this.picksPerDay = config.daily().picksPerDay();
        this.questBonuses = config.daily().questChallengeWeight() > 0;
        this.challengeXp = config.xp().dailyChallengeXp();
        this.challengeCoins = config.daily().challengeCoins();
        this.bonusXp = config.xp().dailyBonusXp();
        this.bonusCoins = config.daily().bonusCoins();
    }

    @Override
    public DailyDay generate(UUID player, LocalDate day, DailyContext context, RandomGenerator random) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(random, "random");
        List<ChallengeTemplate> pool = supported(templates, context, Set.of());
        List<DailyAssignment> picked = new ArrayList<>();
        for (int slot = 0; slot < picksPerDay; slot++) {
            picked.add(fromTemplate(pool.remove(draw(pool, random)), slot, false));
        }
        List<QuestRef> quests = eligibleQuests(context, Set.of());
        int slot = picksPerDay;
        while (!quests.isEmpty() && slot < picksPerDay + MAX_QUEST_BONUS_CHOICES) {
            picked.add(fromQuest(quests.remove(random.nextInt(quests.size())), slot++));
        }
        if (slot == picksPerDay) {
            Set<String> used = picked.stream().map(DailyAssignment::templateId).collect(Collectors.toSet());
            picked.add(genericBonus(used, null, slot, random));
        }
        return new DailyDay(player, day, 0, true, picked);
    }

    @Override
    public DailyAssignment reroll(DailyDay day, int slot, DailyContext context, RandomGenerator random) {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(random, "random");
        DailyAssignment current = day.slot(slot)
                .orElseThrow(() -> new IllegalArgumentException("no assignment in slot " + slot));
        if (current.completed()) {
            throw new IllegalArgumentException("slot " + slot + " is completed");
        }
        Set<String> usedTemplates = usedTemplates(day);
        if (current.bonus()) {
            if (bonusClaimed(day)) {
                throw new IllegalArgumentException("a bonus challenge was already completed today");
            }
            return bonusChoice(day, usedTemplates, current.templateId(), slot, context, random);
        }
        List<ChallengeTemplate> pool = supported(templates, context, usedTemplates);
        if (pool.isEmpty()) {
            pool = except(generic, current.templateId());
        }
        return fromTemplate(pool.get(draw(pool, random)), slot, false);
    }

    @Override
    public DailyAssignment bonus(DailyDay day, DailyContext context, RandomGenerator random) {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(random, "random");
        int next = day.assignments().stream().mapToInt(DailyAssignment::slot).max().orElse(-1) + 1;
        int slot = Math.max(picksPerDay, next);
        return bonusChoice(day, usedTemplates(day), null, slot, context, random);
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

    private DailyAssignment bonusChoice(DailyDay day, Set<String> usedTemplates, String currentTemplate, int slot,
                                        DailyContext context, RandomGenerator random) {
        Set<String> shownQuests = day.assignments().stream()
                .filter(a -> a.type() == ChallengeType.COMPLETE_QUEST)
                .map(DailyAssignment::target)
                .collect(Collectors.toSet());
        List<QuestRef> quests = eligibleQuests(context, shownQuests);
        if (!quests.isEmpty()) {
            return fromQuest(quests.get(random.nextInt(quests.size())), slot);
        }
        return genericBonus(usedTemplates, currentTemplate, slot, random);
    }

    private DailyAssignment genericBonus(Set<String> usedTemplates, String currentTemplate, int slot,
                                         RandomGenerator random) {
        List<ChallengeTemplate> pool = generic.stream().filter(t -> !usedTemplates.contains(t.id()))
                .collect(Collectors.toCollection(ArrayList::new));
        if (pool.isEmpty()) {
            pool = except(generic, currentTemplate);
        }
        return fromTemplate(pool.get(draw(pool, random)), slot, true);
    }

    private List<QuestRef> eligibleQuests(DailyContext context, Set<String> shown) {
        if (!questBonuses || !context.supports(ChallengeType.COMPLETE_QUEST)) {
            return new ArrayList<>();
        }
        return context.questFrontier().stream()
                .filter(q -> !shown.contains(q.questId()))
                .collect(Collectors.toMap(QuestRef::questId, q -> q, (a, b) -> a, LinkedHashMap::new))
                .values().stream()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static List<ChallengeTemplate> supported(List<ChallengeTemplate> source, DailyContext context,
                                                     Set<String> used) {
        return source.stream()
                .filter(t -> context.supports(t.type()) && !used.contains(t.id()))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static List<ChallengeTemplate> except(List<ChallengeTemplate> source, String templateId) {
        return source.stream().filter(t -> !t.id().equals(templateId))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static Set<String> usedTemplates(DailyDay day) {
        return day.assignments().stream().map(DailyAssignment::templateId).collect(Collectors.toSet());
    }

    private static int draw(List<ChallengeTemplate> pool, RandomGenerator random) {
        long total = 0;
        for (ChallengeTemplate template : pool) {
            total = Math.addExact(total, template.weight());
        }
        if (total <= 0) {
            throw new IllegalStateException("no daily challenge candidates");
        }
        long roll = random.nextLong(total);
        for (int i = 0; i < pool.size(); i++) {
            roll -= pool.get(i).weight();
            if (roll < 0) {
                return i;
            }
        }
        throw new IllegalStateException("weighted draw out of range");
    }

    private DailyAssignment fromTemplate(ChallengeTemplate t, int slot, boolean bonus) {
        return new DailyAssignment(slot, t.id(), t.type(), t.target(), t.description(), t.amount(), 0, bonus,
                bonus ? bonusXp : challengeXp, bonus ? bonusCoins : challengeCoins, false);
    }

    private DailyAssignment fromQuest(QuestRef quest, int slot) {
        return new DailyAssignment(slot, DailyAssignment.QUEST_TEMPLATE_ID, ChallengeType.COMPLETE_QUEST,
                quest.questId(), "Complete quest: " + quest.title(), 1, 0, true, bonusXp, bonusCoins, false);
    }

    private static int increment(DailyAssignment assignment, GameplayEvent event) {
        String target = assignment.target();
        return switch (event) {
            case GameplayEvent.ItemCrafted e -> matches(target, e.itemId()) ? e.count() : 0;
            case GameplayEvent.ItemObtained e -> matches(target, e.itemId()) ? e.count() : 0;
            case GameplayEvent.BlockMined e -> matches(target, e.blockId()) ? 1 : 0;
            case GameplayEvent.MobKilled e ->
                    target.equals(e.entityTypeId()) || (ANY.equals(target) && e.hostile()) ? 1 : 0;
            case GameplayEvent.ActivePlaytime e -> e.minutes();
            case GameplayEvent.PokemonCaught e -> switch (assignment.type()) {
                case CATCH_POKEMON -> matches(target, e.speciesId()) ? 1 : 0;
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

    private static boolean matches(String target, String id) {
        return ANY.equals(target) || target.equals(id);
    }
}
