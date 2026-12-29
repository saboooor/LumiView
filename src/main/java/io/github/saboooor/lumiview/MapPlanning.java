package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Rotation;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.map.MapView;

/** Plan a map wall without allocating a map ID or requesting any terrain. */
record MapPlanning(ActivityLabels labels) implements SneakInspections.Tool {
    private static final Particle.DustOptions PANEL = new Particle.DustOptions(Color.AQUA, 2);

    @Override
    public void inspect(Player player, ItemStack held) {
        boolean filled = held.getType() == Material.FILLED_MAP;
        if (!filled && (held.getType() != Material.MAP || ItemComponents.hidesName(held))) return;
        ItemStack other = player.getInventory().getItemInOffHand();
        if (filled && other.getType() == Material.FEATHER) {
            if (!NoteItems.visible(other)) return;
            var signal = center(player, held);
            if (signal != null) labels.toggleGuide(player, signal, null);
            return;
        }
        boolean framed = filled && other.isEmpty();
        if (other.getType() == Material.PAPER || filled && other.getType() == Material.MAP) {
            if (ItemComponents.hidesName(other)) return;
        } else if (!other.isEmpty() && (!filled || other.getType() != Material.FILLED_MAP)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.trace(player, eye, 6, framed ? ItemFrame.class : null);
        if (hit == null || !Boolean.FALSE.equals(eye.getWorld().getGameRuleValue(GameRules.REDUCED_DEBUG_INFO))) return;
        if (framed) {
            if (!(hit.getHitEntity() instanceof ItemFrame frame) || !frame.isVisible() || !frame.isValid()
                    || frame.getFacing().getModY() != 0) return;
            var item = frame.getItem();
            if (item.getType() != Material.FILLED_MAP) return;
            var text = filled(player, eye, item, held, frame);
            if (text != null) labels.showPrivateText(player, Sightline.label(frame), text, 100);
            return;
        }
        Component text;
        if (filled) {
            text = filled(player, eye, held, other, null);
            if (text == null) return;
        } else {
            var feet = player.getLocation();
            int scale = other.isEmpty() ? 0 : Math.min(other.getAmount(), 4);
            text = reading(feet.getBlockX(), feet.getBlockZ(), scale);
        }
        labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    static CompassGuide.Signal center(Player player, ItemStack held) {
        var id = ItemComponents.visibleMapId(held);
        if (id == null || !Boolean.FALSE.equals(player.getWorld().getGameRuleValue(GameRules.REDUCED_DEBUG_INFO))) return null;
        return center(player, player.getServer().getMap(id));
    }

    static CompassGuide.Signal center(Player player, MapView map) {
        if (map == null || map.isVirtual() || map.getWorld() != player.getWorld()) return null;
        // A map describes an X/Z column. Its center has no elevation.
        var target = new Location(player.getWorld(), map.getCenterX(), 0, map.getCenterZ());
        return withinBorders(player, target) ? new CompassGuide.Signal(Material.FILLED_MAP, false, "Map center", target) : null;
    }

    private static boolean withinBorders(Player player, Location point) {
        var border = player.getWorldBorder();
        return point.getWorld().getWorldBorder().isInside(point) && (border == null || border.isInside(point));
    }

    private static Component filled(Player player, Location eye, ItemStack reference, ItemStack other, ItemFrame frame) {
        var world = eye.getWorld();
        boolean pair = other.getType() == Material.FILLED_MAP;
        var first = ItemComponents.visibleMapId(reference);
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
        if (frame == null) return wall(main, off);
        var panel = compare(main, off, frame.getRotation());
        panel.mark(player, eye, frame);
        return panel.text();
    }

    private static int panelSize(int scale) {
        return 128 << scale;
    }

    // This plan uses only the dimensions of the backing wall. It doesn't need a map ID or world coordinates.
    static Component wallPlan(Player player, Location first, Location last, BlockMeasurements.Size span, Material frame,
                              Map<Material, Long> parts) {
        if (span.x() > 1 && span.z() > 1) {
            return Component.text("Map wall · mark one vertical wall", NamedTextColor.GOLD);
        }
        long width = Math.max(span.x(), span.z()), height = span.y();
        var held = player.getInventory().getItemInMainHand();
        int scale = held.getType() == Material.PAPER && NoteItems.visible(held) ? Math.min(held.getAmount(), 4) : 0;
        int size = panelSize(scale);
        var panels = span.fill();
        var paper = panels.multiply(BigInteger.valueOf(scale));
        if (parts != null && panels.max(paper).compareTo(BigInteger.valueOf(RequestPlan.MAX_QUANTITY)) <= 0) {
            parts.put(frame, panels.longValue());
            parts.put(Material.MAP, panels.longValue());
            if (scale > 0) parts.put(Material.PAPER, paper.longValue());
        }
        span.draw(player, first, last);
        String frames = frame == Material.GLOW_ITEM_FRAME ? "glow frame" : "frame";
        String suffix = panels.equals(BigInteger.ONE) ? "" : "s";
        String cost = panels + " " + frames + suffix + " · " + panels + " empty map" + suffix;
        if (scale > 0) cost += " · " + paper + " paper";
        return Component.text("Map wall · " + width + " × " + height + " · " + scale + "/4", NamedTextColor.GOLD)
                .appendNewline().append(Component.text(width * size + " × " + height * size + " blocks", NamedTextColor.AQUA))
                .appendNewline().append(Component.text(cost, NamedTextColor.WHITE));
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

    record Panel(Component text, long right, long down) {
        Panel(Component text) { this(text, 0, 0); }

        void mark(Player player, Location eye, ItemFrame frame) {
            if (right == 0 && down == 0) return;
            var face = frame.getFacing();
            var point = frame.getLocation().add(face.getDirection().multiply(.2))
                    .add(face.getModZ() * right, -down, -face.getModX() * right);
            if (eye.getWorld() != point.getWorld()) return;
            double distance = eye.distance(point);
            if (distance <= 8 && Sightline.clear(player, eye, point, distance, false)) BlockOutline.dot(player, point, PANEL);
        }
    }

    static Component wall(MapView main, MapView off) {
        return compare(main, off, null).text();
    }

    static Panel compare(MapView main, MapView off, Rotation rotation) {
        int level = scale(main), other = scale(off);
        boolean framed = rotation != null;
        // Maps advance one quarter-turn at each of the frame's eight rotation steps.
        int turns = framed ? rotation.ordinal() % 4 : 0;
        String orientation = turns == 0 ? "North up" : "Rotated frame";
        Component title = Component.text("Map wall · " + orientation, NamedTextColor.AQUA).appendNewline();
        if (level != other) {
            String scales = (framed ? "Frame " : "Main ") + level + "/4 · " + (framed ? "Held " : "Offhand ") + other + "/4";
            return new Panel(title.append(Component.text("Match scales · " + scales, NamedTextColor.GOLD)));
        }
        int size = panelSize(level);
        long x = (long) off.getCenterX() - main.getCenterX(), z = (long) off.getCenterZ() - main.getCenterZ();
        if (x % size != 0 || z % size != 0) {
            return new Panel(title.append(Component.text("Map edges don’t line up", NamedTextColor.GOLD)));
        }
        if (x == 0 && z == 0) return new Panel(title.append(Component.text("Both maps cover the same area", NamedTextColor.WHITE)));
        long right = x / size, down = z / size;
        for (int i = 0; i < turns; i++) {
            long oldRight = right;
            right = -down;
            down = oldRight;
        }
        String caption = (framed ? "Held map · " : "Offhand map · ") + steps(right, down, true);
        Component text = title.append(Component.text(caption, NamedTextColor.GREEN));
        if (turns > 0) text = text.appendNewline().append(Component.text("Rotate new map ×" + turns, NamedTextColor.WHITE));
        return new Panel(text, right, down);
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
        int level = scale(map), size = panelSize(level);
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
        if (!withinBorders(player, target)) {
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
        int level = scale(map), size = panelSize(level);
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
        int size = panelSize(scale);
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
