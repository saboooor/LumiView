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

    static void draw(Player player, Location min, long x, long y, long z, Color color) {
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

    // On a wall, floor or ceiling, shift every dot just outside the face toward the player.
    // A line spanning all three dimensions uses the actual centers of its blocks.
    static Location marker(Player player, Location start, long dx, long dy, long dz) {
        var center = start.toBlockLocation().add(.5, .5, .5);
        if (dx != 0 && dy != 0 && dz != 0) return center;
        return surface(center, player.getEyeLocation(), dx, dy, dz);
    }

    static Location surface(Location center, Location eye, long dx, long dy, long dz) {
        double x = eye.getX() - center.getX(), y = eye.getY() - center.getY(), z = eye.getZ() - center.getZ();
        double ax = dx == 0 ? Math.abs(x) : -1;
        double ay = dy == 0 ? Math.abs(y) : -1;
        double az = dz == 0 ? Math.abs(z) : -1;
        if (ay >= ax && ay >= az) return center.add(0, Math.copySign(.65, y), 0);
        if (ax >= az) return center.add(Math.copySign(.65, x), 0, 0);
        return center.add(0, 0, Math.copySign(.65, z));
    }

    static void dot(Player player, Location point, Particle.DustOptions dust) {
        if (!point.isChunkLoaded() || !player.isChunkSent(Chunk.getChunkKey(point))) return;
        player.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
    }

    private static int endpoint(int step, int steps) {
        return step == 0 || step == steps ? 1 : 0;
    }
}
