package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;

/** Prices from explicitly selected rows. Never retain an inventory, merchant or recipe. */
final class TradeNotes {
    private static final int LIMIT = 5;
    private static final Pattern ENCHANTMENT_KEY = Pattern.compile("enchantment\\.[a-z0-9._/-]{1,120}");
    private final UUID trader;
    private final LinkedHashMap<Integer, Component> rows = new LinkedHashMap<>();

    TradeNotes(AbstractVillager merchant) { trader = merchant.getUniqueId(); }

    boolean matches(AbstractVillager merchant) { return trader.equals(merchant.getUniqueId()); }

    static boolean recording(Player buyer, AbstractVillager merchant) {
        var book = buyer.getInventory().getItemInOffHand();
        return book.getType() == Material.WRITABLE_BOOK && !ItemComponents.hidesName(book)
                && merchant.getTrader() == buyer && MobLabels.visiblePoint(buyer, merchant) != null;
    }

    void select(int index, MerchantRecipe trade) {
        rows.remove(index);
        var ingredients = trade.getIngredients();
        if (ingredients.isEmpty() || ingredients.size() > 2) return;
        var price = trade.getAdjustedIngredient1();
        var result = trade.getResult();
        if (!visible(price) || !visible(result) || ingredients.size() == 2 && !visible(ingredients.getLast())) return;
        var row = Component.text("#" + (index + 1) + " · ", NamedTextColor.AQUA).append(amount(price));
        if (ingredients.size() == 2) row = row.append(Component.text(" + ")).append(amount(ingredients.getLast()));
        long left = (long) trade.getMaxUses() - trade.getUses();
        row = row.append(Component.text(" → ")).append(product(result))
                .append(left <= 0 ? Component.text(" · Sold out", NamedTextColor.RED)
                        : Component.text(" · " + left + " left", NamedTextColor.GRAY));
        rows.putLast(index, row);
        if (rows.size() > LIMIT) rows.pollFirstEntry();
    }

    private static boolean visible(ItemStack item) {
        return item != null && !item.isEmpty() && !ItemComponents.hidesName(item);
    }

    private static Component amount(ItemStack item) {
        return Component.text(item.getAmount() + " × ", NamedTextColor.WHITE)
                .append(Component.translatable(item.getType()));
    }

    static Component product(ItemStack result) {
        Component text = amount(result);
        var data = ItemComponents.visibleEnchantments(result);
        if (data == null) return text;
        var effects = data.enchantments();
        int shown = 0;
        for (var entry : effects.entrySet()) {
            if (shown == 2) return text.append(Component.text(" +" + (effects.size() - shown) + " more", NamedTextColor.GRAY));
            var enchantment = entry.getKey();
            var name = effect(enchantment.description(), entry.getValue(), enchantment.getMaxLevel());
            if (name == null) continue;
            text = text.append(Component.text(shown++ == 0 ? " · " : ", ", NamedTextColor.GRAY)).append(name);
        }
        return text;
    }

    // Preserve client translation without carrying interactive styles or custom child components into chat.
    static Component effect(Component description, int level, int maximum) {
        Component name;
        if (description instanceof TranslatableComponent translated && translated.arguments().isEmpty()
                && ENCHANTMENT_KEY.matcher(translated.key()).matches()) {
            name = Component.translatable(translated.key(), NamedTextColor.LIGHT_PURPLE);
        } else {
            String caption = ActivityLabels.caption(description);
            if (caption == null) return null;
            name = Component.text(caption, NamedTextColor.LIGHT_PURPLE);
        }
        if (level == 1 && maximum == 1) return name;
        Component rank = level >= 1 && level <= 10 ? Component.translatable("enchantment.level." + level)
                : Component.text(level);
        return name.appendSpace().append(rank);
    }

    void show(Player buyer) {
        if (rows.isEmpty()) return;
        var text = Component.text().append(Component.text("Private quotes · At selection", NamedTextColor.GOLD));
        for (var row : rows.values()) text.appendNewline().append(row);
        buyer.sendMessage(text.build());
    }
}
