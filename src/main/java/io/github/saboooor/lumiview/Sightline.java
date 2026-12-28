package io.github.saboooor.lumiview;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Stop ray tracing before an unloaded column or, for a scoped view, an unsent one. */
final class Sightline {
    private Sightline() {}

    static double loadedRange(Location eye, Vector direction, double maximum, Player viewer) {
        int chunkX = eye.getBlockX() >> 4, chunkZ = eye.getBlockZ() >> 4;
        var world = eye.getWorld();
        if (!available(world, viewer, chunkX, chunkZ)) return 0;
        double dx = direction.getX(), dz = direction.getZ();
        double nextX = boundary(eye.getX(), chunkX, dx);
        double nextZ = boundary(eye.getZ(), chunkZ, dz);
        while (Math.min(nextX, nextZ) <= maximum) {
            double distance = Math.min(nextX, nextZ);
            // A voxel trace can visit either side of an exact corner before the diagonal.
            if (nextX == nextZ && (!available(world, viewer, chunkX + (dx > 0 ? 1 : -1), chunkZ)
                    || !available(world, viewer, chunkX, chunkZ + (dz > 0 ? 1 : -1)))) {
                return Math.max(0, distance - .001);
            }
            if (nextX == distance) {
                chunkX += dx > 0 ? 1 : -1;
                nextX += 16 / Math.abs(dx);
            }
            if (nextZ == distance) {
                chunkZ += dz > 0 ? 1 : -1;
                nextZ += 16 / Math.abs(dz);
            }
            if (!available(world, viewer, chunkX, chunkZ)) return Math.max(0, distance - .001);
        }
        return maximum;
    }

    private static double boundary(double coordinate, int chunk, double direction) {
        if (direction == 0) return Double.POSITIVE_INFINITY;
        double edge = (chunk + (direction > 0 ? 1 : 0)) * 16.0;
        return (edge - coordinate) / direction;
    }

    private static boolean available(World world, Player viewer, int x, int z) {
        return world.isChunkLoaded(x, z) && (viewer == null || viewer.isChunkSent(Chunk.getChunkKey(x, z)));
    }
}
