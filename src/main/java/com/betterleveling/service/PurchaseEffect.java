package com.betterleveling.service;

import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.cosmetic.CosmeticCatalog;
import com.betterleveling.core.cosmetic.CosmeticSource;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyContext;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.economy.CoinPurpose;
import com.betterleveling.core.economy.CoinTransaction;
import com.betterleveling.core.service.ActionResult;
import com.betterleveling.core.service.RuleSet;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** The effect a purchase or free action applies; check runs before reserving and again before applying. */
sealed interface PurchaseEffect {

    CoinPurpose purpose();

    String target();

    String reason();

    ActionResult check(PlayerWork work);

    void apply(PlayerWork work);

    default ActionResult checkAndApply(PlayerWork work) {
        ActionResult result = check(work);
        if (result == ActionResult.SUCCESS) {
            apply(work);
        }
        return result;
    }

    record Cosmetic(String cosmeticId) implements PurchaseEffect {

        public Cosmetic {
            Objects.requireNonNull(cosmeticId, "cosmeticId");
        }

        @Override
        public CoinPurpose purpose() {
            return CoinPurpose.COSMETIC_PURCHASE;
        }

        @Override
        public String target() {
            return cosmeticId;
        }

        @Override
        public String reason() {
            return "Better Leveling: cosmetic " + cosmeticId;
        }

        @Override
        public ActionResult check(PlayerWork work) {
            return checkPurchase(work.rules().cosmetics(), cosmeticId, work.record().level(), work.ownedIds());
        }

        @Override
        public void apply(PlayerWork work) {
            work.grantCosmetic(cosmeticId, CosmeticSource.PURCHASE);
        }
    }

    record Reroll(LocalDate day, int slot, DailyContext context, boolean paid, int expectedRerollsUsed)
            implements PurchaseEffect {

        public Reroll {
            Objects.requireNonNull(day, "day");
            Objects.requireNonNull(context, "context");
        }

        @Override
        public CoinPurpose purpose() {
            return CoinPurpose.REROLL_PURCHASE;
        }

        @Override
        public String target() {
            return day + ":" + slot;
        }

        @Override
        public String reason() {
            return "Better Leveling: daily reroll";
        }

        @Override
        public ActionResult check(PlayerWork work) {
            if (!work.today().equals(day)) {
                return ActionResult.NOT_ELIGIBLE;
            }
            ActionResult valid = checkReroll(work.day(), slot, work.rules().config().daily(), paid,
                    expectedRerollsUsed);
            if (valid != ActionResult.SUCCESS) {
                return valid;
            }
            return replacement(work).isPresent() ? ActionResult.SUCCESS : ActionResult.NOT_ELIGIBLE;
        }

        @Override
        public void apply(PlayerWork work) {
            DailyDay current = work.day().orElseThrow();
            DailyAssignment next = replacement(work).orElseThrow();
            work.setDay(current.with(next).withRerollsUsed(current.rerollsUsed() + 1));
        }

        /** Seeded by the day, so check and apply draw the same assignment within one transaction. */
        private Optional<DailyAssignment> replacement(PlayerWork work) {
            DailyDay current = work.day().orElseThrow();
            return work.rules().dailies().tryReroll(current, slot, context.withLevel(work.record().level()),
                    work.random(day, current.rerollsUsed() + 1));
        }
    }

    static ActionResult checkPurchase(CosmeticCatalog catalog, String cosmeticId, int level,
                                      Collection<String> owned) {
        return switch (catalog.purchaseEligibility(cosmeticId, level, new HashSet<>(owned))) {
            case OK -> ActionResult.SUCCESS;
            case UNKNOWN -> ActionResult.UNKNOWN_TARGET;
            case ALREADY_OWNED -> ActionResult.ALREADY_DONE;
            case NOT_FOR_SALE, LEVEL_TOO_LOW -> ActionResult.NOT_ELIGIBLE;
        };
    }

    /** Any incomplete slot, a bonus only while no bonus of the day is completed; shared reroll limit. */
    static ActionResult checkReroll(Optional<DailyDay> today, int slot, DailyConfig config, boolean paid,
                                    int expectedRerollsUsed) {
        if (today.isEmpty()) {
            return ActionResult.NOT_ELIGIBLE;
        }
        DailyDay day = today.get();
        Optional<DailyAssignment> assignment = day.slot(slot);
        if (assignment.isEmpty()) {
            return ActionResult.INVALID;
        }
        // -1 means recovery of a journaled row, whose original rerollsUsed was not persisted.
        if (expectedRerollsUsed >= 0 && day.rerollsUsed() != expectedRerollsUsed) {
            return ActionResult.NOT_ELIGIBLE;
        }
        if (assignment.get().completed() || (assignment.get().bonus() && PlayerWork.bonusCompleted(day))) {
            return ActionResult.NOT_ELIGIBLE;
        }
        if (day.rerollsUsed() >= config.totalRerollsPerDay()) {
            return ActionResult.LIMIT_REACHED;
        }
        return paid && config.isFreeReroll(day.rerollsUsed()) ? ActionResult.NOT_ELIGIBLE : ActionResult.SUCCESS;
    }

    /** Rebuilds the effect of a journaled withdraw for crash recovery; empty for deposits or unparsable rows. */
    static Optional<PurchaseEffect> of(CoinTransaction row, Function<UUID, DailyContext> contexts) {
        try {
            return switch (row.purpose()) {
                case COSMETIC_PURCHASE -> Optional.of(new Cosmetic(row.target()));
                case REROLL_PURCHASE -> {
                    int split = row.target().lastIndexOf(':');
                    yield Optional.of(new Reroll(LocalDate.parse(row.target().substring(0, split)),
                            Integer.parseInt(row.target().substring(split + 1)), contexts.apply(row.player()), true,
                            -1));
                }
                case BONUS_PURCHASE, MILESTONE_REWARD, CHALLENGE_REWARD, REFUND -> Optional.empty();
            };
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
