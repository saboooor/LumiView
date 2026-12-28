package io.github.saboooor.lumiview;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Public decorative details only. Ignore the stand's hands, item names and enchantments. */
record ArmorStyle(Component pattern, Component material, Color dye) {
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET);

    static boolean supports(Material type) {
        String name = type.name();
        return name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS")
                || name.endsWith("_BOOTS") || name.endsWith("_ARMOR");
    }

    static Component outfit(ArmorStand stand) {
        if (!stand.isValid() || stand.isMarker() || !stand.isVisible()) return null;
        Component result = null;
        for (var slot : ARMOR) {
            ItemStack item = stand.getItem(slot);
            if (item == null || item.isEmpty() || !supports(item.getType())) continue;
            Component style = reading(item);
            if (style == null) continue;
            String part = switch (slot) {
                case HEAD -> "Head";
                case CHEST -> "Chest";
                case LEGS -> "Legs";
                case FEET -> "Feet";
                default -> throw new IllegalStateException("Unexpected armor slot " + slot);
            };
            if (result == null) result = Component.text("Armor design", NamedTextColor.GOLD);
            result = result.appendNewline().append(Component.text(part + " · ", NamedTextColor.AQUA)).append(style);
        }
        return result;
    }

    static Component reading(ItemStack item) {
        ArmorStyle style = ItemComponents.armorStyle(item);
        if (style == null) return null;
        var line = Component.text().color(NamedTextColor.WHITE);
        if (style.pattern != null) {
            line.append(style.pattern).append(Component.text(" · ")).append(style.material);
        }
        if (style.dye != null) {
            if (style.pattern != null) line.append(Component.text(" · "));
            swatch(line, style.dye);
        }
        return line.build();
    }

    static void swatch(TextComponent.Builder line, Color dye) {
        TextColor color = TextColor.color(dye.asRGB());
        line.append(Component.text("■ ", color)).append(Component.text(color.asHexString()));
    }
}
