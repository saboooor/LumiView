package io.github.saboooor.lumiview;

import java.util.Locale;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.map.MapView;

/** Plan a map wall without allocating a map ID or requesting any terrain. */
record MapPlanning(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        boolean filled = held.getType() == Material.FILLED_MAP;
        if (!filled && (held.getType() != Material.MAP || ItemComponents.hidesName(held))) return;
        ItemStack other = player.getInventory().getItemInOffHand();
        if (other.getType() == Material.PAPER || filled && other.getType() == Material.MAP) {
            if (ItemComponents.hidesName(other)) return;
        } else if (filled ? other.getType() != Material.FILLED_MAP : !other.isEmpty()) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || !Boolean.FALSE.equals(eye.getWorld().getGameRuleValue(GameRules.REDUCED_DEBUG_INFO))) return;
        Component text;
        if (filled) {
            text = filled(player, eye.getWorld(), held, other);
            if (text == null) return;
        } else {
            var feet = player.getLocation();
            int scale = other.isEmpty() ? 0 : Math.min(other.getAmount(), 4);
            text = reading(feet.getBlockX(), feet.getBlockZ(), scale);
        }
        labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    private static Component filled(Player player, World world, ItemStack held, ItemStack other) {
        boolean pair = other.getType() == Material.FILLED_MAP;
        var first = ItemComponents.visibleMapId(held);
        var second = pair ? ItemComponents.visibleMapId(other) : first;
        if (first == null || second == null) return null;
        var main = player.getServer().getMap(first);
        if (main == null || main.isVirtual() || main.getWorld() != world) return null;
        if (!pair) {
            var feet = player.getLocation();
            if (other.getType() == Material.MAP) return adjacent(main, player, feet);
            return coverage(main, feet.getBlockX(), feet.getBlockZ());
        }
        var off = first.equals(second) ? main : player.getServer().getMap(second);
        if (off == null || off.isVirtual() || off.getWorld() != world) return null;
        return wall(main, off);
    }

    private static int scale(MapView map) {
        return switch (map.getScale()) {
            case CLOSEST -> 0;
            case CLOSE -> 1;
            case NORMAL -> 2;
            case FAR -> 3;
            case FARTHEST -> 4;
        };
    }

    static Component wall(MapView main, MapView off) {
        int level = scale(main), other = scale(off);
        Component title = Component.text("Map wall · North up", NamedTextColor.AQUA).appendNewline();
        if (level != other) {
            return title.append(Component.text("Match scales · Main " + level + "/4 · Offhand " + other + "/4", NamedTextColor.GOLD));
        }
        int size = 128 << level;
        long x = (long) off.getCenterX() - main.getCenterX(), z = (long) off.getCenterZ() - main.getCenterZ();
        if (x % size != 0 || z % size != 0) {
            return title.append(Component.text("Map edges don’t line up", NamedTextColor.GOLD));
        }
        if (x == 0 && z == 0) return title.append(Component.text("Both maps cover the same area", NamedTextColor.WHITE));
        return title.append(Component.text("Offhand map · " + steps(x / size, z / size, true), NamedTextColor.GREEN));
    }

    private static String steps(long x, long z, boolean wall) {
        var result = new StringJoiner(" · ");
        if (x > 0) result.add(x + (wall ? " right" : " east"));
        if (x < 0) result.add(-x + (wall ? " left" : " west"));
        if (z > 0) result.add(z + (wall ? " down" : " south"));
        if (z < 0) result.add(-z + (wall ? " up" : " north"));
        return result.toString();
    }

    static Component adjacent(MapView map, Player player, Location feet) {
        int level = scale(map), size = 128 << level;
        var face = player.getFacing();
        long west = (long) map.getCenterX() - size / 2 + face.getModX() * size;
        long north = (long) map.getCenterZ() - size / 2 + face.getModZ() * size;
        // A custom map center may be impossible to match by opening an ordinary map.
        if ((west + 64) % size != 0 || (north + 64) % size != 0) {
            return Component.text("Map edges don’t match the standard grid", NamedTextColor.GOLD);
        }
        long x = Math.clamp((long) feet.getBlockX(), west, west + size - 1);
        long z = Math.clamp((long) feet.getBlockZ(), north, north + size - 1);
        var target = new Location(feet.getWorld(), x, feet.getY(), z);
        var border = player.getWorldBorder();
        if (!feet.getWorld().getWorldBorder().isInside(target) || border != null && !border.isInside(target)) {
            return Component.text("Next panel is beyond the border", NamedTextColor.GOLD);
        }
        long dx = x - feet.getBlockX(), dz = z - feet.getBlockZ();
        String direction = face.name().toLowerCase(Locale.ROOT);
        String move = dx == 0 && dz == 0 ? "Open the empty map here" : "Move " + steps(dx, dz, false);
        String zoom = level == 0 ? "Keep the original scale" : "Then zoom out ×" + level + " · " + level + " paper";
        return Component.text("Next panel " + direction + " · Map " + level + "/4", NamedTextColor.AQUA)
                .appendNewline().append(Component.text(move, NamedTextColor.GREEN))
                .appendNewline().append(Component.text(zoom, NamedTextColor.WHITE));
    }

    static Component coverage(MapView map, int x, int z) {
        int level = scale(map), size = 128 << level;
        long dx = (long) x - map.getCenterX() + size / 2, dz = (long) z - map.getCenterZ() + size / 2;
        Component title = Component.text("Map " + level + "/4 · " + size + " × " + size
                + (map.isLocked() ? " · Locked" : ""), NamedTextColor.AQUA);
        if (dx >= 0 && dx < size && dz >= 0 && dz < size) {
            return title.appendNewline().append(Component.text("Inside · Blocks to leave map", NamedTextColor.GOLD))
                    .appendNewline().append(distances(dx, dz, size));
        }
        // Return to the nearest covered block on each axis, including the last east and south blocks.
        long east = Math.clamp(dx, 0, size - 1) - dx, south = Math.clamp(dz, 0, size - 1) - dz;
        return title.appendNewline().append(Component.text("Blocks to rejoin map", NamedTextColor.GOLD))
                .appendNewline().append(Component.text(steps(east, south, false), NamedTextColor.GREEN));
    }

    static Component reading(int x, int z, int scale) {
        int size = 128 << scale;
        // Every vanilla zoom level starts its grid at -64. Count the first block in the adjacent map.
        int dx = Math.floorMod(x + 64L, size), dz = Math.floorMod(z + 64L, size);
        long centerX = (long) x - dx + size / 2, centerZ = (long) z - dz + size / 2;
        return Component.text("Map " + scale + "/4 · " + size + " × " + size, NamedTextColor.AQUA)
                .appendNewline().append(Component.text("Center X " + centerX + " · Z " + centerZ, NamedTextColor.WHITE))
                .appendNewline().append(Component.text("Blocks to next map", NamedTextColor.GOLD))
                .appendNewline().append(distances(dx, dz, size));
    }

    private static Component distances(long dx, long dz, int size) {
        return Component.text("N " + (dz + 1) + " · E " + (size - dx)
                + " · S " + (size - dz) + " · W " + (dx + 1), NamedTextColor.GREEN);
    }
}
