package io.github.saboooor.lumiview;

import java.util.LinkedHashSet;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** A two-way comparison includes only the base material and visible gear statistics. */
record GearComparison(Material type, ItemComponents.Wear wear, Map<Enchantment, Integer> levels,
                      EquipmentSlot slot, ArmorStats armor) {
    private static final int LIMIT = 5;

    static GearComparison read(ItemStack item) {
        if (!NoteItems.visible(item) || item.getAmount() != 1) return null;
        var enchantments = ItemComponents.visibleEnchantments(item);
        if (enchantments == null) return null;
        var wear = ItemComponents.toolWear(item);
        var levels = enchantments.enchantments();
        if (wear == null && levels.isEmpty()) return null;
        var slot = ItemComponents.wornSlot(item);
        var armor = slot == null ? null : ItemComponents.armorStats(item, slot);
        return new GearComparison(item.getType(), wear, levels, slot, armor);
    }

    private Component line(String owner) {
        Component line = Component.text(owner + " · ", NamedTextColor.AQUA)
                .append(Component.translatable(type, NamedTextColor.WHITE));
        if (wear == null) return line;
        return line.append(Component.text(" · " + wear.remaining() + "/" + wear.maximum() + " durability", NamedTextColor.GRAY));
    }

    Component compare(GearComparison other) {
        return compare(other, "Yours", "Theirs");
    }

    static Component hands(ItemStack held, ItemStack second, boolean worn) {
        var main = read(held);
        if (main == null) return null;
        var other = read(second);
        return other == null ? null : main.compare(other, "Main", worn ? "Worn" : "Offhand");
    }

    private Component compare(GearComparison other, String left, String right) {
        var text = Component.text().append(line(left)).appendNewline().append(other.line(right));
        if (armor != null && other.armor != null && slot == other.slot) {
            text.appendNewline().append(armor.compare(other.armor));
        }
        var effects = new LinkedHashSet<>(levels.keySet());
        effects.addAll(other.levels.keySet());
        int changes = 0;
        for (var effect : NoteItems.cursesFirst(effects)) {
            int mine = levels.getOrDefault(effect, 0), theirs = other.levels.getOrDefault(effect, 0);
            if (mine == theirs) continue;
            if (++changes > LIMIT) continue;
            boolean curse = effect.isCursed();
            var name = NoteItems.effectName(effect.description(), curse);
            if (name == null) name = Component.text("Enchantment", NamedTextColor.LIGHT_PURPLE);
            text.appendNewline().append(name).append(Component.text(" · " + level(mine) + " → " + level(theirs),
                    curse ? NamedTextColor.RED : NamedTextColor.WHITE));
        }
        if (changes > LIMIT) {
            int more = changes - LIMIT;
            text.appendNewline().append(Component.text("+ " + more + (more == 1 ? " more difference" : " more differences"),
                    NamedTextColor.GRAY));
        } else if (changes == 0) {
            text.appendNewline().append(Component.text(effects.isEmpty() ? "No enchantments" : "Same enchantments", NamedTextColor.GRAY));
        }
        return text.build();
    }

    private static String level(int level) { return level == 0 ? "—" : Integer.toString(level); }
}
