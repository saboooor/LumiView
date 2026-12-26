package io.github.saboooor.lumiview;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;

/** Keeps chunk events local even when most saved placements are in other worlds or unloaded chunks. */
final class PlacementIndex {
    private record Key(UUID world, int x, int z) {}
    private final Map<Key, Map<Position, PlacedStack>> chunks = new HashMap<>();

    private static Key key(Position position) {
        return new Key(position.world(), position.x() >> 4, position.z() >> 4);
    }

    PlacedStack get(Position position) {
        var entries = chunks.get(key(position));
        return entries == null ? null : entries.get(position);
    }

    PlacedStack set(Position position, PlacedStack stack) {
        Key key = key(position);
        if (stack != null) return chunks.computeIfAbsent(key, ignored -> new HashMap<>()).put(position, stack);
        var entries = chunks.get(key);
        if (entries == null) return null;
        PlacedStack previous = entries.remove(position);
        if (entries.isEmpty()) chunks.remove(key);
        return previous;
    }

    List<Position> in(Chunk chunk) {
        var entries = chunks.get(new Key(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ()));
        return entries == null ? List.of() : List.copyOf(entries.keySet());
    }

    List<Position> loadedPositions() {
        List<Position> positions = new ArrayList<>();
        chunks.forEach((key, entries) -> {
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
