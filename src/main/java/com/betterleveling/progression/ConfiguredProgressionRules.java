package com.betterleveling.progression;

import com.betterleveling.core.Checks;
import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.core.config.CobblemonXp;
import com.betterleveling.core.config.DiminishingBand;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.config.ProgressionConfig;
import com.betterleveling.core.config.StarTier;
import com.betterleveling.core.config.XpConfig;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.LevelProgress;
import com.betterleveling.core.progression.ProgressionRules;
import com.betterleveling.core.progression.XpClaim;
import com.betterleveling.core.progression.XpDecision;
import com.betterleveling.core.progression.XpSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** CONTRACTS.md section 6. */
public final class ConfiguredProgressionRules implements ProgressionRules {

    private final ProgressionConfig progression;
    private final XpConfig xp;
    private final long[] xpForNextLevel;

    /** Throws ArithmeticException when the configured curve overflows a long. */
    public ConfiguredProgressionRules(BetterLevelingConfig config) {
        Objects.requireNonNull(config, "config");
        this.progression = config.progression();
        this.xp = config.xp();
        int max = progression.maxLevel();
        this.xpForNextLevel = new long[max + 1];
        for (int level = 1; level < max; level++) {
            long l = level;
            long quadratic = Math.multiplyExact(progression.curveQuadraticPermille(), Math.multiplyExact(l, l)) / 1000;
            xpForNextLevel[level] = Math.addExact(Math.addExact(progression.curveBase(),
                    Math.multiplyExact(progression.curveLinear(), l)), quadratic);
        }
    }

    @Override
    public int maxLevel() {
        return progression.maxLevel();
    }

    @Override
    public long xpForNextLevel(int level) {
        return level >= 1 && level < progression.maxLevel() ? xpForNextLevel[level] : 0;
    }

    @Override
    public int star(int level) {
        Checks.positive(level, "level");
        return Math.min(level / progression.levelsPerStar(), progression.starTiers().size() - 1);
    }

    @Override
    public StarTier starTier(int star) {
        Checks.range(star, 0, progression.starTiers().size() - 1, "star");
        return progression.starTiers().get(star);
    }

    @Override
    public String formattedStar(int level) {
        return "[" + starTier(star(level)).icon() + level + "]";
    }

    @Override
    public Optional<XpClaim> claimFor(GameplayEvent event) {
        Objects.requireNonNull(event, "event");
        CobblemonXp cobblemon = xp.cobblemon();
        return switch (event) {
            case GameplayEvent.PlayerJoined e -> claim(XpSource.LOGIN, xp.loginXp());
            case GameplayEvent.ActivePlaytime e -> claim(XpSource.ACTIVE_TIME, Math.multiplyExact(
                    xp.activeTime().xpPerInterval(), (long) (e.minutes() / xp.activeTime().intervalMinutes())));
            case GameplayEvent.BlockMined e -> claim(XpSource.MINING, xp.mining().blocks().getOrDefault(e.blockId(), 0L));
            case GameplayEvent.MobKilled e -> claim(XpSource.COMBAT, xp.combat().entities().getOrDefault(
                    e.entityTypeId(), e.hostile() ? xp.combat().hostileDefaultXp() : 0L));
            case GameplayEvent.QuestCompleted e -> {
                List<Long> tiers = xp.quests().tierXp();
                yield claim(XpSource.QUEST, tiers.get(Math.min(e.tier(), tiers.size()) - 1));
            }
            case GameplayEvent.PokemonCaught e ->
                    claim(XpSource.COBBLEMON, e.shiny() ? cobblemon.shinyCatchXp() : cobblemon.catchXp());
            case GameplayEvent.PokemonBattleWon e -> claim(XpSource.COBBLEMON, switch (e.kind()) {
                case WILD -> cobblemon.wildBattleXp();
                case NPC -> cobblemon.npcBattleXp();
            });
            case GameplayEvent.PokemonEvolved e -> claim(XpSource.COBBLEMON, cobblemon.evolveXp());
            case GameplayEvent.EggHatched e -> claim(XpSource.COBBLEMON, cobblemon.hatchXp());
            case GameplayEvent.PokedexEntryAdded e -> claim(XpSource.COBBLEMON, cobblemon.newSpeciesXp());
            case GameplayEvent.PlayerLeft e -> Optional.empty();
            case GameplayEvent.ItemCrafted e -> Optional.empty();
            case GameplayEvent.ItemObtained e -> Optional.empty();
        };
    }

    private static Optional<XpClaim> claim(XpSource source, long amount) {
        return amount > 0 ? Optional.of(new XpClaim(source, amount)) : Optional.empty();
    }

    @Override
    public XpDecision decide(XpClaim claim, int currentLevel, DailyXpTotals today) {
        Objects.requireNonNull(claim, "claim");
        Objects.requireNonNull(today, "today");
        Checks.positive(currentLevel, "currentLevel");
        if (currentLevel >= progression.maxLevel()) {
            return new XpDecision(claim, 0, XpDecision.Limit.MAX_LEVEL);
        }
        XpSource source = claim.source();
        if (!source.capped()) {
            return new XpDecision(claim, claim.amount(), XpDecision.Limit.NONE);
        }
        long amount = claim.amount();
        XpDecision.Limit limit = XpDecision.Limit.NONE;
        if (source == XpSource.QUEST) {
            long diminished = Math.multiplyExact(amount, questPercent(today.get(XpSource.QUEST).events())) / 100;
            if (diminished < amount) {
                amount = diminished;
                limit = XpDecision.Limit.DIMINISHED;
            }
        }
        long sourceRoom = Math.max(0, xp.dailyCap(source) - today.get(source).xp());
        if (amount > sourceRoom) {
            amount = sourceRoom;
            limit = XpDecision.Limit.SOURCE_CAP;
        }
        if (source.globalCapped()) {
            long globalRoom = Math.max(0, xp.globalDailyCap() - today.cappedTotal());
            if (amount > globalRoom) {
                amount = globalRoom;
                limit = XpDecision.Limit.GLOBAL_CAP;
            }
        }
        return new XpDecision(claim, amount, limit);
    }

    private int questPercent(int questsAlreadyCounted) {
        long bandEnd = 0;
        for (DiminishingBand band : xp.quests().diminishing()) {
            bandEnd += band.count();
            if (questsAlreadyCounted < bandEnd) {
                return band.percent();
            }
        }
        return 0;
    }

    @Override
    public LevelProgress addXp(int level, long xpIntoLevel, long granted) {
        int max = progression.maxLevel();
        Checks.range(level, 1, max, "level");
        Checks.nonNegative(xpIntoLevel, "xp");
        Checks.nonNegative(granted, "granted");
        long total = Math.addExact(xpIntoLevel, granted);
        while (level < max && total >= xpForNextLevel[level]) {
            total -= xpForNextLevel[level];
            level++;
        }
        return new LevelProgress(level, level >= max ? 0 : total);
    }

    @Override
    public PerkTargets perkTargets(int level) {
        PerkTargets targets = PerkTargets.NONE;
        for (LevelMilestone m : progression.milestones()) {
            if (m.level() > level) {
                break;
            }
            targets = targets.plus(m.claimChunks(), m.forceLoadChunks(), m.homes());
        }
        return targets;
    }

    @Override
    public List<LevelMilestone> milestonesBetween(int fromExclusive, int toInclusive) {
        return progression.milestones().stream()
                .filter(m -> m.level() > fromExclusive && m.level() <= toInclusive)
                .toList();
    }
}
