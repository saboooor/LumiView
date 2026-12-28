package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Material;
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
        if (filled ? other.getType() != Material.FILLED_MAP : !other.isEmpty() && other.getType() != Material.PAPER) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || !Boolean.FALSE.equals(eye.getWorld().getGameRuleValue(GameRules.REDUCED_DEBUG_INFO))) return;
        Component text;
        if (filled) {
            var first = ItemComponents.visibleMapId(held);
            var second = ItemComponents.visibleMapId(other);
            if (first == null || second == null) return;
            var main = player.getServer().getMap(first);
            if (main == null || main.isVirtual() || main.getWorld() != eye.getWorld()) return;
            var off = first.equals(second) ? main : player.getServer().getMap(second);
            if (off == null || off.isVirtual() || off.getWorld() != eye.getWorld()) return;
            text = wall(main, off);
        } else {
            var feet = player.getLocation();
            int scale = other.isEmpty() ? 0 : Math.min(other.getAmount(), 4);
            text = reading(feet.getBlockX(), feet.getBlockZ(), scale);
        }
        labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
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
        String horizontal = x == 0 ? "" : Math.abs(x / size) + (x > 0 ? " right" : " left");
        String vertical = z == 0 ? "" : Math.abs(z / size) + (z > 0 ? " down" : " up");
        return title.append(Component.text("Offhand map · " + horizontal + (x != 0 && z != 0 ? " · " : "") + vertical,
                NamedTextColor.GREEN));
    }

    static Component reading(int x, int z, int scale) {
        int size = 128 << scale;
        // Every vanilla zoom level starts its grid at -64. Count the first block in the adjacent map.
        int dx = Math.floorMod(x + 64L, size), dz = Math.floorMod(z + 64L, size);
        long centerX = (long) x - dx + size / 2, centerZ = (long) z - dz + size / 2;
        return Component.text("Map " + scale + "/4 · " + size + " × " + size, NamedTextColor.AQUA)
                .appendNewline().append(Component.text("Center X " + centerX + " · Z " + centerZ, NamedTextColor.WHITE))
                .appendNewline().append(Component.text("Blocks to next map", NamedTextColor.GOLD))
                .appendNewline().append(Component.text("N " + (dz + 1) + " · E " + (size - dx)
                        + " · S " + (size - dz) + " · W " + (dx + 1), NamedTextColor.GREEN));
    }
}
