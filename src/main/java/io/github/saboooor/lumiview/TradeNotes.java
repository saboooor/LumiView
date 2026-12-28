package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.MerchantRecipe;

/** Prices from explicitly selected rows. Never retain an inventory, merchant or recipe. */
final class TradeNotes {
    private static final int LIMIT = 5;
    private record Quote(Component text, Map<Material, Long> ingredients) {}

    private final UUID trader;
    private final LinkedHashMap<Integer, Quote> rows = new LinkedHashMap<>();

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
        if (!NoteItems.visible(price) || !NoteItems.visible(result)
                || ingredients.size() == 2 && !NoteItems.visible(ingredients.getLast())) return;
        var row = Component.text("#" + (index + 1) + " · ", NamedTextColor.AQUA).append(NoteItems.amount(price));
        if (ingredients.size() == 2) row = row.append(Component.text(" + ")).append(NoteItems.amount(ingredients.getLast()));
        long left = (long) trade.getMaxUses() - trade.getUses();
        row = row.append(Component.text(" → ")).append(NoteItems.describe(result))
                .append(left <= 0 ? Component.text(" · Sold out", NamedTextColor.RED)
                        : Component.text(" · " + left + " left", NamedTextColor.GRAY));
        var supplies = new LinkedHashMap<Material, Long>();
        if (left > 0) {
            supplies.put(price.getType(), (long) price.getAmount());
            if (ingredients.size() == 2) {
                var extra = ingredients.getLast();
                supplies.merge(extra.getType(), (long) extra.getAmount(), Long::sum);
            }
        }
        rows.putLast(index, new Quote(row, supplies));
        if (rows.size() > LIMIT) rows.pollFirstEntry();
    }

    void show(Player buyer) {
        if (rows.isEmpty()) return;
        var text = Component.text().append(Component.text("Private quotes · At selection", NamedTextColor.GOLD));
        var totals = new LinkedHashMap<Material, Long>();
        for (var row : rows.values()) {
            row.ingredients().forEach((type, count) -> totals.merge(type, count, Long::sum));
        }
        var copy = RequestPlan.copyList(totals);
        if (copy != null) text.appendSpace().append(copy);
        for (var row : rows.values()) text.appendNewline().append(row.text());
        buyer.sendMessage(text.build());
    }
}
