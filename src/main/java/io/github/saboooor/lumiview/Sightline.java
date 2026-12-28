package io.github.saboooor.lumiview;

import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** Stop ray tracing before an unloaded column or, for a scoped view, an unsent one. */
final class Sightline {
    private Sightline() {}

    static <T extends Entity> T entity(Player viewer, Class<T> type, double maximum) {
        Location eye = viewer.getEyeLocation();
        var direction = eye.getDirection();
        double range = loadedRange(eye, direction, maximum, viewer);
        if (range <= 0) return null;
        var hit = eye.getWorld().rayTrace(eye, direction, range, FluidCollisionMode.NEVER, false, 0,
                target -> target != viewer && type.isInstance(target) && !target.isInvisible()
                        && target.isTrackedBy(viewer) && viewer.canSee(target));
        return hit != null && type.isInstance(hit.getHitEntity()) ? type.cast(hit.getHitEntity()) : null;
    }

    static RayTraceResult block(Player viewer, Location eye, double maximum) {
        Vector direction = eye.getDirection();
        double range = loadedRange(eye, direction, maximum, viewer);
        if (range <= 0) return null;
        var hit = eye.getWorld().rayTraceBlocks(eye, direction, range, FluidCollisionMode.NEVER, false);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null
                || hit.getHitPosition().distanceSquared(eye.toVector()) > range * range) return null;
        var block = hit.getHitBlock();
        return available(eye.getWorld(), viewer, block.getX() >> 4, block.getZ() >> 4) ? hit : null;
    }

    // Keep the text outside the hit face, including when looking up at a ceiling.
    static Location label(Location point, BlockFace face) {
        return point.clone().add(face.getDirection().multiply(face == BlockFace.DOWN ? .5 : .1));
    }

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
