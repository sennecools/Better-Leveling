package com.betterleveling.ui;

import com.betterleveling.bridge.TextGradients;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

final class Icons {

    static final int WHITE = 0xFFFFFF;
    static final int GRAY = 0xAAAAAA;
    static final int GOLD = 0xFFAA00;
    static final int GREEN = 0x55FF55;
    static final int RED = 0xFF5555;
    static final int YELLOW = 0xFFFF55;
    static final int AQUA = 0x55FFFF;

    private Icons() {
    }

    static MutableComponent text(String text, int rgb) {
        return TextGradients.colored(text, rgb);
    }

    static ItemStack of(Item item, Component name, List<? extends Component> lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, upright(name));
        stack.set(DataComponents.LORE, new ItemLore(lore.stream().<Component>map(Icons::upright).toList()));
        stack.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        return stack;
    }

    static ItemStack glint(ItemStack stack) {
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    private static Component upright(Component component) {
        return Component.empty().withStyle(style -> style.withItalic(false)).append(component);
    }
}
