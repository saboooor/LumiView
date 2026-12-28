package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.util.BoundingBox;

/** Track block positions by chunk, allocating display state only while viewers are nearby. */
abstract class BlockLabels implements Listener {
    static final int BACKGROUND_ARGB = Color.fromARGB(75, 0, 0, 0).asARGB();

    private record Key(World world, int x, int z) {}

    private final class Group {
        // A null value is a discovered position with no client-side state yet.
        final Map<Location, BlockHolograms> blocks = new HashMap<>();
        boolean active;

        void refresh(BlockViewers nearby, BoundingBox reach) {
            active = true;
            var iterator = blocks.entrySet().iterator();
            while (iterator.hasNext()) {
                var block = iterator.next();
                Location base = block.getKey();
                BlockHolograms tracked = block.getValue();
                if (!reach.contains(base.getX() + .5, base.getY() + .5, base.getZ() + .5)) {
                    if (tracked != null) {
                        tracked.destroyAll();
                        block.setValue(null);
                    }
                    continue;
                }
                if (tracked == null) {
                    tracked = new BlockHolograms(base, sender, capacity);
                    block.setValue(tracked);
                }
                if (!refreshBlock(nearby, tracked, base.getBlock().getState(false))) {
                    tracked.destroyAll();
                    iterator.remove();
                }
            }
        }

        void hide() {
            if (!active) return;
            blocks.replaceAll((location, tracked) -> {
                if (tracked != null) tracked.destroyAll();
                return null;
            });
            active = false;
        }
    }

    private final PacketHolograms.Sender sender;
    private final double range;
    private final int capacity;
    private final Map<Key, Group> chunks = new HashMap<>();

    BlockLabels(PacketHolograms.Sender sender, double range, int capacity) {
        this.sender = sender;
        this.range = range;
        this.capacity = capacity;
    }

    final void track(Location location) {
        Key key = new Key(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
        chunks.computeIfAbsent(key, ignored -> new Group()).blocks.putIfAbsent(location.toBlockLocation(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public final void onUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        Group removed = chunks.remove(new Key(chunk.getWorld(), chunk.getX(), chunk.getZ()));
        if (removed != null) removed.hide();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public final void onWorldUnload(WorldUnloadEvent event) {
        chunks.entrySet().removeIf(entry -> {
            if (!event.getWorld().equals(entry.getKey().world())) return false;
            entry.getValue().hide();
            return true;
        });
    }

    final void refresh() {
        if (chunks.isEmpty()) return;
        BlockViewers nearby = new BlockViewers(range, sender, HologramGroup.BLOCKS);
        var iterator = chunks.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Key key = entry.getKey();
            Group group = entry.getValue();
            if (key.world() == null || !key.world().isChunkLoaded(key.x(), key.z())) {
                group.hide();
                iterator.remove();
            } else {
                var reach = nearby.blockRange(key.world(), key.x(), key.z());
                if (reach == null) {
                    group.hide();
                    continue;
                }
                group.refresh(nearby, reach);
                if (group.blocks.isEmpty()) iterator.remove();
            }
        }
    }

    /** Return false when the block has been replaced and should no longer be tracked. */
    abstract boolean refreshBlock(BlockViewers nearby, BlockHolograms tracked, BlockState state);

    final void forgetViewer(UUID id) {
        for (Group group : chunks.values()) {
            if (!group.active) continue;
            for (BlockHolograms tracked : group.blocks.values()) {
                if (tracked != null) tracked.forgetViewer(id);
            }
        }
    }

    final void disable() {
        chunks.values().forEach(Group::hide);
        chunks.clear();
    }
}
