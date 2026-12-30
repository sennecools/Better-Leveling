package com.betterleveling.ui;

import com.betterleveling.bridge.ServerContext;
import com.betterleveling.bridge.TextGradients;
import com.betterleveling.core.config.LevelMilestone;
import com.betterleveling.core.cosmetic.CosmeticCategory;
import com.betterleveling.core.cosmetic.CosmeticDefinition;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.OwnedCosmetic;
import com.betterleveling.core.service.ActionResult;
import com.betterleveling.core.service.PlayerSnapshot;
import com.betterleveling.core.service.RuleSet;
import com.betterleveling.presentation.NoticePreferences;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

final class WardrobeMenu extends ReadOnlyMenu {

    private static final int FIRST_ENTRY = MenuLayout.ROW;
    private static final int PER_PAGE = 4 * MenuLayout.ROW;
    private static final int FIRST_TOGGLE = 48;
    private static final int CHAT_COLOR_TAB = 8;
    private static final int NAME_PLATE_TAB = 47;

    private record PurchaseOffer(String cosmeticId, long price) {
    }

    private CosmeticCategory category = CosmeticCategory.TITLE;
    private int page;

    WardrobeMenu(int containerId, Inventory inventory, ServerContext context, ServerPlayer viewer, MenuAccess access) {
        super(MenuType.GENERIC_9x6, 6, containerId, inventory, context, viewer, access, MenuScreen.WARDROBE);
    }

    @Override
    protected void draw(PlayerSnapshot snapshot) {
        tabs();
        entries(snapshot);
        toggles(snapshot);
        backButton(46);
    }

    private void tabs() {
        for (CosmeticCategory tab : CosmeticCategory.values()) {
            ItemStack icon = Icons.of(item(tab),
                    Icons.text(UiText.label(tab), tab == category ? Icons.YELLOW : Icons.WHITE), List.of());
            button(tabSlot(tab), tab == category ? Icons.glint(icon) : icon, () -> show(tab, 0));
        }
    }

    /** Slots are read by Better-UI; an older one hides the two later tabs. */
    static int tabSlot(CosmeticCategory category) {
        return switch (category) {
            case TITLE -> 0;
            case BADGE -> 1;
            case NAME_GRADIENT -> 2;
            case TRAIL -> 3;
            case JOIN_MESSAGE -> 4;
            case LEAVE_MESSAGE -> 5;
            case DEATH_MESSAGE -> 6;
            case LEVEL_UP_EFFECT -> 7;
            case CHAT_COLOR -> CHAT_COLOR_TAB;
            case NAME_PLATE -> NAME_PLATE_TAB;
        };
    }

    private void entries(PlayerSnapshot snapshot) {
        List<CosmeticDefinition> definitions = context.rules().cosmetics().byCategory(category);
        int pages = MenuLayout.pages(definitions.size(), PER_PAGE);
        page = Math.min(page, pages - 1);
        Set<String> owned = snapshot.owned().stream().map(OwnedCosmetic::cosmeticId).collect(Collectors.toSet());
        int start = page * PER_PAGE;
        for (int i = start; i < Math.min(start + PER_PAGE, definitions.size()); i++) {
            entry(FIRST_ENTRY + i - start, definitions.get(i), snapshot, owned);
        }
        if (page > 0) {
            button(45, arrow("Previous page", page, pages), () -> show(category, page - 1));
        }
        if (page < pages - 1) {
            button(53, arrow("Next page", page + 2, pages), () -> show(category, page + 1));
        }
    }

    private void entry(int slot, CosmeticDefinition definition, PlayerSnapshot snapshot, Set<String> owned) {
        RuleSet rules = context.rules();
        String id = definition.id();
        boolean equipped = snapshot.loadout().equipped(category).filter(id::equals).isPresent();
        CosmeticState state = CosmeticState.of(equipped,
                rules.cosmetics().purchaseEligibility(id, snapshot.view().level(), owned),
                context.integrations().simpleEconomy());
        PurchaseOffer offer = new PurchaseOffer(id, definition.price());
        boolean armed = state == CosmeticState.PURCHASABLE && confirm.armed(offer, tick());

        List<Component> lore = new ArrayList<>(preview(definition));
        switch (state) {
            case EQUIPPED -> lore.add(Icons.text("Equipped - click to unequip", Icons.GREEN));
            case OWNED -> lore.add(Icons.text("Owned - click to equip", Icons.YELLOW));
            default -> locked(lore, definition, state, armed);
        }
        boolean isOwned = state == CosmeticState.EQUIPPED || state == CosmeticState.OWNED;
        ItemStack icon = Icons.of(isOwned || state == CosmeticState.PURCHASABLE ? item(category) : Items.GRAY_DYE,
                Icons.text(definition.displayName(), isOwned ? Icons.WHITE : Icons.GRAY), lore);
        if (equipped || armed) {
            Icons.glint(icon);
        }
        switch (state) {
            case EQUIPPED -> button(slot, icon, () -> submit(context.leveling().unequip(viewer.getUUID(), category),
                    "Unequipped " + definition.displayName()));
            case OWNED -> button(slot, icon, () -> submit(context.leveling().equip(viewer.getUUID(), id),
                    "Equipped " + definition.displayName()));
            case PURCHASABLE -> button(slot, icon, () -> {
                if (confirm.press(offer, tick())) {
                    submit(context.leveling().purchaseCosmetic(viewer.getUUID(), id),
                            "Purchased " + definition.displayName());
                }
                render();
            });
            default -> put(slot, icon);
        }
    }

    private void locked(List<Component> lore, CosmeticDefinition definition, CosmeticState state, boolean armed) {
        if (definition.forSale()) {
            lore.add(Icons.text("Price: " + context.coins().format(definition.price()), Icons.GOLD));
        }
        OptionalInt milestone = context.rules().config().progression().milestones().stream()
                .filter(m -> m.cosmeticIds().contains(definition.id()))
                .mapToInt(LevelMilestone::level)
                .findFirst();
        milestone.ifPresent(level -> lore.add(Icons.text("Unlocked by reaching level " + level, Icons.AQUA)));
        boolean byLevel = milestone.isEmpty() && definition.unlockedByLevel();
        if (byLevel) {
            lore.add(Icons.text("Unlocked by reaching level " + definition.requiredLevel(), Icons.AQUA));
        }
        switch (state) {
            case PURCHASABLE -> lore.add(Icons.text(armed ? "Click again to confirm" : "Click to buy",
                    armed ? Icons.RED : Icons.YELLOW));
            case LEVEL_LOCKED -> lore.add(Icons.text("Requires level " + definition.requiredLevel(), Icons.RED));
            case ECONOMY_UNAVAILABLE -> lore.add(Icons.text("The economy is unavailable", Icons.RED));
            default -> {
                if (milestone.isEmpty() && !byLevel) {
                    lore.add(Icons.text("Not for sale", Icons.RED));
                }
            }
        }
    }

    private List<Component> preview(CosmeticDefinition definition) {
        String name = viewer.getScoreboardName();
        List<Integer> colors = definition.colors();
        return switch (definition.category()) {
            case TITLE -> List.of(TextGradients.gradient(definition.text(), colors));
            case BADGE -> List.of(Icons.text(definition.text(), colors.getFirst()));
            case NAME_GRADIENT -> List.of(TextGradients.gradient(name, colors));
            case JOIN_MESSAGE, LEAVE_MESSAGE, DEATH_MESSAGE -> List.of(Icons.text(
                    definition.text().replace("{player}", name), colors.isEmpty() ? Icons.WHITE : colors.getFirst()));
            case TRAIL -> List.of(Icons.text("Particle: " + definition.resourceId(), Icons.GRAY));
            case LEVEL_UP_EFFECT -> {
                MutableComponent fireworks = Icons.text(colors.isEmpty() ? "No fireworks" : "Fireworks: ", Icons.GRAY);
                Component sound = Icons.text("Sound: " + definition.resourceId(), Icons.GRAY);
                if (colors.isEmpty()) {
                    yield List.of(sound, fireworks);
                }
                MutableComponent swatches = Component.empty().append(fireworks);
                colors.forEach(color -> swatches.append(Icons.text("█", color)));
                yield List.of(sound, swatches);
            }
            case CHAT_COLOR -> List.of(TextGradients.gradient("Good game, everyone", colors));
            // Fill then border, read back by Better-UI to draw the preview.
            case NAME_PLATE -> List.of(Component.empty()
                    .append(Icons.text(name + " ", 0xFFFFFF))
                    .append(Icons.text("█", colors.getFirst()))
                    .append(Icons.text("█", colors.getLast())));
        };
    }

    private void toggles(PlayerSnapshot snapshot) {
        CosmeticToggle[] toggles = CosmeticToggle.values();
        for (int i = 0; i < toggles.length; i++) {
            CosmeticToggle toggle = toggles[i];
            boolean enabled = NoticePreferences.BETTER_UI.enabled(viewer, snapshot.loadout(), toggle);
            String label = label(toggle);
            ItemStack icon = Icons.of(enabled ? Items.LIME_DYE : Items.GRAY_DYE,
                    Icons.text(label + (enabled ? ": on" : ": off"), enabled ? Icons.GREEN : Icons.RED),
                    List.of(Icons.text("Click to turn " + (enabled ? "off" : "on"), Icons.GRAY)));
            button(FIRST_TOGGLE + i, icon, () -> submit(choose(toggle, !enabled),
                    label + (enabled ? " disabled" : " enabled")));
        }
    }

    private CompletableFuture<ActionResult> choose(CosmeticToggle toggle, boolean on) {
        if (!NoticePreferences.BETTER_UI.keeps(toggle)) {
            return context.leveling().setToggle(viewer.getUUID(), toggle, on);
        }
        // Runs right here; the future only hands a failure to the menu.
        return CompletableFuture.supplyAsync(() -> {
            NoticePreferences.BETTER_UI.set(viewer, toggle, on);
            return ActionResult.SUCCESS;
        }, Runnable::run);
    }

    private void show(CosmeticCategory next, int nextPage) {
        category = next;
        page = nextPage;
        confirm.reset();
        render();
    }

    private static ItemStack arrow(String label, int target, int pages) {
        return Icons.of(Items.SPECTRAL_ARROW, Icons.text(label, Icons.WHITE),
                List.of(Icons.text("Page " + target + " / " + pages, Icons.GRAY)));
    }

    private static String label(CosmeticToggle toggle) {
        return switch (toggle) {
            case SEE_OTHER_TRAILS -> "Other players' trails";
            case LEVEL_UP_EFFECTS -> "Level up effects";
            case XP_ACTIONBAR -> "XP action bar";
            case CHALLENGE_BOSSBAR -> "Challenge boss bar";
        };
    }

    private static Item item(CosmeticCategory category) {
        return switch (category) {
            case TITLE -> Items.NAME_TAG;
            case BADGE -> Items.PAPER;
            case NAME_GRADIENT -> Items.MAGENTA_DYE;
            case TRAIL -> Items.BLAZE_POWDER;
            case JOIN_MESSAGE -> Items.OAK_DOOR;
            case LEAVE_MESSAGE -> Items.DARK_OAK_DOOR;
            case DEATH_MESSAGE -> Items.SKELETON_SKULL;
            case LEVEL_UP_EFFECT -> Items.FIREWORK_ROCKET;
            case CHAT_COLOR -> Items.WRITABLE_BOOK;
            case NAME_PLATE -> Items.OAK_SIGN;
        };
    }
}
