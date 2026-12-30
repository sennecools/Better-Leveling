package com.betterleveling.service;

import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyContext;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.daily.DailyPlanner;
import com.betterleveling.core.daily.DailyProgress;
import com.betterleveling.core.economy.CoinKeys;
import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.event.GameplayEvent;
import com.betterleveling.core.feedback.Feedback;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.LevelProgress;
import com.betterleveling.core.progression.ProgressionRecord;
import com.betterleveling.core.progression.XpClaim;
import com.betterleveling.core.progression.XpDecision;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.core.storage.Tx;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.stream.Collectors;

/** One player's mutations inside a single transaction; collects feedback in CONTRACTS.md 11 order. */
final class PlayerWork {

    private final Tx tx;
    private final RuleSet rules;
    private final boolean economy;
    private final LocalDate today;
    private final UUID player;
    private final int startLevel;
    private ProgressionRecord record;
    private boolean recordDirty;
    private Loadout loadout;
    private boolean loadoutDirty;
    private final List<OwnedCosmetic> owned;
    private Optional<DailyDay> day;
    private boolean dayDirty;
    private boolean dayAnnounce;
    private DailyXpTotals totals;
    private final List<Feedback> xpGained = new ArrayList<>();
    private final List<Feedback> challenges = new ArrayList<>();
    private final List<LevelMilestone> milestones = new ArrayList<>();
    private final List<Feedback> unlocked = new ArrayList<>();
    private final List<CoinTransaction> deposits = new ArrayList<>();
    private boolean announceState;

    private PlayerWork(Tx tx, RuleSet rules, boolean economy, LocalDate today, ProgressionRecord record,
                       boolean recordDirty) {
        this.tx = tx;
        this.rules = rules;
        this.economy = economy;
        this.today = today;
        this.player = record.player();
        this.record = record;
        this.recordDirty = recordDirty;
        this.startLevel = record.level();
        this.loadout = tx.cosmetics().loadout(player);
        this.owned = new ArrayList<>(tx.cosmetics().owned(player));
        this.day = tx.dailies().find(player, today);
        this.totals = tx.xpLedger().totals(player, today);
    }

    static Optional<PlayerWork> load(Tx tx, RuleSet rules, boolean economy, LocalDate today, UUID player) {
        return tx.progression().find(player).map(r -> new PlayerWork(tx, rules, economy, today, r, false));
    }

    /** Upserts the progression row (new player or name change) before anything else references it. */
    static PlayerWork join(Tx tx, RuleSet rules, boolean economy, LocalDate today, UUID player, String name) {
        Optional<ProgressionRecord> existing = tx.progression().find(player);
        ProgressionRecord record = existing
                .map(r -> r.lastKnownName().equals(name) ? r : r.withName(name, tx.now()))
                .orElseGet(() -> ProgressionRecord.newPlayer(player, name, tx.now()));
        boolean dirty = existing.isEmpty() || !existing.get().equals(record);
        if (dirty) {
            tx.progression().upsert(record);
        }
        PlayerWork work = new PlayerWork(tx, rules, economy, today, record, false);
        work.announceState = true;
        work.grantLevelUnlocks(record.level());
        return work;
    }

    UUID player() {
        return player;
    }

    LocalDate today() {
        return today;
    }

    ProgressionRecord record() {
        return record;
    }

    Loadout loadout() {
        return loadout;
    }

    List<String> ownedIds() {
        return owned.stream().map(OwnedCosmetic::cosmeticId).toList();
    }

    Optional<DailyDay> day() {
        return day;
    }

    long now() {
        return tx.now();
    }

    Tx tx() {
        return tx;
    }

    RuleSet rules() {
        return rules;
    }

    /** Loads or generates today with salt 0 and always announces it. */
    void ensureDay(DailyContext context) {
        if (day.isEmpty()) {
            setDay(rules.dailies().generate(player, today, context.withLevel(record.level()), random(today, 0)));
        }
        dayAnnounce = true;
    }

    void setDay(DailyDay next) {
        day = Optional.of(next);
        dayDirty = true;
        dayAnnounce = true;
    }

    void deleteDay() {
        tx.dailies().delete(player, today);
        day = Optional.empty();
        dayDirty = false;
    }

    SplittableRandom random(LocalDate date, int salt) {
        return new SplittableRandom(DailyPlanner.seed(player, date, salt));
    }

    XpDecision decide(XpClaim claim) {
        return rules.progression().decide(claim, record.level(), totals);
    }

    /** CONTRACTS.md 12.4: ledger, progression, milestones; returns granted XP. */
    long grant(XpClaim claim) {
        XpDecision decision = decide(claim);
        apply(decision);
        return decision.granted();
    }

    void apply(XpDecision decision) {
        XpSource source = decision.claim().source();
        long granted = decision.granted();
        tx.xpLedger().add(player, today, source, granted, 1);
        totals = totals.plus(source, granted, 1);
        if (granted <= 0) {
            return;
        }
        int oldLevel = record.level();
        LevelProgress progress = rules.progression().addXp(oldLevel, record.xp(), granted);
        record = record.withProgress(progress, granted, tx.now());
        recordDirty = true;
        xpGained.add(new Feedback.XpGained(player, source, granted));
        reached(oldLevel, progress.level());
    }

    /** Admin: level set, xp 0, totalXp unchanged; milestones only when raised. */
    void setLevel(int level) {
        int oldLevel = record.level();
        record = new ProgressionRecord(player, record.lastKnownName(), level, 0, record.totalXp(),
                record.createdAt(), tx.now());
        recordDirty = true;
        reached(oldLevel, level);
    }

    private void reached(int oldLevel, int newLevel) {
        for (LevelMilestone m : rules.progression().milestonesBetween(oldLevel, newLevel)) {
            boolean paying = deposit(CoinPurpose.MILESTONE_REWARD, CoinKeys.milestone(player, m.level()),
                    Integer.toString(m.level()), m.coins());
            milestones.add(paying ? m : new LevelMilestone(m.level(), 0, m.cosmeticIds(), m.claimChunks(),
                    m.forceLoadChunks(), m.homes()));
            for (String id : m.cosmeticIds()) {
                grantCosmetic(id, CosmeticSource.MILESTONE);
            }
        }
        if (newLevel > oldLevel) {
            grantLevelUnlocks(oldLevel);
        }
    }

    /** Milestone rewards wait for their milestone; unlocks at or below passedLevel are caught up without feedback. */
    private void grantLevelUnlocks(int passedLevel) {
        Set<String> rewards = rules.progression().milestonesBetween(0, rules.progression().maxLevel()).stream()
                .flatMap(m -> m.cosmeticIds().stream())
                .collect(Collectors.toSet());
        for (CosmeticDefinition definition : rules.cosmetics().all()) {
            if (!definition.unlockedByLevel() || definition.requiredLevel() > record.level()
                    || rewards.contains(definition.id())) {
                continue;
            }
            if (definition.requiredLevel() > passedLevel) {
                grantCosmetic(definition.id(), CosmeticSource.MILESTONE);
            } else {
                own(definition.id(), CosmeticSource.MILESTONE);
            }
        }
    }

    boolean grantCosmetic(String cosmeticId, CosmeticSource source) {
        if (!own(cosmeticId, source)) {
            return false;
        }
        unlocked.add(new Feedback.CosmeticUnlocked(player, cosmeticId, source));
        return true;
    }

    private boolean own(String cosmeticId, CosmeticSource source) {
        OwnedCosmetic row = new OwnedCosmetic(cosmeticId, source, tx.now());
        if (!tx.cosmetics().grant(player, row)) {
            return false;
        }
        owned.add(row);
        return true;
    }

    void setLoadout(Loadout next) {
        loadout = next;
        loadoutDirty = true;
    }

    boolean deposit(CoinPurpose purpose, String key, String target, long amount) {
        if (!economy || amount <= 0) {
            return false;
        }
        CoinTransaction row = CoinTransaction.pending(key, player, purpose, target, amount, tx.now());
        if (!tx.coinTransactions().insertIfAbsent(row)) {
            return false;
        }
        deposits.add(row);
        return true;
    }

    /** CONTRACTS.md 12.3 steps 1-3 for one buffered event. */
    void process(GameplayEvent event) {
        Optional<XpClaim> claim = rules.progression().claimFor(event);
        if (event instanceof GameplayEvent.QuestCompleted quest) {
            Optional<XpDecision> decision = claim.map(this::decide);
            boolean first = tx.questPayouts().insertIfAbsent(player, quest.questId(), quest.tier(),
                    decision.map(XpDecision::granted).orElse(0L), today, tx.now());
            if (first) {
                decision.ifPresent(this::apply);
            }
        } else {
            claim.ifPresent(this::grant);
        }
        day.ifPresent(current -> progressDay(current, event));
    }

    private void progressDay(DailyDay before, GameplayEvent event) {
        DailyProgress progress = rules.dailies().apply(before, event);
        if (progress.day().equals(before)) {
            return;
        }
        DailyDay next = progress.day();
        boolean bonusPaid = before.assignments().stream().anyMatch(a -> a.bonus() && a.paid());
        for (DailyAssignment done : progress.newlyCompleted()) {
            DailyAssignment previous = before.slot(done.slot()).orElse(null);
            if (previous == null || previous.paid() || (done.bonus() && bonusPaid)) {
                continue;
            }
            bonusPaid |= done.bonus();
            DailyAssignment paid = next.slot(done.slot()).orElseThrow().markPaid();
            next = next.with(paid);
            challenges.add(new Feedback.ChallengeCompleted(player, paid));
            if (paid.xpReward() > 0) {
                grant(new XpClaim(paid.bonus() ? XpSource.DAILY_BONUS : XpSource.DAILY_CHALLENGE, paid.xpReward()));
            }
            deposit(CoinPurpose.CHALLENGE_REWARD, CoinKeys.challenge(player, next.day(), paid.slot()),
                    next.day() + ":" + paid.slot(), paid.coinReward());
        }
        if (!next.equals(before)) {
            setDay(next);
        }
    }

    static boolean bonusCompleted(DailyDay day) {
        return day.assignments().stream().anyMatch(a -> a.bonus() && a.completed());
    }

    void announceState() {
        announceState = true;
    }

    /** Persists what changed and returns the committed facts; call once at the end of the work. */
    Commit finish() {
        if (recordDirty) {
            tx.progression().upsert(record);
        }
        if (loadoutDirty) {
            tx.cosmetics().saveLoadout(player, loadout);
        }
        if (dayDirty) {
            day.ifPresent(tx.dailies()::save);
        }
        List<Feedback> feedback = new ArrayList<>(xpGained);
        feedback.addAll(challenges);
        if (record.level() > startLevel) {
            feedback.add(new Feedback.LevelUp(player, startLevel, record.level(), milestones));
        }
        feedback.addAll(unlocked);
        ServiceState.PlayerEntry entry = ServiceState.PlayerEntry.build(record, loadout, owned, rules);
        if (dayAnnounce) {
            day.ifPresent(d -> feedback.add(new Feedback.DailyUpdated(player, d)));
        }
        if (announceState || recordDirty || loadoutDirty) {
            feedback.add(new Feedback.PlayerStateChanged(player, entry.view(), entry.loadout()));
        }
        return new Commit(entry, new ServiceState.OnlineEntry(day, totals,
                tx.xpLedger().loginStreak(player, today)), feedback, deposits, record.level() != startLevel);
    }

    /** What one committed PlayerWork changed. */
    record Commit(ServiceState.PlayerEntry entry, ServiceState.OnlineEntry online, List<Feedback> feedback,
                  List<CoinTransaction> deposits, boolean levelChanged) {

        Commit {
            feedback = List.copyOf(feedback);
            deposits = List.copyOf(deposits);
        }

        UUID player() {
            return entry.record().player();
        }
    }
}
