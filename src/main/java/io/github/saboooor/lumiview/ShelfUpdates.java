package io.github.saboooor.lumiview;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Shelf;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

/** Keep shelf previews in sync without repeatedly serializing identical block entity packets. */
final class ShelfUpdates implements Listener {
    // Repair previews overwritten by other block updates every five seconds, staggered by position.
    private static final int RESEND_PASSES = 10;
    private static final Preview REAL = new Preview(null, List.of());

    private record Key(World world, int x, int z) {
        static Key of(Chunk chunk) { return new Key(chunk.getWorld(), chunk.getX(), chunk.getZ()); }
    }

    // PreviewItems returns detached, single-item stacks. Never cache a live shelf or inventory.
    private record Preview(BlockData state, List<ItemStack> items) {}

    private static final class Group {
        final Map<Location, Preview> shelves = new HashMap<>();
        Set<UUID> viewers = new HashSet<>();

        void forget(UUID id) {
            if (viewers.remove(id) && viewers.isEmpty()) shelves.replaceAll((location, previous) -> null);
        }
    }

    private final LumiViewPlugin plugin;
    private final Map<Key, Group> chunks = new HashMap<>();
    private final long passesPerPage;
    private long pass;

    ShelfUpdates(LumiViewPlugin plugin, int pageSeconds) {
        this.plugin = plugin;
        passesPerPage = 2L * pageSeconds;
    }

    // Hover lookups and both halves of a linked pair use the last shelf refresh as their clock.
    long page() { return passesPerPage <= 0 || pass == 0 ? 0 : (pass - 1) / passesPerPage; }

    void track(Location location) {
        Key key = new Key(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
        chunks.computeIfAbsent(key, ignored -> new Group()).shelves.put(location, null);
    }

    void invalidate(Block block) {
        Group group = chunks.get(new Key(block.getWorld(), block.getX() >> 4, block.getZ() >> 4));
        if (group != null) group.shelves.replace(block.getLocation(), null);
    }

    void unload(Chunk chunk) { chunks.remove(Key.of(chunk)); }

    void unload(World world) { chunks.keySet().removeIf(key -> world.equals(key.world())); }

    void forgetViewer(UUID id) { chunks.values().forEach(group -> group.forget(id)); }

    @EventHandler
    public void chunkSent(PlayerChunkLoadEvent event) {
        // A client may reload a chunk between two polls, replacing all previews with real shelf data.
        Group group = chunks.get(Key.of(event.getChunk()));
        if (group != null) group.forget(event.getPlayer().getUniqueId());
    }

    void refresh() {
        pass++;
        chunks.entrySet().removeIf(entry -> {
            Key key = entry.getKey();
            if (!key.world().isChunkLoaded(key.x(), key.z())) return true;
            send(key, entry.getValue(), true);
            return entry.getValue().shelves.isEmpty();
        });
    }

    void disable() {
        chunks.forEach((key, group) -> {
            if (key.world().isChunkLoaded(key.x(), key.z())) send(key, group, false);
        });
        chunks.clear();
    }

    private void send(Key key, Group group, boolean previews) {
        long chunk = Chunk.getChunkKey(key.x(), key.z());
        List<Player> all = new ArrayList<>(), arrivals = new ArrayList<>();
        Set<UUID> current = new HashSet<>();
        for (Player player : key.world().getPlayersSeeingChunk(key.x(), key.z())) {
            if (!player.isChunkSent(chunk)) continue;
            all.add(player);
            UUID id = player.getUniqueId();
            current.add(id);
            if (!group.viewers.contains(id)) arrivals.add(player);
        }
        if (all.isEmpty()) {
            if (!group.viewers.isEmpty()) {
                group.viewers.clear();
                group.shelves.replaceAll((location, previous) -> null);
            }
            return;
        }
        group.viewers = current;
        var iterator = group.shelves.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Location location = entry.getKey();
            Block block = location.getBlock();
            Preview next = REAL;
            if (previews) {
                if (!(block.getState(false) instanceof Shelf live)) {
                    iterator.remove();
                    continue;
                }
                List<ItemStack> items = plugin.shelfPreview(live);
                if (!items.isEmpty()) next = new Preview(live.getBlockData(), items);
            }
            boolean repair = next != REAL && Math.floorMod(location.hashCode(), RESEND_PASSES) == pass % RESEND_PASSES;
            List<Player> recipients = !previews || repair || !next.equals(entry.getValue()) ? all : arrivals;
            if (recipients.isEmpty()) continue;
            // Only ever edit the detached state used for the outgoing block update.
            if (!(block.getState() instanceof Shelf outgoing)) {
                iterator.remove();
                continue;
            }
            if (!next.items().isEmpty()) {
                var snapshot = outgoing.getSnapshotInventory();
                for (int slot = 0; slot < next.items().size(); slot++) snapshot.setItem(slot, next.items().get(slot));
            }
            for (Player viewer : recipients) viewer.sendBlockUpdate(location, outgoing);
            entry.setValue(next);
        }
    }
}
