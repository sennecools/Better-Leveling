package com.betterleveling.ui;

import com.betterleveling.api.PlayerProgressionView;
import com.betterleveling.bridge.ServerContext;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.config.ProgressionConfig;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.perk.PerkTargets;
import com.betterleveling.core.progression.DailyXpTotals;
import com.betterleveling.core.progression.XpSource;
import com.betterleveling.core.service.IntegrationStatus;
import com.betterleveling.core.service.PlayerSnapshot;
import com.betterleveling.core.service.RuleSet;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

final class OverviewMenu extends ReadOnlyMenu {

    OverviewMenu(int containerId, Inventory inventory, ServerContext context, ServerPlayer viewer, MenuAccess access) {
        super(MenuType.GENERIC_9x3, 3, containerId, inventory, context, viewer, access, MenuScreen.OVERVIEW);
    }

    @Override
    protected void draw(PlayerSnapshot snapshot) {
        put(4, profile(snapshot));
        put(11, progress(snapshot));
        snapshot.xpToday().ifPresent(totals -> put(13, today(totals)));
        put(15, nextMilestone(snapshot.view().level()));
        perks(snapshot.view().level());
        if (allowed(MenuScreen.DAILIES)) {
            navigate(20, Icons.of(Items.WRITABLE_BOOK, Icons.text("Daily Challenges", Icons.YELLOW),
                    List.of(Icons.text("Click to open", Icons.GRAY))), MenuScreen.DAILIES);
        }
        if (allowed(MenuScreen.WARDROBE)) {
            navigate(24, Icons.of(Items.ENDER_CHEST, Icons.text("Wardrobe", Icons.AQUA),
                    List.of(Icons.text("Click to open", Icons.GRAY))), MenuScreen.WARDROBE);
        }
    }

    private ItemStack profile(PlayerSnapshot snapshot) {
        PlayerProgressionView view = snapshot.view();
        int color = context.rules().progression().starTier(view.star()).rgb();
        return Icons.head(viewer.getGameProfile(),
                Icons.text(view.formattedStar() + " ", color)
                        .append(Icons.text(viewer.getScoreboardName(), Icons.WHITE)),
                List.of(Icons.text("Level " + view.level(), Icons.GRAY),
                        Icons.text("Total XP: " + snapshot.progression().totalXp(), Icons.GRAY)));
    }

    private ItemStack progress(PlayerSnapshot snapshot) {
        PlayerProgressionView view = snapshot.view();
        List<Component> lore = new ArrayList<>();
        if (view.xpForNextLevel() == 0) {
            lore.add(Icons.text("Maximum level reached", Icons.GOLD));
        } else {
            lore.add(Icons.text(UiText.progressBar(view.xp(), view.xpForNextLevel()), Icons.GREEN));
            lore.add(Icons.text(view.xp() + " / " + view.xpForNextLevel() + " XP to level " + (view.level() + 1),
                    Icons.GRAY));
        }
        ProgressionConfig progression = context.rules().config().progression();
        lore.add(Icons.text(UiText.toNextStar(view.level(), view.star(), progression.levelsPerStar(),
                progression.starTiers().size() - 1), Icons.YELLOW));
        return Icons.of(Items.EXPERIENCE_BOTTLE, Icons.text("Progress", Icons.GREEN), lore);
    }

    private ItemStack today(DailyXpTotals totals) {
        RuleSet rules = context.rules();
        List<Component> lore = new ArrayList<>();
        lore.add(Icons.text("Total: " + totals.cappedTotal() + " / " + rules.config().xp().globalDailyCap(),
                Icons.WHITE));
        for (XpSource source : XpSource.values()) {
            if (source.capped()) {
                lore.add(Icons.text(UiText.label(source) + ": " + totals.get(source).xp() + " / "
                        + rules.config().xp().dailyCap(source), Icons.GRAY));
            }
        }
        return Icons.of(Items.CLOCK, Icons.text("XP today", Icons.YELLOW), lore);
    }

    private ItemStack nextMilestone(int level) {
        RuleSet rules = context.rules();
        List<LevelMilestone> ahead = rules.progression().milestonesBetween(level, rules.progression().maxLevel());
        if (ahead.isEmpty()) {
            return Icons.of(Items.NETHER_STAR, Icons.text("All milestones reached", Icons.GOLD), List.of());
        }
        LevelMilestone next = ahead.getFirst();
        IntegrationStatus integrations = context.integrations();
        List<Component> lore = new ArrayList<>();
        if (integrations.simpleEconomy() && next.coins() > 0) {
            lore.add(Icons.text("Coins: " + context.coins().format(next.coins()), Icons.GOLD));
        }
        for (String id : next.cosmeticIds()) {
            String name = rules.cosmetics().find(id).map(CosmeticDefinition::displayName).orElse(id);
            lore.add(Icons.text("Cosmetic: " + name, Icons.AQUA));
        }
        if (integrations.ftbChunks() && next.claimChunks() > 0) {
            lore.add(Icons.text("+" + next.claimChunks() + " claim chunks", Icons.GREEN));
        }
        if (integrations.ftbChunks() && next.forceLoadChunks() > 0) {
            lore.add(Icons.text("+" + next.forceLoadChunks() + " force-load chunks", Icons.GREEN));
        }
        if (integrations.ftbEssentialsHomes() && next.homes() > 0) {
            lore.add(Icons.text("+" + next.homes() + " homes", Icons.GREEN));
        }
        return Icons.of(Items.NETHER_STAR, Icons.text("Next milestone: level " + next.level(), Icons.GOLD), lore);
    }

    private void perks(int level) {
        IntegrationStatus integrations = context.integrations();
        if (!integrations.ftbChunks() && !integrations.ftbEssentialsHomes()) {
            return;
        }
        PerkTargets targets = context.rules().progression().perkTargets(level);
        List<Component> lore = new ArrayList<>();
        if (integrations.ftbChunks()) {
            lore.add(Icons.text("+" + targets.claimChunks() + " claim chunks", Icons.GRAY));
            lore.add(Icons.text("+" + targets.forceLoadChunks() + " force-load chunks", Icons.GRAY));
        }
        if (integrations.ftbEssentialsHomes()) {
            lore.add(Icons.text("+" + targets.homes() + " homes", Icons.GRAY));
        }
        put(22, Icons.of(Items.FILLED_MAP, Icons.text("Level perks", Icons.GREEN), lore));
    }
}
