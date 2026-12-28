package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/** A short-lived spatial index for one synchronous display refresh. */
final class BlockViewers {
    private record Viewer(Player player, Location point) {}

    private final Map<World, Map<Long, List<Viewer>>> worlds = new HashMap<>();
    private final Map<World, List<Viewer>> shortScan;
    private final double range;
    private final HologramGroup group;
    private final PacketHolograms.Sender sender;
    private World lastWorld;
    private long lastKey;
    private List<Viewer> delivered = List.of();

    BlockViewers(double range, PacketHolograms.Sender sender, HologramGroup group) {
        this(range, sender, group, Integer.MAX_VALUE);
    }

    BlockViewers(double range, PacketHolograms.Sender sender, HologramGroup group, int lookups) {
        // For a handful of open menus it costs more to index each player in several chunks
        // than to check the sampled positions directly. Larger batches reuse the chunk index.
        shortScan = lookups <= 16 ? new HashMap<>() : null;
        this.group = group;
        this.range = range;
        this.sender = sender;
    }

    private Viewer sample(World world, Player player, Function<Player, Location> position) {
        if (!group.visibleTo(player)) return null;
        var point = position.apply(player);
        return world.equals(point.getWorld()) ? new Viewer(player, point) : null;
    }

    private List<Viewer> sample(World world) {
        var players = world.getPlayers();
        var viewers = new ArrayList<Viewer>(players.size());
        for (var player : players) {
            var viewer = sample(world, player, Player::getEyeLocation);
            if (viewer != null) viewers.add(viewer);
        }
        return viewers;
    }

    private Map<Long, List<Viewer>> index(World world) {
        // Front-facing text can sit just outside its block, including across a chunk edge.
        return index(world, range + 1, Player::getEyeLocation);
    }

    private Map<Long, List<Viewer>> index(World world, double radius, Function<Player, Location> position) {
        Map<Long, List<Viewer>> chunks = new HashMap<>();
        for (Player player : world.getPlayers()) {
            var viewer = sample(world, player, position);
            if (viewer == null) continue;
            var point = viewer.point();
            int minX = Location.locToBlock(point.getX() - radius) >> 4;
            int maxX = Location.locToBlock(point.getX() + radius) >> 4;
            int minZ = Location.locToBlock(point.getZ() - radius) >> 4;
            int maxZ = Location.locToBlock(point.getZ() + radius) >> 4;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    chunks.computeIfAbsent(Chunk.getChunkKey(x, z), ignored -> new ArrayList<>()).add(viewer);
                }
            }
        }
        return chunks;
    }

    // Block labels visit a whole chunk at a time. Each list belongs to one chunk in this refresh.
    private List<Viewer> candidates(World world, long key) {
        if (world == lastWorld && key == lastKey) return delivered;
        var viewers = worlds.computeIfAbsent(world, this::index).get(key);
        if (viewers != null) viewers.removeIf(viewer -> !viewer.player().isChunkSent(key));
        lastWorld = world;
        lastKey = key;
        delivered = viewers == null ? List.of() : viewers;
        return delivered;
    }

    // Compute a conservative box once per chunk. select() still checks exact distances and facing.
    BoundingBox blockRange(World world, int chunkX, int chunkZ) {
        BoundingBox box = null;
        for (var viewer : candidates(world, Chunk.getChunkKey(chunkX, chunkZ))) {
            if (box == null) box = BoundingBox.of(viewer.point(), 0, 0, 0);
            else box.union(viewer.point());
        }
        // Every label is less than a block from its block center, including discs at y + 1.46.
        return box == null ? null : box.expand(range + 1);
    }

    void indexDrops(World world, Map<Player, Location> positions) {
        // Dropped labels measure from the player's feet. Reuse positions already sampled by the direct path.
        worlds.put(world, index(world, range, player -> positions.computeIfAbsent(player, Player::getLocation)));
    }

    boolean collectIndexedDrop(Item item, Location location, Map<UUID, Player> viewers) {
        var chunks = worlds.get(location.getWorld());
        if (chunks == null) return false;
        long key = Chunk.getChunkKey(location);
        for (Viewer viewer : chunks.getOrDefault(key, List.of())) {
            var player = viewer.player();
            if (viewer.point().distanceSquared(location) <= range * range && item.isTrackedBy(player)
                    && player.canSee(item) && player.isChunkSent(key)) viewers.put(player.getUniqueId(), player);
        }
        return true;
    }

    // A private menu can only have one viewer. Avoid indexing every other player in the world.
    Map<UUID, Player> selectStation(Location center, UUID owner) {
        if (owner == null) return select(center, center, null);
        var player = Bukkit.getPlayer(owner);
        if (!group.visibleTo(player)) return Map.of();
        var eye = player.getEyeLocation();
        if (eye.getWorld() != center.getWorld() || eye.distanceSquared(center) > range * range
                || !player.isChunkSent(Chunk.getChunkKey(center))) return Map.of();
        Map<UUID, Player> viewers = HashMap.newHashMap(1);
        viewers.put(owner, player);
        return viewers;
    }

    Map<UUID, Player> select(Location base, Location center, BlockFace facing) {
        long key = Chunk.getChunkKey(base.getBlockX() >> 4, base.getBlockZ() >> 4);
        List<Viewer> candidates = shortScan == null ? candidates(base.getWorld(), key)
                : shortScan.computeIfAbsent(base.getWorld(), this::sample);
        if (candidates.isEmpty()) return Map.of();
        Map<UUID, Player> viewers = shortScan == null ? HashMap.newHashMap(candidates.size()) : new HashMap<>();
        for (Viewer viewer : candidates) {
            Location eye = viewer.point();
            double dx = eye.getX() - center.getX(), dy = eye.getY() - center.getY(), dz = eye.getZ() - center.getZ();
            if (dx * dx + dy * dy + dz * dz > range * range) continue;
            if (facing != null && dx * facing.getModX() + dz * facing.getModZ() <= -.05) continue;
            Player player = viewer.player();
            if (shortScan != null && !player.isChunkSent(key)) continue;
            viewers.put(player.getUniqueId(), player);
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
