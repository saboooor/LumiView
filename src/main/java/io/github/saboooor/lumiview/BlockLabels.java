package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;

/** Track block positions by chunk, allocating display state only while viewers are nearby. */
abstract class BlockLabels<T extends BlockLabels.Tracked> implements Listener {
    abstract static class Tracked {
        final Location blockLocation;
        final Set<UUID> viewers = new HashSet<>();

        Tracked(Location blockLocation) { this.blockLocation = blockLocation; }

        abstract int[] activeIds();
        abstract void reset();

        final void destroyAll(PacketHolograms.Sender sender) {
            if (!viewers.isEmpty()) {
                int[] ids = activeIds();
                for (UUID id : viewers) {
                    Player player = Bukkit.getPlayer(id);
                    if (player != null && ids.length > 0) sender.destroy(player, ids);
                }
                viewers.clear();
            }
            reset();
        }
    }

    private record Key(World world, int x, int z) {}

    private final class Group {
        // A null value is a discovered position with no client-side state yet.
        final Map<Location, T> blocks = new HashMap<>();
        boolean active;

        void refresh(BlockViewers nearby) {
            active = true;
            var iterator = blocks.entrySet().iterator();
            while (iterator.hasNext()) {
                var block = iterator.next();
                Location base = block.getKey();
                T tracked = block.getValue();
                if (tracked == null) {
                    tracked = create.apply(base);
                    block.setValue(tracked);
                }
                if (!refreshBlock(nearby, tracked, base.getBlock().getState(false))) {
                    tracked.destroyAll(sender);
                    iterator.remove();
                }
            }
        }

        void hide() {
            if (!active) return;
            blocks.replaceAll((location, tracked) -> {
                if (tracked != null) tracked.destroyAll(sender);
                return null;
            });
            active = false;
        }
    }

    final PacketHolograms.Sender sender;
    private final double range;
    private final Function<Location, T> create;
    private final Map<Key, Group> chunks = new HashMap<>();

    BlockLabels(PacketHolograms.Sender sender, double range, Function<Location, T> create) {
        this.sender = sender;
        this.range = range;
        this.create = create;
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
        BlockViewers nearby = new BlockViewers(range, sender);
        var iterator = chunks.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Key key = entry.getKey();
            Group group = entry.getValue();
            if (key.world() == null || !key.world().isChunkLoaded(key.x(), key.z())) {
                group.hide();
                iterator.remove();
            } else if (!nearby.hasCandidates(key.world(), key.x(), key.z())) {
                group.hide();
            } else {
                group.refresh(nearby);
                if (group.blocks.isEmpty()) iterator.remove();
            }
        }
    }

    /** Return false when the block has been replaced and should no longer be tracked. */
    abstract boolean refreshBlock(BlockViewers nearby, T tracked, BlockState state);

    final void forgetViewer(UUID id) {
        for (Group group : chunks.values()) {
            if (!group.active) continue;
            for (T tracked : group.blocks.values()) {
                if (tracked != null) tracked.viewers.remove(id);
            }
        }
    }

    final void disable() {
        chunks.values().forEach(Group::hide);
        chunks.clear();
    }
}
