package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.meta.CompassMeta;

/** Project a private bearing onto a nearby surface without inspecting the destination. */
record CompassReading(ActivityLabels labels) implements Listener {
    private static final String[] HEADINGS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        var player = event.getPlayer();
        if (!event.isSneaking() || player.isDead() || player.hasActiveItem() || !HologramGroup.ACTIVITY.visibleTo(player)) return;
        var held = player.getInventory().getItemInMainHand();
        Material type = held.getType();
        boolean recovery = type == Material.RECOVERY_COMPASS;
        if (!recovery && type != Material.COMPASS) return;
        var meta = held.hasItemMeta() ? held.getItemMeta() : null;
        if (meta != null && meta.isHideTooltip()) return;
        CompassMeta compass = meta instanceof CompassMeta bound ? bound : null;
        if (!recovery && (compass == null || !compass.hasLodestone() || !compass.isLodestoneTracked())) return;

        Location eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        Location target = recovery ? player.getLastDeathLocation() : compass.getLodestone();
        Component title = Component.text(recovery ? "Last death" : "Lodestone", NamedTextColor.AQUA);
        Component reading = target != null && target.isWorldLoaded() && target.getWorld() == eye.getWorld()
                ? Component.text(bearing(player.getLocation(), target), NamedTextColor.GREEN)
                : Component.text("No signal here", NamedTextColor.GRAY);
        var point = Sightline.label(hit.getHitPosition().toLocation(eye.getWorld()), hit.getHitBlockFace());
        labels.showInspection(player, point, title.append(Component.newline()).append(reading));
    }

    static String bearing(Location origin, Location target) {
        long x = (long) target.getBlockX() - origin.getBlockX();
        long y = (long) target.getBlockY() - origin.getBlockY();
        long z = (long) target.getBlockZ() - origin.getBlockZ();
        String height = Math.abs(y) + (y > 0 ? " above" : " below");
        if (x == 0 && z == 0) return y == 0 ? "Here" : height;
        // Zero points north (negative Z), increasing clockwise toward positive X.
        int octant = (int) Math.round(Math.atan2(x, -z) * 4 / Math.PI);
        long distance = Math.round(Math.hypot(x, z));
        return HEADINGS[Math.floorMod(octant, 8)] + " · " + distance + (distance == 1 ? " block" : " blocks")
                + (y == 0 ? "" : " · " + height);
    }
}
