package io.github.saboooor.lumiview;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;

/** Keeps chunk events local even when most saved placements are in other worlds or unloaded chunks. */
final class PlacementIndex {
    private record Key(UUID world, int x, int z) {}
    private final Map<Key, Map<Position, PlacedStack>> chunks = new HashMap<>();
    private final Set<Key> active = new LinkedHashSet<>();

    private static Key key(Position position) {
        return new Key(position.world(), position.x() >> 4, position.z() >> 4);
    }

    private static Key key(Chunk chunk) {
        return new Key(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
    }

    // Restoring a record from disk does not mean its chunk is ready for validation.
    void restore(Position position, PlacedStack stack) {
        entries(key(position)).put(position, stack);
    }

    private Map<Position, PlacedStack> entries(Key key) {
        return chunks.computeIfAbsent(key, ignored -> new HashMap<>());
    }

    void activate(Chunk chunk) {
        Key key = key(chunk);
        if (chunks.containsKey(key)) active.add(key);
    }

    void deactivate(Chunk chunk) {
        active.remove(key(chunk));
    }

    // The five-block hover search can overlap at most four chunks, even at a corner.
    boolean hasActiveNear(Location origin, double range) {
        UUID world = origin.getWorld().getUID();
        int minX = Location.locToBlock(origin.getX() - range) >> 4;
        int maxX = Location.locToBlock(origin.getX() + range) >> 4;
        int minZ = Location.locToBlock(origin.getZ() - range) >> 4;
        int maxZ = Location.locToBlock(origin.getZ() + range) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (active.contains(new Key(world, x, z))) return true;
            }
        }
        return false;
    }

    PlacedStack get(Position position) {
        var entries = chunks.get(key(position));
        return entries == null ? null : entries.get(position);
    }

    PlacedStack set(Position position, PlacedStack stack) {
        Key key = key(position);
        if (stack != null) {
            // A live placement may be the first one in an already loaded chunk.
            active.add(key);
            return entries(key).put(position, stack);
        }
        var entries = chunks.get(key);
        if (entries == null) return null;
        PlacedStack previous = entries.remove(position);
        if (entries.isEmpty()) {
            chunks.remove(key);
            active.remove(key);
        }
        return previous;
    }

    List<Position> in(Chunk chunk) {
        var entries = chunks.get(key(chunk));
        return entries == null ? List.of() : List.copyOf(entries.keySet());
    }

    List<Position> loadedPositions() {
        List<Position> positions = new ArrayList<>();
        active.forEach(key -> {
            var entries = chunks.get(key);
            var world = Bukkit.getWorld(key.world());
            if (world != null && world.isChunkLoaded(key.x(), key.z())
                    && world.getChunkAt(key.x(), key.z()).isEntitiesLoaded()) {
                positions.addAll(entries.keySet());
            }
        });
        return positions;
    }

    @FunctionalInterface
    interface Visitor {
        void accept(int index, Position position, PlacedStack stack);
    }

    void forEach(Visitor visitor) {
        int index = 0;
        for (var entries : chunks.values()) {
            for (var entry : entries.entrySet()) visitor.accept(index++, entry.getKey(), entry.getValue());
        }
    }
}
