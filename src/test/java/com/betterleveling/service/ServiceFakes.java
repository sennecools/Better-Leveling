package com.betterleveling.service;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.config.StarTier;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.PurchaseEligibility;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyContext;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.daily.DailyPlanner;
import com.betterleveling.core.daily.DailyProgress;
import com.betterleveling.core.daily.QuestRef;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.LevelProgress;
import com.betterleveling.core.progression.ProgressionRules;
import com.betterleveling.core.progression.XpClaim;
import com.betterleveling.core.progression.XpDecision;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.service.RuleSet;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** Local fakes of the core rule interfaces until fan-in (CONTRACTS.md 12.7). */
final class ServiceFakes {

    static final long REROLL_PRICE = 100;
    static final long CHALLENGE_XP = 30;
    static final long CHALLENGE_COINS = 50;
    static final long BONUS_XP = 40;
    static final long BONUS_COINS = 70;
    static final List<LevelMilestone> MILESTONES = List.of(
            new LevelMilestone(2, 100, List.of("title_two"), 2, 0, 0),
            new LevelMilestone(3, 0, List.of(), 1, 0, 1));

    private ServiceFakes() {
    }

    static RuleSet rules() {
        BetterLevelingConfig d = BetterLevelingConfig.defaults();
        DailyConfig daily = new DailyConfig("UTC", 3, 1, 1, REROLL_PRICE, 999, CHALLENGE_COINS, BONUS_COINS, 15, 7,
                d.daily().templates());
        BetterLevelingConfig config = new BetterLevelingConfig(1, d.progression(), d.xp(), daily, d.cosmetics(),
                d.presentation(), d.integrations(), d.storage());
        return new RuleSet(config, new Rules(), new Catalog(), new Planner());
    }

    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(java.time.Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return java.time.ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            MutableClock self = this;
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return zone;
                }

                @Override
                public Clock withZone(ZoneId z) {
                    return self.withZone(z);
                }

                @Override
                public Instant instant() {
                    return self.now;
                }
            };
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    /** Flat 100 XP per level, max level 10, simple source and global caps. */
    static final class Rules implements ProgressionRules {
        static final Map<XpSource, Long> CAPS = Map.of(XpSource.LOGIN, 20L, XpSource.MINING, 60L,
                XpSource.QUEST, 500L, XpSource.COMBAT, 60L, XpSource.ACTIVE_TIME, 60L,
                XpSource.DAILY_CHALLENGE, 500L, XpSource.DAILY_BONUS, 500L, XpSource.COBBLEMON, 60L);
        static final long GLOBAL = 1000;

        @Override
        public int maxLevel() {
            return 10;
        }

        @Override
        public long xpForNextLevel(int level) {
            return level < maxLevel() ? 100 : 0;
        }

        @Override
        public int star(int level) {
            return Math.min(level / 5, 2);
        }

        @Override
        public StarTier starTier(int star) {
            return new StarTier(star, "*", 0xFFFFFF);
        }

        @Override
        public String formattedStar(int level) {
            return "[*" + level + "]";
        }

        @Override
        public Optional<XpClaim> claimFor(GameplayEvent event) {
            return switch (event) {
                case GameplayEvent.PlayerJoined e -> Optional.of(new XpClaim(XpSource.LOGIN, 20));
                case GameplayEvent.BlockMined e -> Optional.of(new XpClaim(XpSource.MINING, 5));
                case GameplayEvent.MobKilled e -> Optional.of(new XpClaim(XpSource.COMBAT, 10));
                case GameplayEvent.QuestCompleted e -> Optional.of(new XpClaim(XpSource.QUEST, 50));
                default -> Optional.empty();
            };
        }

        @Override
        public XpDecision decide(XpClaim claim, int currentLevel, DailyXpTotals today) {
            if (currentLevel >= maxLevel()) {
                return new XpDecision(claim, 0, XpDecision.Limit.MAX_LEVEL);
            }
            if (claim.source() == XpSource.ADMIN) {
                return new XpDecision(claim, claim.amount(), XpDecision.Limit.NONE);
            }
            long amount = claim.amount();
            XpDecision.Limit limit = XpDecision.Limit.NONE;
            long source = Math.max(0, CAPS.get(claim.source()) - today.get(claim.source()).xp());
            if (source < amount) {
                amount = source;
                limit = XpDecision.Limit.SOURCE_CAP;
            }
            if (claim.source().globalCapped()) {
                long global = Math.max(0, GLOBAL - today.cappedTotal());
                if (global < amount) {
                    amount = global;
                    limit = XpDecision.Limit.GLOBAL_CAP;
                }
            }
            return new XpDecision(claim, amount, limit);
        }

        @Override
        public LevelProgress addXp(int level, long xp, long granted) {
            long total = xp + granted;
            int l = level;
            while (l < maxLevel() && total >= xpForNextLevel(l)) {
                total -= xpForNextLevel(l);
                l++;
            }
            return new LevelProgress(l, l >= maxLevel() ? 0 : total);
        }

        @Override
        public PerkTargets perkTargets(int level) {
            PerkTargets t = PerkTargets.NONE;
            for (LevelMilestone m : MILESTONES) {
                if (m.level() <= level) {
                    t = t.plus(m.claimChunks(), m.forceLoadChunks(), m.homes());
                }
            }
            return t;
        }

        @Override
        public List<LevelMilestone> milestonesBetween(int fromExclusive, int toInclusive) {
            return MILESTONES.stream().filter(m -> m.level() > fromExclusive && m.level() <= toInclusive).toList();
        }
    }

    static final class Catalog implements CosmeticCatalog {
        static final List<CosmeticDefinition> ALL = List.of(
                new CosmeticDefinition("title_two", CosmeticCategory.TITLE, "Two", 0, 1, "Two", List.of(0xFFFFFF), ""),
                new CosmeticDefinition("title_shop", CosmeticCategory.TITLE, "Shop", 500, 1, "Shop",
                        List.of(0xFF0000), ""),
                new CosmeticDefinition("title_elite", CosmeticCategory.TITLE, "Elite", 500, 5, "Elite",
                        List.of(0x00FF00), ""),
                new CosmeticDefinition("badge_star", CosmeticCategory.BADGE, "Star", 0, 1, "S", List.of(0xFFFF00),
                        ""));

        @Override
        public List<CosmeticDefinition> all() {
            return ALL;
        }

        @Override
        public Optional<CosmeticDefinition> find(String id) {
            return ALL.stream().filter(d -> d.id().equals(id)).findFirst();
        }

        @Override
        public List<CosmeticDefinition> byCategory(CosmeticCategory category) {
            return ALL.stream().filter(d -> d.category() == category).toList();
        }

        @Override
        public PurchaseEligibility purchaseEligibility(String id, int level, Set<String> owned) {
            Optional<CosmeticDefinition> def = find(id);
            if (def.isEmpty()) {
                return PurchaseEligibility.UNKNOWN;
            }
            if (owned.contains(id)) {
                return PurchaseEligibility.ALREADY_OWNED;
            }
            if (!def.get().forSale()) {
                return PurchaseEligibility.NOT_FOR_SALE;
            }
            return level < def.get().requiredLevel() ? PurchaseEligibility.LEVEL_TOO_LOW : PurchaseEligibility.OK;
        }

        @Override
        public boolean canEquip(String id, CosmeticCategory category, Set<String> owned) {
            return find(id).filter(d -> d.category() == category).isPresent() && owned.contains(id);
        }
    }

    /** Slots 0-2 regular; bonus choices from slot 3: up to 3 frontier quests, else one generic bonus. */
    static final class Planner implements DailyPlanner {

        @Override
        public DailyDay generate(UUID player, LocalDate day, DailyContext context, RandomGenerator random) {
            List<DailyAssignment> list = new ArrayList<>();
            list.add(regular(0, "mine_any", ChallengeType.MINE_BLOCK, "*", 3));
            list.add(regular(1, "kill_any", ChallengeType.KILL_MOB, "*", 1));
            list.add(regular(2, "craft_any", ChallengeType.CRAFT_ITEM, "*", 1));
            List<QuestRef> quests = context.supports(ChallengeType.COMPLETE_QUEST) ? context.questFrontier()
                    : List.of();
            if (quests.isEmpty()) {
                list.add(bonus(3, "mine_diamond", ChallengeType.MINE_BLOCK, "minecraft:diamond_ore"));
            } else {
                for (int i = 0; i < Math.min(3, quests.size()); i++) {
                    list.add(bonus(3 + i, DailyAssignment.QUEST_TEMPLATE_ID, ChallengeType.COMPLETE_QUEST,
                            quests.get(i).questId()));
                }
            }
            return new DailyDay(player, day, 0, true, list);
        }

        @Override
        public DailyAssignment reroll(DailyDay day, int slot, DailyContext context, RandomGenerator random) {
            DailyAssignment current = day.slot(slot).orElseThrow(IllegalArgumentException::new);
            if (current.completed()) {
                throw new IllegalArgumentException("completed");
            }
            return new DailyAssignment(slot, "obtain_any", ChallengeType.OBTAIN_ITEM, "*", "Obtain", 1, 0,
                    current.bonus(), current.xpReward(), current.coinReward(), false);
        }

        @Override
        public DailyAssignment bonus(DailyDay day, DailyContext context, RandomGenerator random) {
            throw new UnsupportedOperationException("service no longer calls bonus");
        }

        @Override
        public DailyProgress apply(DailyDay day, GameplayEvent event) {
            List<ChallengeType> types = DailyPlanner.matchableBy(event);
            boolean claimed = day.assignments().stream().anyMatch(a -> a.bonus() && a.completed());
            DailyDay next = day;
            List<DailyAssignment> done = new ArrayList<>();
            for (DailyAssignment a : day.assignments()) {
                if (a.completed() || !types.contains(a.type()) || (a.bonus() && claimed)) {
                    continue;
                }
                int add = switch (event) {
                    case GameplayEvent.BlockMined e -> "*".equals(a.target()) || a.target().equals(e.blockId()) ? 1 : 0;
                    case GameplayEvent.MobKilled e -> e.hostile() ? 1 : 0;
                    case GameplayEvent.ItemCrafted e -> e.count();
                    case GameplayEvent.ItemObtained e -> e.count();
                    case GameplayEvent.QuestCompleted e -> a.target().equals(e.questId()) ? 1 : 0;
                    default -> 0;
                };
                if (add == 0) {
                    continue;
                }
                DailyAssignment updated = a.withAddedProgress(add);
                next = next.with(updated);
                if (updated.completed()) {
                    done.add(updated);
                    claimed |= updated.bonus();
                }
            }
            return new DailyProgress(next, done);
        }

        private static DailyAssignment regular(int slot, String id, ChallengeType type, String target, int required) {
            return new DailyAssignment(slot, id, type, target, id, required, 0, false, CHALLENGE_XP, CHALLENGE_COINS,
                    false);
        }

        private static DailyAssignment bonus(int slot, String id, ChallengeType type, String target) {
            return new DailyAssignment(slot, id, type, target, id, 1, 0, true, BONUS_XP, BONUS_COINS, false);
        }
    }
}
