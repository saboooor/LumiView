package io.github.saboooor.lumiview;

import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Private edges with a fixed particle budget, including a flat outline for farm planning. */
final class BlockOutline {
    private BlockOutline() {}

    static void draw(Player player, Location min, long x, long y, long z) {
        draw(player, min, x, y, z, Color.AQUA);
    }

    static void center(Player player, Location min, long x, long y, long z) {
        // Trim equal margins on both sides. Even spans keep both middle blocks.
        long dx = (x - 1) / 2, dy = (y - 1) / 2, dz = (z - 1) / 2;
        draw(player, min.clone().add(dx, dy, dz), x - 2 * dx, y - 2 * dy, z - 2 * dz, Color.ORANGE);
    }

    private static void draw(Player player, Location min, long x, long y, long z, Color color) {
        // At most 36 dots around a rectangle or 68 around a box.
        int limit = y == 0 ? 9 : 6;
        int nx = (int) Math.min(x, limit), ny = (int) Math.min(y, limit), nz = (int) Math.min(z, limit);
        var corner = new Particle.DustOptions(color, 1.6f);
        var edge = new Particle.DustOptions(color, 1f);
        for (int i = 0; i <= nx; i++) {
            for (int j = 0; j <= ny; j++) {
                for (int k = 0; k <= nz; k++) {
                    int sides = endpoint(i, nx) + endpoint(j, ny) + endpoint(k, nz);
                    if (sides < 2) continue;
                    var point = min.clone().add(i * x / (double) nx,
                            ny == 0 ? 0 : j * y / (double) ny, k * z / (double) nz);
                    dot(player, point, sides == 3 ? corner : edge);
                }
            }
        }
    }

    static void dot(Player player, Location point, Particle.DustOptions dust) {
        if (!point.isChunkLoaded() || !player.isChunkSent(Chunk.getChunkKey(point))) return;
        player.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
    }

    private static int endpoint(int step, int steps) {
        return step == 0 || step == steps ? 1 : 0;
    }
}
