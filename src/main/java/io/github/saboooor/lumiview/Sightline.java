package io.github.saboooor.lumiview;

import java.util.function.Predicate;
import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** Stop ray tracing before an unloaded or unsent column. */
final class Sightline {
    private Sightline() {}

    static <T extends Entity> T entity(Player viewer, Class<T> type, double maximum) {
        return entity(viewer, viewer.getEyeLocation(), type, maximum);
    }

    static <T extends Entity> T entity(Player viewer, Location eye, Class<T> type, double maximum) {
        return type.cast(matchingEntity(viewer, eye, maximum, type::isInstance));
    }

    static Entity matchingEntity(Player viewer, Location eye, double maximum, Predicate<Entity> filter) {
        var hit = trace(viewer, eye, maximum, filter, FluidCollisionMode.NEVER);
        return hit == null ? null : hit.getHitEntity();
    }

    static boolean visiblePlayer(Player player) {
        return !player.isDead() && !player.isInvisible() && player.getGameMode() != GameMode.SPECTATOR;
    }

    static int visibleRiders(Player viewer, Entity vehicle) {
        int riders = 0;
        for (var passenger : vehicle.getPassengers()) {
            if (!passenger.isValid() || passenger != viewer && !tracked(viewer, passenger)) continue;
            if (passenger instanceof Player player ? !visiblePlayer(player) : passenger.isInvisible()) continue;
            riders++;
        }
        return riders;
    }

    // Sharing requires both directions. The ray trace already checks the viewer's side.
    static Player sharingPartner(Player viewer) {
        var owner = entity(viewer, Player.class, 5);
        return owner != null && visiblePlayer(owner) && viewer.isTrackedBy(owner) && owner.canSee(viewer)
                ? owner : null;
    }

    static RayTraceResult block(Player viewer, Location eye, double maximum) {
        return trace(viewer, eye, maximum, null);
    }

    static RayTraceResult blockOrFluid(Player viewer, Location eye, double maximum) {
        return trace(viewer, eye, maximum, null, FluidCollisionMode.ALWAYS);
    }

    static RayTraceResult trace(Player viewer, Location eye, double maximum, Class<? extends Entity> type) {
        return trace(viewer, eye, maximum, type == null ? null : type::isInstance, FluidCollisionMode.NEVER);
    }

    static RayTraceResult trace(Player viewer, Location eye, double maximum, Predicate<Entity> filter,
                                FluidCollisionMode fluids) {
        Vector direction = eye.getDirection();
        double range = loadedRange(eye, direction, maximum, viewer);
        if (range <= 0) return null;
        var hit = filter == null ? eye.getWorld().rayTraceBlocks(eye, direction, range, fluids, false)
                : eye.getWorld().rayTrace(eye, direction, range, fluids, false, 0,
                        target -> target != viewer && filter.test(target) && !target.isInvisible()
                                && tracked(viewer, target));
        if (hit == null || hit.getHitPosition().distanceSquared(eye.toVector()) > range * range) return null;
        if (hit.getHitEntity() != null) return filter != null && filter.test(hit.getHitEntity()) ? hit : null;
        if (hit.getHitBlock() == null || hit.getHitBlockFace() == null) return null;
        var block = hit.getHitBlock();
        return available(eye.getWorld(), viewer, block.getX() >> 4, block.getZ() >> 4) ? hit : null;
    }

    // A large hitbox can reach across the chunk boundary before the client receives its center.
    static boolean tracked(Player viewer, Entity target) {
        return target.isTrackedBy(viewer) && viewer.canSee(target)
                && viewer.isChunkSent(Chunk.getChunkKey(Location.locToBlock(target.getX()) >> 4,
                        Location.locToBlock(target.getZ()) >> 4));
    }

    static Location label(Location eye, RayTraceResult hit) {
        return label(hit.getHitPosition().toLocation(eye.getWorld()), hit.getHitBlockFace());
    }

    static Location label(ItemFrame frame) {
        var face = frame.getFacing();
        var point = frame.getLocation().add(face.getDirection().multiply(.2));
        // The ordinary item tooltip appears above a wall frame.
        return face.getModY() == 0 ? point.subtract(0, .35, 0) : point;
    }

    // Keep the text outside the hit face, including when looking up at a ceiling.
    static Location label(Location point, BlockFace face) {
        return point.clone().add(face.getDirection().multiply(face == BlockFace.DOWN ? .5 : .1));
    }

    // Marker searches already measure each candidate for range or distance order.
    static boolean clear(Player viewer, Location eye, Location point, double distance, boolean ignorePassable) {
        if (!(distance > 0) || !Double.isFinite(distance) || point.getWorld() != eye.getWorld()) return false;
        var direction = new Vector(point.getX() - eye.getX(), point.getY() - eye.getY(), point.getZ() - eye.getZ())
                .multiply(1 / distance);
        return loadedRange(eye, direction, distance, viewer) >= distance
                && eye.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, ignorePassable) == null;
    }

    static double loadedRange(Location eye, Vector direction, double maximum, Player viewer) {
        // Paper's voxel traversal extends the segment by 1e-7 of its length at both ends.
        double margin = maximum * 1e-7;
        double dx = direction.getX(), dz = direction.getZ();
        int chunkX = Location.locToBlock(eye.getX() - margin * dx) >> 4;
        int chunkZ = Location.locToBlock(eye.getZ() - margin * dz) >> 4;
        var world = eye.getWorld();
        if (!available(world, viewer, chunkX, chunkZ)) return 0;
        double nextX = boundary(eye.getX(), chunkX, dx);
        double nextZ = boundary(eye.getZ(), chunkZ, dz);
        while (Math.min(nextX, nextZ) <= maximum + margin) {
            double distance = Math.min(nextX, nextZ);
            // Rounding can change which side of a corner the voxel trace visits first.
            if (Math.abs(nextX - nextZ) <= 1e-7
                    && (!available(world, viewer, chunkX + (dx > 0 ? 1 : -1), chunkZ)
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

    static boolean availableSquare(Player viewer, Location center, int radius) {
        var world = center.getWorld();
        long x = center.getBlockX(), z = center.getBlockZ();
        for (int cx = (int) ((x - radius) >> 4); cx <= (x + radius) >> 4; cx++) {
            for (int cz = (int) ((z - radius) >> 4); cz <= (z + radius) >> 4; cz++) {
                if (!available(world, viewer, cx, cz)) return false;
            }
        }
        return true;
    }

    static boolean available(World world, Player viewer, int x, int z) {
        return world.isChunkLoaded(x, z) && viewer.isChunkSent(Chunk.getChunkKey(x, z));
    }
}
