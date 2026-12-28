package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.AbstractNautilus;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Camel;
import org.bukkit.entity.CamelHusk;
import org.bukkit.entity.Player;
import org.bukkit.entity.ZombieNautilus;
import org.bukkit.inventory.EquipmentSlot;

/** Inspect a mount without opening its inventory or interacting with its riders. */
final class MountCheck {
    private MountCheck() {}

    static Component camel(Player viewer, Camel camel) {
        String name = camel instanceof CamelHusk ? "Camel husk" : "Camel";
        return ride(viewer, camel, name, 2);
    }

    static Component nautilus(Player viewer, AbstractNautilus mount) {
        String name = mount instanceof ZombieNautilus ? "Zombie nautilus" : "Nautilus";
        if (mount.isTamed()) {
            if (!viewer.getUniqueId().equals(mount.getOwnerUniqueId())) return null;
        } else if (mount.isAdult()) {
            String hint = mount.isBreedItem(Material.PUFFERFISH) ? "Tame with pufferfish first" : "Tame before saddling";
            return Component.text(name + " · " + hint, NamedTextColor.YELLOW);
        }
        return ride(viewer, mount, name, 1);
    }

    private static Component ride(Player viewer, Animals mount, String name, int seats) {
        if (!mount.isAdult()) return Component.text(name + " · Wait until grown", NamedTextColor.YELLOW);
        if (!ItemComponents.permitsSaddle(mount.getType())) {
            return Component.text(name + " · Saddle unavailable here", NamedTextColor.YELLOW);
        }
        var worn = mount.getEquipment().getItem(EquipmentSlot.SADDLE);
        boolean saddled = worn != null && !worn.isEmpty();
        if (saddled && !ItemComponents.saddle(worn)) return null;
        Component result = Component.text(name + (saddled ? " · Saddled" : " · Saddle to steer"),
                saddled ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
        if (mount instanceof Camel camel) {
            if (camel.isSitting()) result = result.append(Component.text(" · Sitting", NamedTextColor.GOLD));
            else if (camel.isDashing()) result = result.append(Component.text(" · Dashing", NamedTextColor.GOLD));
        }
        return result.append(Component.text(" · Visible riders " + Sightline.visibleRiders(viewer, mount) + "/" + seats,
                NamedTextColor.AQUA));
    }
}
