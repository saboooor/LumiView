package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;

/** Prices from explicitly selected rows. Never retain an inventory, merchant or recipe. */
final class TradeNotes {
    private static final int LIMIT = 5;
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
        row = row.append(Component.text(" → ")).append(amount(result))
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

    void show(Player buyer) {
        if (rows.isEmpty()) return;
        var text = Component.text().append(Component.text("Private quotes · At selection", NamedTextColor.GOLD));
        for (var row : rows.values()) text.appendNewline().append(row);
        buyer.sendMessage(text.build());
    }
}
