package io.github.saboooor.lumiview;

import java.math.BigInteger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Measure the box between two visible blocks. Never scan or retain the blocks inside it. */
record BlockMeasurements(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.STRING) return;

        Location eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 12);
        if (hit == null) {
            labels.clearMeasurement(player);
            return;
        }
        var point = Sightline.label(eye, hit);
        labels.measure(player, point, hit.getHitBlock().getLocation());
    }

    static Component measure(Location first, Location last, Player player) {
        long x = Math.abs((long) last.getBlockX() - first.getBlockX()) + 1;
        long y = Math.abs((long) last.getBlockY() - first.getBlockY()) + 1;
        long z = Math.abs((long) last.getBlockZ() - first.getBlockZ()) + 1;
        // Teleports between world borders in tall custom dimensions can exceed a long.
        BigInteger volume = volume(x, y, z);
        var inventory = player.getInventory();
        ItemStack sample = inventory.getItemInOffHand();
        boolean ink = sample.getType() == Material.GLOW_INK_SAC;
        if (ink) outline(player, first, last, x, y, z);
        boolean estimate = !ink && !sample.isEmpty() && sample.getType().isBlock() && PacketHolograms.tooltipItem(sample) != null;
        int size = estimate ? sample.getMaxStackSize() : 0;
        String units = volume.equals(BigInteger.ONE) ? " block" : " blocks";
        Component result = Component.text("X " + x + " · Y " + y + " · Z " + z, NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(volume + units + stacks(volume, size), NamedTextColor.GREEN));
        if (!estimate) return result;
        BigInteger have = BigInteger.valueOf(MatchingStacks.carried(inventory.getStorageContents(), sample, sample));
        String supply = "Have " + have + " · Fill " + needs(volume, have);
        if (x > 2 && y > 2 && z > 2) {
            BigInteger shell = volume.subtract(volume(x - 2, y - 2, z - 2));
            result = result.append(Component.newline()).append(Component.text("Shell " + shell + stacks(shell, size), NamedTextColor.GOLD));
            if (have.compareTo(volume) < 0) supply += " · Shell " + needs(shell, have);
        }
        return result.append(Component.newline()).append(Component.text(supply, NamedTextColor.WHITE));
    }

    // Eight corners and at most five interior points on each of the twelve edges.
    private static void outline(Player player, Location first, Location last, long x, long y, long z) {
        var world = last.getWorld();
        double minX = Math.min(first.getBlockX(), last.getBlockX());
        double minY = Math.min(first.getBlockY(), last.getBlockY());
        double minZ = Math.min(first.getBlockZ(), last.getBlockZ());
        int nx = (int) Math.min(x, 6), ny = (int) Math.min(y, 6), nz = (int) Math.min(z, 6);
        var corner = new Particle.DustOptions(Color.AQUA, 1.6f);
        var edge = new Particle.DustOptions(Color.AQUA, 1f);
        for (int i = 0; i <= nx; i++) {
            for (int j = 0; j <= ny; j++) {
                for (int k = 0; k <= nz; k++) {
                    int sides = endpoint(i, nx) + endpoint(j, ny) + endpoint(k, nz);
                    if (sides < 2) continue;
                    var point = new Location(world, minX + i * x / (double) nx,
                            minY + j * y / (double) ny, minZ + k * z / (double) nz);
                    if (!point.isChunkLoaded() || !player.isChunkSent(Chunk.getChunkKey(point))) continue;
                    player.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, sides == 3 ? corner : edge);
                }
            }
        }
    }

    private static int endpoint(int step, int steps) {
        return step == 0 || step == steps ? 1 : 0;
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
