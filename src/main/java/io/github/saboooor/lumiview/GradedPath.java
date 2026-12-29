package io.github.saboooor.lumiview;

import java.util.Map;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Keep both ends and the optional turn level. Each intervening step can rise by one block. */
record GradedPath(long rise, long run, long landing, Kind kind) {
    private static final int LIMIT = 64;

    enum Kind { STAIRS, TRACK, POWERED_TRACK }

    static Component preview(Player viewer, Location first, Location last, Kind kind, Map<Material, Long> parts) {
        boolean rails = kind != Kind.STAIRS;
        boolean up = first.getBlockY() <= last.getBlockY();
        Location low = up ? first : last, high = up ? last : first;
        long rise = (long) high.getBlockY() - low.getBlockY();
        if (!rails && rise == 0) return Component.text("Stairs · mark floors at different heights", NamedTextColor.GOLD);

        long dx = (long) high.getBlockX() - low.getBlockX(), dz = (long) high.getBlockZ() - low.getBlockZ();
        // Travel along X first from the first mark. Reversing the selection chooses the other corner.
        long turn = dx == 0 || dz == 0 ? 0 : Math.abs(up ? dx : dz);
        var plan = new GradedPath(rise, Math.abs(dx) + Math.abs(dz), turn, kind);
        if (rise == 0 && plan.run == 0) return Component.text("Track · mark two different supports", NamedTextColor.GOLD);
        long missing = rise - plan.slots();
        if (missing > 0) {
            return Component.text((rails ? "Track" : "Stairs") + " · allow " + missing + " more horizontal block" + (missing == 1 ? "" : "s"),
                    NamedTextColor.GOLD);
        }

        RailPower power = plan.power();
        if (parts != null && rails) {
            if (power == null) {
                parts.put(Material.RAIL, plan.run + 1);
            } else {
                parts.put(Material.POWERED_RAIL, power.first() + power.second());
                if (power.second() > 0) parts.put(Material.RAIL, 1L);
                parts.put(Material.REDSTONE_BLOCK, power.inputs());
            }
        }
        plan.draw(viewer, low, dx, dz, up, power);
        if (power != null) return power.summary();
        if (rise == 0) return Component.text("Track · " + (plan.run + 1) + " rails · Level", NamedTextColor.GOLD);
        String x = dx > 0 ? "east" : "west", z = dz > 0 ? "south" : "north";
        var facing = new StringJoiner(" · ");
        if (turn == 0) {
            facing.add(rise + " " + (dx == 0 ? z : x));
        } else {
            long before = plan.height(turn);
            if (before > 0) facing.add(before + " " + (up ? x : z));
            if (before < rise) facing.add((rise - before) + " " + (up ? z : x));
        }
        if (rails) {
            return Component.text("Track · " + (plan.run + 1) + " rails · " + rise + (rise == 1 ? " slope" : " slopes"),
                    NamedTextColor.GOLD).appendNewline().append(Component.text("Uphill · " + facing, NamedTextColor.WHITE));
        }
        long flat = plan.run - 1 - rise;
        if (parts != null) stairParts(viewer.getInventory().getItemInMainHand(), parts, rise, flat);
        return Component.text("Add " + rise + (rise == 1 ? " stair" : " stairs")
                        + " · " + flat + (flat == 1 ? " block" : " blocks"), NamedTextColor.GOLD)
                .appendNewline().append(Component.text("Face " + facing, NamedTextColor.WHITE));
    }

    static boolean stair(ItemStack item) {
        return item != null && item.getType().name().endsWith("_STAIRS") && NoteItems.visible(item);
    }

    private static void stairParts(ItemStack sample, Map<Material, Long> parts, long rise, long flat) {
        if (!stair(sample)) return;
        var stairs = sample.getType();
        var block = flat == 0 ? null : landingBlock(stairs);
        if (flat > 0 && block == null) return;
        parts.put(stairs, rise);
        if (block != null) parts.put(block, flat);
    }

    private static Material landingBlock(Material stairs) {
        var name = stairs.name();
        var base = name.substring(0, name.length() - "_STAIRS".length());
        if (base.endsWith("BRICK") || base.endsWith("_TILE")) return Material.getMaterial(base + "S");
        if (base.equals("QUARTZ") || base.equals("PURPUR")) return Material.getMaterial(base + "_BLOCK");
        // Bamboo itself is a plant. Prefer planks for all wood sets, including bamboo.
        var planks = Material.getMaterial(base + "_PLANKS");
        return planks != null ? planks : Material.getMaterial(base);
    }

    private long slots() { return run - 1 - (landing == 0 ? 0 : 1); }

    private RailPower power() {
        if (kind != Kind.POWERED_TRACK) return null;
        return landing == 0 ? new RailPower(run + 1, 0) : new RailPower(landing, run - landing);
    }

    private long height(long index) {
        if (index <= 0 || rise == 0) return 0;
        if (index >= run) return rise;
        // Round the cumulative rise. Skipping the corner keeps the path level when turning.
        long slot = landing > 0 && index >= landing ? index - 1 : index;
        return BlockLine.offset(rise, slot, slots());
    }

    private void draw(Player viewer, Location low, long dx, long dz, boolean xFirst, RailPower power) {
        boolean rails = kind != Kind.STAIRS;
        long first = rails ? 0 : 1, end = rails ? run + 1 : run;
        long start = first;
        if (end - first > LIMIT) {
            long near = BlockLine.nearestStep(viewer.getEyeLocation(), low, dx, dz, xFirst);
            start = Math.clamp(near - LIMIT / 2, first, end - LIMIT);
        }
        var base = low.toBlockLocation().add(.5, 1.12, .5);
        var slope = new Particle.DustOptions(Color.ORANGE, 1.6f);
        var block = new Particle.DustOptions(Color.AQUA, 1.6f);
        var corner = new Particle.DustOptions(Color.LIME, 2f);
        var input = power == null ? null : new Particle.DustOptions(Color.RED, 2f);
        var outline = new BlockOutline(viewer);
        long previous = height(start - 1);
        for (long i = start; i < Math.min(end, start + LIMIT); i++) {
            long eastWest = xFirst ? Math.min(i, Math.abs(dx)) : Math.max(0, i - Math.abs(dz));
            long level = height(i);
            // A sloping rail sits on the lower support. Mark its midpoint instead of the high edge.
            boolean rising = level > previous;
            double y = rails && rising ? level - .5 : level;
            var point = base.clone().add(Long.signum(dx) * eastWest, y, Long.signum(dz) * (i - eastWest));
            var dust = rising ? slope : block;
            if (landing > 0 && i == landing) dust = corner;
            else if (power != null && power.direct(i)) dust = input;
            outline.dot(point, dust);
            previous = level;
        }
    }
}
