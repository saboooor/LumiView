package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Project a private bearing onto a nearby surface without inspecting the destination. */
record CompassReading(ActivityLabels labels, SpyglassPins pins) implements SneakInspections.Tool {
    private static final String[] HEADINGS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        boolean recovery = type == Material.RECOVERY_COMPASS;
        if (!recovery && type != Material.COMPASS) return;
        if (ItemComponents.hidesCompass(held)) return;
        var tracker = recovery ? null : ItemComponents.lodestone(held);
        if (tracker != null && !tracker.tracked()) return;
        var other = player.getInventory().getItemInOffHand();
        if (other.getType() == Material.FEATHER) {
            if (NoteItems.visible(other)) labels.toggleGuide(player, CompassGuide.read(player, type, tracker, pins), pins);
            return;
        }
        boolean respawn = !recovery && tracker == null && other.getType() == Material.PAPER;
        SpyglassPins.Destination marker = null;
        if (!recovery && tracker == null && !respawn) {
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
        } else if (tracker != null) {
            target = tracker.location();
            if (target == null) return; // Missing lodestone or unloaded world, never a plain compass.
            name = "Lodestone";
        } else if (respawn) {
            // Read the saved position without loading a chunk or validating the bed or anchor.
            target = player.getRespawnLocation(false);
            name = "Saved respawn";
        } else {
            target = marker.block();
            name = marker.caption() == null ? "Spyglass marker" : marker.caption();
        }
        boolean local = target != null && target.isWorldLoaded() && target.getWorld() == eye.getWorld();
        if (respawn && local) name += spawnMatch(hit.getHitBlock(), target);
        if (recovery && local && other.getType() == Material.WRITABLE_BOOK && NoteItems.recording(player)
                && CompassGuide.coordinatesVisible(player.getWorld())) {
            player.sendMessage(WaypointBook.note(player, target, name, name));
        }
        Component title = Component.text(name, NamedTextColor.AQUA);
        Component reading = local
                ? Component.text(bearing(player.getLocation(), target), NamedTextColor.GREEN)
                : Component.text("No signal here", NamedTextColor.GRAY);
        var point = Sightline.label(eye, hit);
        labels.showInspection(player, point, title.append(Component.newline()).append(reading));
    }

    // Compare the visible block with a saved point in this world. Vanilla saves the bed head.
    static String spawnMatch(Block block, Location target) {
        Material type = block.getType();
        boolean anchor = type == Material.RESPAWN_ANCHOR;
        if (!anchor && !type.name().endsWith("_BED")) return "";
        int x = block.getX(), z = block.getZ();
        if (!anchor && block.getBlockData() instanceof Bed bed && bed.getPart() == Bed.Part.FOOT) {
            var facing = bed.getFacing();
            x += facing.getModX();
            z += facing.getModZ();
        }
        if (target.getBlockX() != x || target.getBlockY() != block.getY() || target.getBlockZ() != z) return " · Elsewhere";
        return anchor ? " · This anchor" : " · This bed";
    }

    static String bearing(Location origin, Location target) {
        return bearing(origin, target, true);
    }

    static String bearing(Location origin, Location target, boolean elevation) {
        long x = (long) target.getBlockX() - origin.getBlockX();
        long y = elevation ? (long) target.getBlockY() - origin.getBlockY() : 0;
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
