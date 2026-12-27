package com.betterleveling.ui;

import com.betterleveling.bridge.ProgressGate;
import com.betterleveling.bridge.ServerContext;
import com.betterleveling.core.config.DailyConfig;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.daily.ChallengeType;
import com.betterleveling.core.daily.DailyAssignment;
import com.betterleveling.core.daily.DailyDay;
import com.betterleveling.core.feedback.ChallengeTracker;
import com.betterleveling.core.service.PlayerSnapshot;
import com.betterleveling.presentation.NoticePreferences;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

final class DailiesMenu extends ReadOnlyMenu {

    private record RerollOffer(LocalDate day, int slot, String templateId, String target, int rerollsUsed,
                               long price) {
    }

    DailiesMenu(int containerId, Inventory inventory, ServerContext context, ServerPlayer viewer, MenuAccess access) {
        super(MenuType.GENERIC_9x5, 5, containerId, inventory, context, viewer, access, MenuScreen.DAILIES);
    }

    @Override
    protected void draw(PlayerSnapshot snapshot) {
        backButton(0);
        DailyDay day = snapshot.today().orElse(null);
        if (day == null) {
            put(13, Icons.of(Items.CLOCK, Icons.text("Challenges are loading", Icons.GRAY), List.of()));
            return;
        }
        DailyConfig config = context.rules().config().daily();
        Optional<String> paused = ProgressGate.pausedNotice(viewer);
        int freeUsed = Math.min(day.rerollsUsed(), config.freeRerollsPerDay());
        int paidUsed = Math.max(0, day.rerollsUsed() - config.freeRerollsPerDay());
        List<Component> header = new ArrayList<>(List.of(
                Icons.text("Day: " + day.day(), Icons.GRAY),
                Icons.text("Resets in " + UiText.untilReset(context.clock().instant(), config.zone()), Icons.GRAY),
                Icons.text("Free rerolls: " + freeUsed + " / " + config.freeRerollsPerDay(), Icons.GRAY),
                Icons.text("Paid rerolls: " + paidUsed + " / " + config.rerollsPerDay(), Icons.GRAY)));
        paused.ifPresent(notice -> header.add(Icons.text(notice, Icons.RED)));
        put(4, Icons.of(Items.CLOCK, Icons.text("Daily Challenges", Icons.YELLOW), header));

        boolean bossBar = NoticePreferences.BETTER_UI.enabled(viewer, snapshot.loadout(),
                CosmeticToggle.CHALLENGE_BOSSBAR);
        row(1, day, day.assignments().stream().filter(a -> !a.bonus()).toList(), bossBar, paused, config);
        row(3, day, day.assignments().stream().filter(DailyAssignment::bonus).toList(), bossBar, paused, config);
    }

    private void row(int row, DailyDay day, List<DailyAssignment> assignments, boolean bossBar,
                     Optional<String> paused, DailyConfig config) {
        int[] slots = MenuLayout.centered(row, Math.min(assignments.size(), MenuLayout.ROW));
        for (int i = 0; i < slots.length; i++) {
            DailyAssignment assignment = assignments.get(i);
            boolean closed = BonusChoices.closed(day, assignment);
            challenge(slots[i], assignment, closed, bossBar, paused);
            if (!closed) {
                reroll(slots[i] + MenuLayout.ROW, day, assignment, config);
            }
        }
    }

    private void challenge(int slot, DailyAssignment assignment, boolean closed, boolean bossBar,
                           Optional<String> paused) {
        ChallengeTracker tracker = context.challengeTracker();
        boolean tracked = tracker.tracked(viewer.getUUID()).equals(OptionalInt.of(assignment.slot()));
        List<Component> lore = new ArrayList<>();
        lore.add(Icons.text(ChallengeLore.progress(assignment), Icons.WHITE));
        lore.add(Icons.text(UiText.progressBar(assignment.progress(), assignment.required()), Icons.GREEN));
        lore.add(Icons.text(ChallengeLore.xpReward(assignment), Icons.AQUA));
        if (context.integrations().simpleEconomy() && assignment.coinReward() > 0) {
            lore.add(Icons.text("Reward: " + context.coins().format(assignment.coinReward()), Icons.GOLD));
        }
        if (!closed && !assignment.completed()) {
            paused.ifPresent(notice -> lore.add(Icons.text(notice, Icons.RED)));
        }
        if (assignment.bonus() && !closed && !assignment.completed()) {
            lore.add(Icons.text("Only the first completed bonus is paid", Icons.GRAY));
        }
        if (assignment.completed()) {
            lore.add(Icons.text("Completed", Icons.GREEN));
        } else if (closed) {
            lore.add(Icons.text("Closed - another bonus was completed", Icons.RED));
            if (tracked) {
                lore.add(Icons.text("Tracked - click to stop", Icons.YELLOW));
            }
        } else {
            lore.add(Icons.text(tracked ? "Tracked - click to stop" : "Click to track", Icons.YELLOW));
            if (!bossBar) {
                lore.add(Icons.text("The boss bar is disabled in your wardrobe settings", Icons.RED));
            }
        }
        ChallengeLore.tier(context.rules().config().daily(), assignment)
                .ifPresent(tier -> lore.add(Icons.text(tier, Icons.GRAY)));
        ItemStack icon = Icons.of(assignment.completed() ? Items.LIME_DYE
                        : closed ? Items.GRAY_DYE : item(assignment.type()),
                Icons.text((assignment.bonus() ? "Bonus: " : "") + assignment.description(),
                        assignment.completed() ? Icons.GREEN : closed ? Icons.GRAY : Icons.WHITE), lore);
        button(slot, tracked || assignment.completed() ? Icons.glint(icon) : icon, () -> {
            if (tracked) {
                tracker.untrack(viewer.getUUID());
            } else if (!assignment.completed() && !closed) {
                tracker.track(viewer.getUUID(), assignment.slot());
            }
            render();
        });
    }

    private void reroll(int slot, DailyDay day, DailyAssignment assignment, DailyConfig config) {
        if (config.totalRerollsPerDay() == 0 || assignment.completed()) {
            return;
        }
        if (day.rerollsUsed() >= config.totalRerollsPerDay()) {
            put(slot, Icons.of(Items.GRAY_DYE, Icons.text("No rerolls left", Icons.GRAY), List.of()));
            return;
        }
        boolean free = config.isFreeReroll(day.rerollsUsed());
        long price = free ? 0 : price(config.rerollPrice());
        RerollOffer offer = new RerollOffer(day.day(), assignment.slot(), assignment.templateId(), assignment.target(),
                day.rerollsUsed(), price);
        boolean armed = confirm.armed(offer, tick());
        ItemStack icon = Icons.of(Items.ENDER_PEARL, Icons.text("Reroll", Icons.AQUA), List.of(
                Icons.text(free ? "Cost: free (daily free reroll)" : costText(price), Icons.GOLD),
                Icons.text("Progress on this challenge is lost", Icons.GRAY),
                Icons.text(armed ? "Click again to confirm" : "Click to reroll", armed ? Icons.RED : Icons.YELLOW)));
        button(slot, armed ? Icons.glint(icon) : icon, () -> {
            if (current(day.day()) && confirm.press(offer, tick())) {
                submit(context.leveling().rerollDaily(viewer.getUUID(), assignment.slot()), "Challenge rerolled");
            }
            render();
        });
    }

    private boolean current(LocalDate day) {
        return snapshot().flatMap(PlayerSnapshot::today).map(today -> today.day().equals(day)).orElse(false);
    }

    private long price(long configured) {
        return context.integrations().simpleEconomy() ? configured : 0;
    }

    private String costText(long price) {
        return price == 0 ? "Cost: free" : "Cost: " + context.coins().format(price);
    }

    static Item item(ChallengeType type) {
        return switch (type) {
            case CRAFT_ITEM -> Items.CRAFTING_TABLE;
            case OBTAIN_ITEM -> Items.CHEST;
            case MINE_BLOCK -> Items.STONE;
            case KILL_MOB -> Items.ZOMBIE_HEAD;
            case ACTIVE_TIME -> Items.COMPASS;
            case CATCH_POKEMON -> Items.SNOWBALL;
            case CATCH_TYPE -> Items.SLIME_BALL;
            case DEFEAT_WILD -> Items.LEAD;
            case DEFEAT_NPC -> Items.EMERALD;
            case EVOLVE_POKEMON -> Items.AMETHYST_SHARD;
            case HATCH_EGG -> Items.EGG;
            case COMPLETE_QUEST -> Items.BOOK;
        };
    }
}
