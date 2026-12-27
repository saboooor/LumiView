package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/** A short-lived spatial index for one synchronous block display refresh. */
final class BlockViewers {
    private record Viewer(Player player, Location eye) {}

    private final Map<World, Map<Long, List<Viewer>>> worlds = new HashMap<>();
    private final double range;
    private final HologramGroup group;
    private final PacketHolograms.Sender sender;

    BlockViewers(double range, PacketHolograms.Sender sender, HologramGroup group) {
        this.group = group;
        this.range = range;
        this.sender = sender;
    }

    private Map<Long, List<Viewer>> index(World world) {
        Map<Long, List<Viewer>> chunks = new HashMap<>();
        // Front-facing text can sit just outside its block, including across a chunk edge.
        double radius = range + 1;
        for (Player player : world.getPlayers()) {
            if (!group.visibleTo(player)) continue;
            Location eye = player.getEyeLocation();
            Viewer viewer = new Viewer(player, eye);
            int minX = Location.locToBlock(eye.getX() - radius) >> 4;
            int maxX = Location.locToBlock(eye.getX() + radius) >> 4;
            int minZ = Location.locToBlock(eye.getZ() - radius) >> 4;
            int maxZ = Location.locToBlock(eye.getZ() + radius) >> 4;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    chunks.computeIfAbsent(Chunk.getChunkKey(x, z), ignored -> new ArrayList<>()).add(viewer);
                }
            }
        }
        return chunks;
    }

    private List<Viewer> candidates(Location base) {
        long key = Chunk.getChunkKey(base.getBlockX() >> 4, base.getBlockZ() >> 4);
        return worlds.computeIfAbsent(base.getWorld(), this::index).getOrDefault(key, List.of());
    }

    boolean hasCandidates(World world, int chunkX, int chunkZ) {
        return worlds.computeIfAbsent(world, this::index).containsKey(Chunk.getChunkKey(chunkX, chunkZ));
    }

    Map<UUID, Player> select(Location base, Location center, BlockFace facing) {
        return select(base, center, facing, null);
    }

    Map<UUID, Player> select(Location base, Location center, BlockFace facing, UUID owner) {
        List<Viewer> candidates = candidates(base);
        if (candidates.isEmpty()) return Map.of();
        long key = Chunk.getChunkKey(base.getBlockX() >> 4, base.getBlockZ() >> 4);
        Map<UUID, Player> viewers = new HashMap<>();
        for (Viewer viewer : candidates) {
            Location eye = viewer.eye();
            if (eye.distanceSquared(center) > range * range) continue;
            if (facing != null && (eye.getX() - center.getX()) * facing.getModX()
                    + (eye.getZ() - center.getZ()) * facing.getModZ() <= -.05) continue;
            Player player = viewer.player();
            if (owner != null && !owner.equals(player.getUniqueId())) continue;
            if (player.isChunkSent(key)) viewers.put(player.getUniqueId(), player);
        }
        return viewers;
    }

    void removeDeparted(Set<UUID> previous, Map<UUID, Player> current, Supplier<int[]> activeIds) {
        int[] ids = null;
        var iterator = previous.iterator();
        while (iterator.hasNext()) {
            UUID id = iterator.next();
            if (current.containsKey(id)) continue;
            iterator.remove();
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;
            if (ids == null) ids = activeIds.get();
            if (ids.length > 0) sender.destroy(player, ids);
        }
    }
}
