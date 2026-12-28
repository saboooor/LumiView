package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.LinkedHashMap;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A private packing list for the box or bundle in the viewer's own hand. */
record CarriedStorage(ActivityLabels labels) implements SneakInspections.Tool {
    private static final int ROWS = 5;
    private static final NamespacedKey LOCK = NamespacedKey.minecraft("lock");

    static boolean supports(Material type) {
        String name = type.name();
        return !name.startsWith("LEGACY_") && (type == Material.SHULKER_BOX || name.endsWith("_SHULKER_BOX")
                || type == Material.BUNDLE || name.endsWith("_BUNDLE"));
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (!supports(held.getType())) return;
        var offhand = player.getInventory().getItemInOffHand();
        Material type = offhand.getType();
        ShelfSearch search = null;
        if (type == Material.WRITABLE_BOOK) {
            search = ShelfSearch.from(offhand);
            if (search == null || search.terms().isEmpty()) return;
        } else if (type != Material.PAPER) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var text = preview(held, search);
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    static Component preview(ItemStack held, ShelfSearch search) {
        boolean bundle = held.getType().name().endsWith("BUNDLE");
        var display = held.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (display != null && (display.hideTooltip() || display.hiddenComponents().contains(
                bundle ? DataComponentTypes.BUNDLE_CONTENTS : DataComponentTypes.CONTAINER))) return null;
        // Paper exposes the lock component through its registry without a typed accessor.
        if (held.hasData(DataComponentTypes.CONTAINER_LOOT) || held.hasData(Registry.DATA_COMPONENT_TYPE.getOrThrow(LOCK))) return null;
        if (bundle) {
            var contents = held.getData(DataComponentTypes.BUNDLE_CONTENTS);
            return contents == null ? null : summary(held.effectiveName(), contents.contents(), search);
        }
        var contents = held.getData(DataComponentTypes.CONTAINER);
        return contents == null ? null : summary(held.effectiveName(), contents.contents(), search);
    }

    static Component summary(Component title, List<ItemStack> contents, ShelfSearch search) {
        var counts = new LinkedHashMap<ItemStack, Long>();
        boolean empty = true;
        for (ItemStack item : contents) {
            if (item.isEmpty()) continue;
            empty = false;
            if (search == null ? PacketHolograms.tooltipItem(item) == null : !search.matches(item)) continue;
            counts.merge(item.asOne(), (long) item.getAmount(), Long::sum);
        }
        if (counts.isEmpty()) {
            if (!empty && search == null) return null;
            String message = search == null ? "Empty" : "No matches";
            return title.append(Component.newline()).append(Component.text(message, NamedTextColor.GRAY));
        }
        var text = Component.text().append(title);
        if (search != null) text.append(Component.text(" · Matches", NamedTextColor.AQUA));
        int rows = 0;
        for (var entry : counts.entrySet()) {
            if (rows++ == ROWS) {
                text.appendNewline().append(Component.text("+ " + (counts.size() - ROWS) + " more", NamedTextColor.GRAY));
                break;
            }
            text.appendNewline().append(entry.getKey().effectiveName())
                    .append(Component.text(" × " + entry.getValue(), NamedTextColor.GREEN));
        }
        return text.build();
    }
}
