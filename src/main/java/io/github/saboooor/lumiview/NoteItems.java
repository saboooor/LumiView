package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Item details for private notes. Leave custom names, lore and interactive components out of chat. */
final class NoteItems {
    private static final Pattern ENCHANTMENT_KEY = Pattern.compile("enchantment\\.[a-z0-9._/-]{1,120}");

    private NoteItems() {}

    static Component copy(String title, String text) {
        return Component.text("[" + title + "]", NamedTextColor.AQUA)
                .hoverEvent(Component.text("Paste into a book and quill\n" + text))
                .clickEvent(ClickEvent.copyToClipboard(text));
    }

    static boolean recording(Player player) {
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        var book = player.getInventory().getItemInOffHand();
        return book.getType() == Material.WRITABLE_BOOK && !ItemComponents.hidesName(book);
    }

    static boolean visible(ItemStack item) {
        return item != null && !item.isEmpty() && !ItemComponents.hidesName(item);
    }

    static Component amount(ItemStack item) {
        return amount(item, item.getAmount());
    }

    static Component amount(ItemStack item, int count) {
        return Component.text(count + " × ", NamedTextColor.WHITE)
                .append(Component.translatable(item.getType()));
    }

    static Component describe(ItemStack result) {
        return describe(result, result.getAmount());
    }

    static Component describe(ItemStack result, int count) {
        Component text = amount(result, count);
        var data = ItemComponents.visibleEnchantments(result);
        if (data == null) return text;
        var effects = data.enchantments();
        int shown = 0;
        for (var enchantment : cursesFirst(effects.keySet())) {
            if (shown == 2) return text.append(Component.text(" +" + (effects.size() - shown) + " more", NamedTextColor.GRAY));
            var name = effect(enchantment.description(), effects.get(enchantment), enchantment.getMaxLevel(), enchantment.isCursed());
            if (name == null) continue;
            text = text.append(Component.text(shown++ == 0 ? " · " : ", ", NamedTextColor.GRAY)).append(name);
        }
        return text;
    }

    // Both quotes and comparisons cap the number of lines. Keep warnings ahead of ordinary effects.
    static Collection<Enchantment> cursesFirst(Collection<Enchantment> effects) {
        if (effects.size() < 2) return effects;
        var ordered = new ArrayList<>(effects);
        ordered.sort(Comparator.comparing(Enchantment::isCursed).reversed());
        return ordered;
    }

    // Preserve client translation without carrying interactive styles or custom child components into chat.
    static Component effectName(Component description, boolean curse) {
        var color = curse ? NamedTextColor.RED : NamedTextColor.LIGHT_PURPLE;
        if (description instanceof TranslatableComponent translated && translated.arguments().isEmpty()
                && ENCHANTMENT_KEY.matcher(translated.key()).matches()) {
            return Component.translatable(translated.key(), color);
        }
        String caption = ActivityLabels.caption(description);
        if (caption == null && curse) caption = "Curse";
        return caption == null ? null : Component.text(caption, color);
    }

    static Component effect(Component description, int level, int maximum, boolean curse) {
        Component name = effectName(description, curse);
        if (name == null) return null;
        if (level == 1 && maximum == 1) return name;
        Component rank = level >= 1 && level <= 10 ? Component.translatable("enchantment.level." + level)
                : Component.text(level);
        return name.appendSpace().append(rank);
    }
}
