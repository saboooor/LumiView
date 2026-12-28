package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.Map;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Measure the box between two visible blocks. Never scan or retain the blocks inside it. */
record BlockMeasurements(ActivityLabels labels, boolean sharing) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        if (type == Material.STRING) mark(player, 12, null);
        if (type != Material.GLOW_INK_SAC) return;
        Material other = player.getInventory().getItemInOffHand().getType();
        boolean guest = sharing && other == Material.PAPER;
        if ((other == Material.STRING || guest) && player.hasPermission("lumiview.toggle")) {
            labels.redrawMeasurement(player, guest);
        }
    }

    void mark(Player player, int range, Location marker) {
        Location eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, range);
        if (hit == null) {
            if (marker == null) labels.clearMeasurement(player);
            return;
        }
        var point = Sightline.label(eye, hit);
        var block = hit.getHitBlock().getLocation();
        if (marker == null) {
            labels.measure(player, point, block);
        } else {
            // Keep the two-corner survey independent of a reusable personal or copied marker.
            Component text = Component.text("From marker", NamedTextColor.GOLD).appendNewline()
                    .append(measure(marker, block, player));
            labels.showPrivateText(player, point, text, 100);
        }
    }

    record Size(long x, long y, long z) {
        static Size between(Location first, Location last) {
            return new Size(Math.abs((long) last.getBlockX() - first.getBlockX()) + 1,
                    Math.abs((long) last.getBlockY() - first.getBlockY()) + 1,
                    Math.abs((long) last.getBlockZ() - first.getBlockZ()) + 1);
        }

        // Teleports between world borders in tall custom dimensions can exceed a long.
        BigInteger fill() { return volume(x, y, z); }

        String dimensions() { return "X " + x + " · Y " + y + " · Z " + z; }

        void draw(Player player, Location first, Location last) {
            BlockOutline.draw(player, minimum(first, last), x, y, z);
        }

        String outline() {
            if (x > 2 && y > 2 && z > 2) return "Shell";
            if (x == 1 && y > 2 && z > 2 || y == 1 && x > 2 && z > 2 || z == 1 && x > 2 && y > 2) return "Border";
            return null;
        }

        BigInteger outside(BigInteger fill) {
            // Keep the thickness of a one-block plane while trimming its other two axes.
            return fill.subtract(volume(Math.max(1, x - 2), Math.max(1, y - 2), Math.max(1, z - 2)));
        }
    }

    static boolean planningTool(ItemStack item) {
        return switch (item.getType()) {
            case GLOW_INK_SAC, GLOWSTONE_DUST, LEAD, WATER_BUCKET, LEATHER_BOOTS, MINECART, FURNACE_MINECART, STICK,
                    ARROW, SPECTRAL_ARROW, REDSTONE -> true;
            case null, default -> false;
        };
    }

    static Component measure(Location first, Location last, Player player) {
        return measure(first, last, player, null);
    }

    // Only chat can offer a clipboard action. Fill its list from the same plan that draws the markers.
    static Component measure(Location first, Location last, Player player, Map<Material, Long> parts) {
        var span = Size.between(first, last);
        long x = span.x(), y = span.y(), z = span.z();
        BigInteger volume = span.fill();
        var inventory = player.getInventory();
        ItemStack sample = inventory.getItemInOffHand();
        Component guide = null;
        boolean estimate = false;
        switch (sample.getType()) {
            case GLOW_INK_SAC -> span.draw(player, first, last);
            case GLOWSTONE_DUST -> {
                BlockOutline.center(player, minimum(first, last), x, y, z);
                guide = centerOffsets(first, last, x, y, z);
            }
            case LEAD -> guide = BlockEllipse.preview(player, minimum(first, last), x, y, z);
            case WATER_BUCKET -> guide = IrrigationGrid.preview(player, minimum(first, last), span, volume);
            case LEATHER_BOOTS -> guide = GradedPath.preview(player, first, last, GradedPath.Kind.STAIRS, parts);
            case MINECART -> guide = GradedPath.preview(player, first, last, GradedPath.Kind.TRACK, parts);
            case FURNACE_MINECART -> guide = GradedPath.preview(player, first, last, GradedPath.Kind.POWERED_TRACK, parts);
            case STICK -> guide = PostSpacing.preview(player, minimum(first, last), x, y, z, sample.getAmount());
            case ARROW, SPECTRAL_ARROW -> guide = BlockLine.preview(player, first, last, sample.getType() == Material.SPECTRAL_ARROW);
            case REDSTONE -> guide = y == 1 && (x == 1 || z == 1)
                    ? new RedstoneLine(Math.max(x, z)).preview(player, first, last, parts)
                    : Component.text("Wire · mark a straight, level row", NamedTextColor.GOLD);
            case null, default -> estimate = ItemComponents.visibleBlock(sample);
        }
        int size = estimate ? sample.getMaxStackSize() : 0;
        String units = volume.equals(BigInteger.ONE) ? " block" : " blocks";
        Component result = Component.text(span.dimensions(), NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(volume + units + stacks(volume, size), NamedTextColor.GREEN));
        if (guide != null) return result.appendNewline().append(guide);
        if (!estimate) return result;
        BigInteger have = BigInteger.valueOf(MatchingStacks.carried(inventory.getStorageContents(), sample, sample));
        String supply = "Have " + have + " · Fill " + needs(volume, have);
        String outline = span.outline();
        if (outline != null) {
            BigInteger outer = span.outside(volume);
            String shape = outline + " ";
            result = result.append(Component.newline()).append(Component.text(shape + outer + stacks(outer, size), NamedTextColor.GOLD));
            if (have.compareTo(volume) < 0) supply += " · " + shape + needs(outer, have);
        }
        return result.append(Component.newline()).append(Component.text(supply, NamedTextColor.WHITE));
    }

    private static Location minimum(Location first, Location last) {
        return new Location(last.getWorld(), Math.min(first.getBlockX(), last.getBlockX()),
                Math.min(first.getBlockY(), last.getBlockY()), Math.min(first.getBlockZ(), last.getBlockZ()));
    }

    private static Component centerOffsets(Location first, Location last, long x, long y, long z) {
        var offsets = new StringJoiner(" · ").setEmptyValue("Here");
        offset(offsets, x, first.getBlockX() > last.getBlockX() ? "east" : "west");
        offset(offsets, y, first.getBlockY() > last.getBlockY() ? "up" : "down");
        offset(offsets, z, first.getBlockZ() > last.getBlockZ() ? "south" : "north");
        return Component.text("Center from second mark", NamedTextColor.GOLD)
                .appendNewline().append(Component.text(offsets.toString(), NamedTextColor.WHITE));
    }

    private static void offset(StringJoiner offsets, long length, String direction) {
        if (length == 1) return;
        long near = (length - 1) / 2;
        offsets.add(near + (length % 2 == 0 ? "–" + (near + 1) : "") + " " + direction);
    }

    private static String needs(BigInteger required, BigInteger have) {
        return have.compareTo(required) >= 0 ? "ready" : "needs " + required.subtract(have);
    }

    private static BigInteger volume(long x, long y, long z) {
        return BigInteger.valueOf(x).multiply(BigInteger.valueOf(y)).multiply(BigInteger.valueOf(z));
    }

    private static String stacks(BigInteger blocks, int size) {
        if (size <= 1 || blocks.compareTo(BigInteger.valueOf(size)) < 0) return "";
        var parts = blocks.divideAndRemainder(BigInteger.valueOf(size));
        return " · " + parts[0] + "×" + size + (parts[1].signum() == 0 ? "" : " + " + parts[1]);
    }
}
