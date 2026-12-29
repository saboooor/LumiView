package io.github.saboooor.lumiview;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.type.Scaffolding;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Measure the box between two visible blocks. Never scan or retain the blocks inside it. */
record BlockMeasurements(ActivityLabels labels, boolean sharing) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        if (type == Material.BAMBOO) {
            var hit = Sightline.block(player, player.getEyeLocation(), 6);
            if (hit != null && hit.getHitBlock().getType() == Material.SCAFFOLDING
                    && hit.getHitBlock().getBlockData() instanceof Scaffolding scaffold) {
                player.sendActionBar(ScaffoldWalk.reach(scaffold));
            }
            return;
        }
        if (type == Material.STRING || GableRoof.tool(held)
                && player.getInventory().getItemInOffHand().getType() == Material.STRING) {
            mark(player, 12, null);
            return;
        }
        if (type == Material.CLOCK) {
            var string = player.getInventory().getItemInOffHand();
            if (string.getType() == Material.STRING && player.getGameMode() != GameMode.SPECTATOR
                    && player.hasPermission("lumiview.toggle") && NoteItems.visible(held) && NoteItems.visible(string)) {
                player.sendMessage(labels.editMeasurement(player, "lumiview", "checkpoint"));
            }
            return;
        }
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

        BigInteger frame() {
            // Eight corners plus four edges per axis. Skip flat builds and frames identical to the fill.
            if (x < 2 || y < 2 || z < 2 || x == 2 && y == 2 || y == 2 && z == 2 || x == 2 && z == 2) return null;
            return BigInteger.valueOf(8 + 4 * ((x - 2) + (y - 2) + (z - 2)));
        }

        BigInteger outside(BigInteger fill) {
            // Keep the thickness of a one-block plane while trimming its other two axes.
            return fill.subtract(volume(Math.max(1, x - 2), Math.max(1, y - 2), Math.max(1, z - 2)));
        }
    }

    static boolean sampleBlock(ItemStack item) {
        return !LightReading.isTorch(item.getType()) && ItemComponents.visibleBlock(item);
    }

    // Only chat plans can carry a list. Pick the viewer's current sample after validating the shape.
    static void sampleParts(Player viewer, Map<Material, Long> parts, long blocks, Material fallback) {
        if (parts == null) return;
        var sample = viewer.getInventory().getItemInMainHand();
        Material material = sample != null && sampleBlock(sample) ? sample.getType() : fallback;
        if (material != null) parts.put(material, blocks);
    }

    static boolean lightingTool(ItemStack item) {
        return LightReading.isTorch(item.getType()) && !ItemComponents.hidesName(item);
    }

    static boolean planningTool(ItemStack item) {
        if (lightingTool(item)) return true;
        if (item.getType() == Material.SCAFFOLDING) return sampleBlock(item);
        return switch (item.getType()) {
            case ITEM_FRAME, GLOW_ITEM_FRAME -> !ItemComponents.hidesName(item);
            case GLOW_INK_SAC, GLOWSTONE_DUST, LEAD, FLINT_AND_STEEL, WATER_BUCKET, LEATHER_BOOTS, MINECART, FURNACE_MINECART, STICK,
                    ARROW, SPECTRAL_ARROW, REDSTONE, SNOWBALL -> true;
            case null, default -> false;
        };
    }

    static Component measure(Location first, Location last, Player player) {
        return measure(first, last, player, null);
    }

    // Chat refresh follows the viewer and can offer a list. The initial floating preview has no chat controls.
    static Component measure(Location first, Location last, Player player, Map<Material, Long> chatParts) {
        return measure(first, last, player, chatParts, null, List.of());
    }

    static Component measure(Location first, Location last, Player player, Map<Material, Long> chatParts,
                             String refresh, List<Location> checkpoints) {
        var span = Size.between(first, last);
        long x = span.x(), y = span.y(), z = span.z();
        BigInteger volume = span.fill();
        var inventory = player.getInventory();
        ItemStack sample = inventory.getItemInOffHand();
        Component guide = null;
        boolean estimate = false;
        switch (sample.getType()) {
            case STRING -> {
                var roof = inventory.getItemInMainHand();
                if (GableRoof.tool(roof)) guide = GableRoof.preview(player, minimum(first, last), span, roof.getType(), chatParts);
            }
            case CLOCK -> guide = TimeTrial.preview(player, first, last, refresh, checkpoints);
            case ITEM_FRAME, GLOW_ITEM_FRAME -> {
                if (!ItemComponents.hidesName(sample)) {
                    guide = MapPlanning.wallPlan(player, first, last, span, sample.getType(), chatParts);
                }
            }
            case GLOW_INK_SAC -> span.draw(player, first, last);
            case GLOWSTONE_DUST -> {
                BlockOutline.center(player, minimum(first, last), x, y, z);
                guide = centerOffsets(first, last, x, y, z);
            }
            case FLINT_AND_STEEL -> guide = PortalFrame.preview(player, minimum(first, last), span, chatParts);
            case LEAD -> guide = BlockEllipse.preview(player, minimum(first, last), x, y, z, chatParts);
            case SNOWBALL -> guide = BlockDome.preview(player, minimum(first, last), span, sample.getAmount(), chatParts);
            case WATER_BUCKET -> guide = FloorGrid.irrigation(player, minimum(first, last), span, volume);
            case LEATHER_BOOTS -> guide = GradedPath.preview(player, first, last, GradedPath.Kind.STAIRS, chatParts);
            case MINECART -> guide = GradedPath.preview(player, first, last, GradedPath.Kind.TRACK, chatParts);
            case FURNACE_MINECART -> guide = GradedPath.preview(player, first, last, GradedPath.Kind.POWERED_TRACK, chatParts);
            case STICK -> guide = PostSpacing.preview(player, minimum(first, last), x, y, z, sample.getAmount(), chatParts);
            case ARROW, SPECTRAL_ARROW -> guide = BlockLine.preview(player, first, last,
                    sample.getType() == Material.SPECTRAL_ARROW, chatParts);
            case REDSTONE -> guide = y == 1
                    ? new RedstoneLine(x + z - 1, x > 1 && z > 1 ? x : 0).preview(player, first, last, chatParts)
                    : Component.text("Wire · mark level supports", NamedTextColor.GOLD);
            case null, default -> {
                if (lightingTool(sample)) {
                    guide = FloorGrid.lighting(player, minimum(first, last), span, sample.getType(), chatParts);
                } else if (sampleBlock(sample)) {
                    if (sample.getType() == Material.SCAFFOLDING && y == 1 && (x == 1 || z == 1)) {
                        guide = new ScaffoldWalk(Math.max(x, z), sample.getAmount())
                                .preview(player, minimum(first, last), x > 1, chatParts);
                    } else estimate = true;
                }
            }
        }
        int size = estimate ? sample.getMaxStackSize() : 0;
        String units = volume.equals(BigInteger.ONE) ? " block" : " blocks";
        Component result = Component.text(span.dimensions(), NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(volume + units + stacks(volume, size), NamedTextColor.GREEN));
        if (guide != null) return result.appendNewline().append(guide);
        if (!estimate) return result;
        BigInteger have = BigInteger.valueOf(MatchingStacks.carried(inventory.getStorageContents(), sample, sample));
        String supply = "Have " + have + " · Fill " + needs(volume, have);
        var frame = span.frame();
        if (frame != null) {
            String cost = "Frame " + frame + stacks(frame, size);
            if (have.compareTo(volume) < 0) cost += " · " + needs(frame, have);
            result = result.appendNewline().append(Component.text(cost, NamedTextColor.YELLOW));
        }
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
