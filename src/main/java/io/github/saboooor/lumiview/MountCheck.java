package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Camel;
import org.bukkit.entity.CamelHusk;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;

/** Inspect a mount without opening its inventory or interacting with its riders. */
final class MountCheck {
    private MountCheck() {}

    static Component camel(Player viewer, Camel camel) {
        String name = camel instanceof CamelHusk ? "Camel husk" : "Camel";
        if (!camel.isAdult()) return Component.text(name + " · Wait until grown", NamedTextColor.YELLOW);
        if (!ItemComponents.permitsSaddle(camel.getType())) {
            return Component.text(name + " · Saddle unavailable here", NamedTextColor.YELLOW);
        }
        var worn = camel.getEquipment().getItem(EquipmentSlot.SADDLE);
        boolean saddled = worn != null && !worn.isEmpty();
        if (saddled && !ItemComponents.saddle(worn)) return null;
        Component result = Component.text(name + (saddled ? " · Saddled" : " · Saddle to steer"),
                saddled ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
        if (camel.isSitting()) result = result.append(Component.text(" · Sitting", NamedTextColor.GOLD));
        else if (camel.isDashing()) result = result.append(Component.text(" · Dashing", NamedTextColor.GOLD));
        return result.append(Component.text(" · Visible riders " + Sightline.visibleRiders(viewer, camel) + "/2", NamedTextColor.AQUA));
    }
}
