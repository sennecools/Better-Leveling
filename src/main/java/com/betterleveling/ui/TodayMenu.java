package com.betterleveling.ui;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.bridge.ProgressGate;
import com.betterleveling.bridge.ServerContext;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.feedback.ChallengeTracker;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.SourceTotal;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.service.PlayerSnapshot;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

final class TodayMenu extends ReadOnlyMenu {

    TodayMenu(int containerId, Inventory inventory, ServerContext context, ServerPlayer viewer, MenuAccess access) {
        super(MenuType.GENERIC_9x5, 5, containerId, inventory, context, viewer, access, MenuScreen.TODAY);
    }

    @Override
    protected void draw(PlayerSnapshot snapshot) {
        backButton(0);
        DailyConfig config = context.rules().config().daily();
        DailyDay day = snapshot.today().orElse(null);
        Optional<String> paused = ProgressGate.pausedNotice(viewer);
        List<Component> header = new ArrayList<>(List.of(
                Icons.text("Day: " + (day == null ? "-" : day.day()), Icons.GRAY),
                Icons.text("Resets in " + UiText.untilReset(context.clock().instant(), config.zone()), Icons.GRAY)));
        paused.ifPresent(notice -> header.add(Icons.text(notice, Icons.RED)));
        put(4, Icons.of(Items.CLOCK, Icons.text("Today", Icons.YELLOW), header));

        Optional<DailyXpTotals> totals = snapshot.xpToday();
        if (totals.isEmpty()) {
            put(22, Icons.of(Items.CLOCK, Icons.text("Today is loading", Icons.GRAY), List.of()));
            return;
        }
        put(10, dailyClaim(snapshot, totals.get()));
        put(12, remainingDailyXp(totals.get()));
        put(14, nextLevel(snapshot));
        put(16, challengesSummary(day, config));
        if (day != null) {
            row(2, day, day.assignments().stream().filter(a -> !a.bonus()).toList());
            row(3, day, day.assignments().stream().filter(DailyAssignment::bonus).toList());
        }
        if (allowed(MenuScreen.DAILIES)) {
            navigate(40, Icons.of(Items.WRITABLE_BOOK, Icons.text("Daily Challenges", Icons.YELLOW),
                    List.of(Icons.text("Open to track or reroll", Icons.GRAY))), MenuScreen.DAILIES);
        }
    }

    private ItemStack dailyClaim(PlayerSnapshot snapshot, DailyXpTotals totals) {
        SourceTotal login = totals.get(XpSource.LOGIN);
        boolean claimed = login.events() > 0;
        int streak = snapshot.loginStreak();
        List<Component> lore = List.of(
                Icons.text(claimed ? "Claimed today" + (login.xp() > 0 ? " (+" + login.xp() + " XP)" : "")
                        : "Not claimed yet", claimed ? Icons.GREEN : Icons.YELLOW),
                Icons.text("Login streak: " + streak + (streak == 1 ? " day" : " days"),
                        streak > 0 ? Icons.GOLD : Icons.GRAY));
        return Icons.of(claimed ? Items.LIME_DYE : Items.GRAY_DYE,
                Icons.text("Daily claim", claimed ? Icons.GREEN : Icons.YELLOW), lore);
    }

    private ItemStack remainingDailyXp(DailyXpTotals totals) {
        long cap = context.rules().config().xp().globalDailyCap();
        long used = totals.cappedTotal();
        long remaining = Math.max(0, cap - used);
        List<Component> lore = List.of(
                Icons.text("Remaining today: " + remaining + " XP", remaining > 0 ? Icons.GOLD : Icons.GRAY),
                Icons.text(UiText.progressBar(used, cap), Icons.GREEN),
                Icons.text("Daily XP: " + used + " / " + cap, Icons.GRAY));
        return Icons.of(Items.EXPERIENCE_BOTTLE, Icons.text("Remaining daily XP", Icons.GREEN), lore);
    }

    private ItemStack nextLevel(PlayerSnapshot snapshot) {
        PlayerProgressionView view = snapshot.view();
        if (view.xpForNextLevel() == 0) {
            return Icons.of(Items.NETHER_STAR, Icons.text("Remaining XP", Icons.AQUA),
                    List.of(Icons.text("Maximum level reached", Icons.GOLD)));
        }
        long remaining = Math.max(0, view.xpForNextLevel() - view.xp());
        List<Component> lore = List.of(
                Icons.text(remaining + " XP to level " + (view.level() + 1), Icons.GOLD),
                Icons.text(UiText.progressBar(view.xp(), view.xpForNextLevel()), Icons.GREEN),
                Icons.text("Level XP: " + view.xp() + " / " + view.xpForNextLevel(), Icons.GRAY));
        return Icons.of(Items.NETHER_STAR, Icons.text("Remaining XP", Icons.AQUA), lore);
    }

    private ItemStack challengesSummary(DailyDay day, DailyConfig config) {
        if (day == null) {
            return Icons.of(Items.WRITABLE_BOOK, Icons.text("Daily challenges", Icons.YELLOW),
                    List.of(Icons.text("Challenges are loading", Icons.GRAY)));
        }
        long completed = day.assignments().stream().filter(DailyAssignment::completed).count();
        boolean bonusClaimed = day.assignments().stream().anyMatch(a -> a.bonus() && a.completed());
        int used = day.rerollsUsed();
        int freeUsed = Math.min(used, config.freeRerollsPerDay());
        int paidUsed = Math.max(0, used - config.freeRerollsPerDay());
        List<Component> lore = List.of(
                Icons.text("Completed: " + completed + " / " + day.assignments().size(), Icons.WHITE),
                Icons.text("Bonus: " + (bonusClaimed ? "claimed" : "open"),
                        bonusClaimed ? Icons.GREEN : Icons.YELLOW),
                Icons.text("Free rerolls left: " + (config.freeRerollsPerDay() - freeUsed) + " / "
                        + config.freeRerollsPerDay(), Icons.GRAY),
                Icons.text("Paid rerolls left: " + Math.max(0, config.rerollsPerDay() - paidUsed) + " / "
                        + config.rerollsPerDay(), Icons.GRAY));
        return Icons.of(Items.WRITABLE_BOOK, Icons.text("Daily challenges", Icons.YELLOW), lore);
    }

    private void row(int row, DailyDay day, List<DailyAssignment> assignments) {
        int[] slots = MenuLayout.centered(row, Math.min(assignments.size(), MenuLayout.ROW));
        for (int i = 0; i < slots.length; i++) {
            DailyAssignment assignment = assignments.get(i);
            challenge(slots[i], assignment, BonusChoices.closed(day, assignment));
        }
    }

    private void challenge(int slot, DailyAssignment assignment, boolean closed) {
        ChallengeTracker tracker = context.challengeTracker();
        boolean tracked = tracker.tracked(viewer.getUUID()).equals(OptionalInt.of(assignment.slot()));
        List<Component> lore = new ArrayList<>();
        lore.add(Icons.text(ChallengeLore.progress(assignment), Icons.WHITE));
        lore.add(Icons.text(UiText.progressBar(assignment.progress(), assignment.required()), Icons.GREEN));
        lore.add(Icons.text(ChallengeLore.xpReward(assignment), Icons.AQUA));
        if (context.integrations().simpleEconomy() && assignment.coinReward() > 0) {
            lore.add(Icons.text("Reward: " + context.coins().format(assignment.coinReward()), Icons.GOLD));
        }
        if (assignment.completed()) {
            lore.add(Icons.text("Completed", Icons.GREEN));
        } else if (closed) {
            lore.add(Icons.text("Closed - another bonus was completed", Icons.RED));
        } else if (assignment.bonus()) {
            lore.add(Icons.text("Only the first completed bonus is paid", Icons.GRAY));
        }
        if (tracked) {
            lore.add(Icons.text("Tracked", Icons.YELLOW));
        }
        boolean canOpen = allowed(MenuScreen.DAILIES);
        if (canOpen) {
            lore.add(Icons.text("Click to open daily challenges", Icons.YELLOW));
        }
        ChallengeLore.tier(context.rules().config().daily(), assignment)
                .ifPresent(tier -> lore.add(Icons.text(tier, Icons.GRAY)));
        ItemStack icon = Icons.of(assignment.completed() ? Items.LIME_DYE
                        : closed ? Items.GRAY_DYE : DailiesMenu.item(assignment.type()),
                Icons.text((assignment.bonus() ? "Bonus: " : "") + assignment.description(),
                        assignment.completed() ? Icons.GREEN : closed ? Icons.GRAY : Icons.WHITE), lore);
        if (canOpen) {
            navigate(slot, tracked || assignment.completed() ? Icons.glint(icon) : icon, MenuScreen.DAILIES);
        } else {
            put(slot, icon);
        }
    }
}
