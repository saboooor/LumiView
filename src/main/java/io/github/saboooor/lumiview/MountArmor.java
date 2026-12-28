package io.github.saboooor.lumiview;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.AbstractNautilus;
import org.bukkit.entity.Tameable;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Compare the body slot's contributions, independent of the mount's own attributes. */
record MountArmor(int armor, int toughness, int resistance) {
    private static final MountArmor EMPTY = new MountArmor(0, 0, 0);

    static boolean horse(Material type) {
        return type.name().endsWith("_HORSE_ARMOR");
    }

    static boolean nautilus(Material type) {
        return type.name().endsWith("_NAUTILUS_ARMOR");
    }

    static boolean tool(Material type) {
        return type != null && (horse(type) || nautilus(type));
    }

    static Component preview(Tameable mount, UUID viewer, ItemStack sample) {
        if (!(mount instanceof AbstractHorse || mount instanceof AbstractNautilus)
                || !mount.isAdult() || !PetCare.ownedBy(mount, viewer)) return null;
        var offered = ItemComponents.mountArmor(sample, mount.getType());
        if (offered == null) return null;
        var worn = mount.getEquipment().getItem(EquipmentSlot.BODY);
        var current = worn == null || worn.isEmpty() ? EMPTY : ItemComponents.mountArmor(worn, mount.getType());
        return current == null ? null : current.compare(offered);
    }

    Component compare(MountArmor next) {
        Component text = change("Armor ", armor, next.armor, "");
        if (toughness != 0 || next.toughness != 0) {
            text = text.append(change(" · Toughness ", toughness, next.toughness, ""));
        }
        if (resistance != 0 || next.resistance != 0) {
            text = text.append(change(" · Knockback resistance ", resistance, next.resistance, "%"));
        }
        return text;
    }

    private static Component change(String name, int before, int after, String unit) {
        var color = after > before ? NamedTextColor.GREEN : after < before ? NamedTextColor.RED : NamedTextColor.GRAY;
        return Component.text(name + before + unit + " → " + after + unit, color);
    }
}
