package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Boat;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

/** Plan transport without moving anyone or opening a chest boat. */
final class BoatTrip {
    // All standard boats and rafts use this width. Boarding requires a strictly narrower mob.
    private static final double WIDTH = 1.375;

    private BoatTrip() {}

    static boolean tool(Material type) {
        String name = type.name();
        return (name.endsWith("_BOAT") || name.endsWith("_RAFT")) && !name.startsWith("LEGACY_");
    }

    static boolean target(Entity entity) {
        return entity instanceof Boat || entity instanceof Mob || entity instanceof Player;
    }

    static void inspect(Player viewer, Material held) {
        var hit = Sightline.matchingEntity(viewer, viewer.getEyeLocation(), 6, BoatTrip::target);
        if (hit == null || !MobLabels.visibleMob(viewer, hit)) return;
        var result = reading(viewer, held, hit);
        if (result != null) viewer.sendActionBar(result);
    }

    static Component reading(Player viewer, Material held, Entity target) {
        boolean single = held.name().contains("_CHEST_");
        if (target instanceof Boat boat) {
            int seats = boat instanceof ChestBoat ? 1 : 2;
            int riders = Sightline.visibleRiders(viewer, boat);
            return Component.text("Visible riders " + riders + "/" + seats, NamedTextColor.AQUA)
                    .append(Component.text(single ? " · Holding 1 seat" : " · Holding 2 seats", NamedTextColor.WHITE));
        }
        if (target instanceof Player other) {
            if (!Sightline.visiblePlayer(other) || !other.canSee(viewer) || !viewer.isTrackedBy(other)) return null;
            return single ? Component.text("1 seat · Use a boat without a chest to ride together", NamedTextColor.YELLOW)
                    : Component.text("2 seats · Room for both of you", NamedTextColor.GREEN);
        }
        if (!(target instanceof Mob mob)) return null;
        if (ItemComponents.excludedFromBoats(mob.getType())) {
            return Component.text("Mob excluded from automatic boarding", NamedTextColor.YELLOW);
        }
        double width = mob.getWidth();
        if (!Double.isFinite(width) || width <= 0) return null;
        if (width >= WIDTH) return Component.text("Too wide for a boat", NamedTextColor.YELLOW);
        return single ? Component.text("Width fits · 1 seat · No room for a rower", NamedTextColor.YELLOW)
                : Component.text("Width fits · 2 seats · Load the mob first", NamedTextColor.GREEN);
    }
}
