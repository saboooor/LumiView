package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Conduit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Show the shape of a conduit frame without looking through the surrounding blocks. */
record ConduitPlanning(ActivityLabels labels) implements SneakInspections.Tool {
    private static final int FULL = 42;

    @Override
    public void inspect(Player player, ItemStack held) {
        if (!ItemComponents.conduitFrame(held)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlock().getType() != Material.CONDUIT
                || !(hit.getHitBlock().getState(false) instanceof Conduit conduit)) return;
        int count = conduit.getFrameBlockCount();
        if (count < 0 || count > FULL) return;
        if (count < FULL) outline(player, hit.getHitBlock().getLocation().add(.5, .5, .5));
        var text = Component.text("Conduit · " + count + "/" + FULL, NamedTextColor.AQUA)
                .appendNewline().append(progress(conduit, count));
        labels.showInspection(player, Sightline.label(eye, hit), text);
    }

    private static Component progress(Conduit conduit, int count) {
        // Paper counts no blocks at all if the inner cube isn't filled with water.
        if (count == 0) return Component.text("Check 3 × 3 × 3 water\n16 blocks to activate", NamedTextColor.GOLD);
        if (count < 16) return Component.text((16 - count) + " more to activate", NamedTextColor.GOLD);
        if (!conduit.isActive()) return Component.text("Inactive", NamedTextColor.GRAY);
        var range = Component.text("Range " + conduit.getRange(), NamedTextColor.GREEN);
        if (count == FULL) return conduit.isHunting()
                ? range.append(Component.text(" · Hunting enabled", NamedTextColor.GOLD)) : range;
        // The first active range covers 16–20 blocks. Subsequent thresholds are multiples of seven.
        return range.append(Component.text(" · " + (7 - count % 7) + " to next range", NamedTextColor.WHITE));
    }

    static boolean onFrame(int x, int y, int z) {
        // Three perpendicular 5 × 5 square rings share six positions.
        return (x == 0 || y == 0 || z == 0) && Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) == 2;
    }

    private static void outline(Player player, Location center) {
        var outline = new BlockOutline(player);
        var ring = new Particle.DustOptions(Color.AQUA, 1.6f);
        var extra = new Particle.DustOptions(Color.ORANGE, 1.3f);
        var world = center.getWorld();
        for (int y = -2; y <= 2; y++) {
            int height = center.getBlockY() + y;
            if (height < world.getMinHeight() || height >= world.getMaxHeight()) continue;
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    if (onFrame(x, y, z)) outline.dot(center.clone().add(x, y, z), y == 0 ? ring : extra);
                }
            }
        }
    }
}
