package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;

/** Project a private bearing onto a nearby surface without inspecting the destination. */
record CompassReading(ActivityLabels labels, SpyglassPins pins) implements SneakInspections.Tool {
    private static final String[] HEADINGS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        boolean recovery = type == Material.RECOVERY_COMPASS;
        if (!recovery && type != Material.COMPASS) return;
        var meta = held.hasItemMeta() ? held.getItemMeta() : null;
        if (meta != null && meta.isHideTooltip()) return;
        CompassMeta compass = meta instanceof CompassMeta bound ? bound : null;
        boolean lodestone = compass != null && compass.isLodestoneCompass();
        if (lodestone && (!compass.hasLodestone() || !compass.isLodestoneTracked())) return;
        boolean respawn = !recovery && !lodestone && player.getInventory().getItemInOffHand().getType() == Material.PAPER;
        Location marker = null;
        if (!recovery && !lodestone && !respawn) {
            marker = pins == null ? null : pins.destination(player);
            if (marker == null) return;
        }

        Location eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        Location target;
        String name;
        if (recovery) {
            target = player.getLastDeathLocation();
            name = "Last death";
        } else if (lodestone) {
            target = compass.getLodestone();
            name = "Lodestone";
        } else if (respawn) {
            // Read the saved position without loading a chunk or validating the bed or anchor.
            target = player.getRespawnLocation(false);
            name = "Saved respawn";
        } else {
            target = marker;
            name = "Spyglass marker";
        }
        Component title = Component.text(name, NamedTextColor.AQUA);
        Component reading = target != null && target.isWorldLoaded() && target.getWorld() == eye.getWorld()
                ? Component.text(bearing(player.getLocation(), target), NamedTextColor.GREEN)
                : Component.text("No signal here", NamedTextColor.GRAY);
        var point = Sightline.label(eye, hit);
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
