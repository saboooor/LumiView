package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

class PlacementIndexTest {
    @Test
    void isolatesChunkSnapshotsAndRestoresRemovedEntries() {
        var index = new PlacementIndex();
        UUID id = UUID.randomUUID();
        World world = mock(World.class);
        when(world.getUID()).thenReturn(id);
        Chunk chunk = mock(Chunk.class);
        when(chunk.getWorld()).thenReturn(world);
        when(chunk.getX()).thenReturn(-2);
        when(chunk.getZ()).thenReturn(1);
        Position first = new Position(id, -17, 64, 31);
        Position next = new Position(id, -16, 64, 31);
        Position other = new Position(UUID.randomUUID(), -17, 64, 31);
        PlacedStack stack = mock(PlacedStack.class);
        for (Position position : List.of(first, next, other)) assertNull(index.set(position, stack));
        var snapshot = index.in(chunk);
        PlacedStack previous = index.set(first, null);
        assertSame(stack, previous);
        assertNull(index.get(first));
        assertTrue(index.in(chunk).isEmpty());
        assertEquals(List.of(first), snapshot);
        index.set(first, previous);
        assertEquals(snapshot, index.in(chunk));
        assertSame(stack, index.get(first));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            when(world.isChunkLoaded(-2, 1)).thenReturn(true);
            when(world.getChunkAt(-2, 1)).thenReturn(chunk);
            assertTrue(index.loadedPositions().isEmpty());
            when(chunk.isEntitiesLoaded()).thenReturn(true);
            assertEquals(List.of(first), index.loadedPositions());
            when(chunk.isEntitiesLoaded()).thenReturn(false);
            assertTrue(index.loadedPositions().isEmpty());
            verify(world, never()).getChunkAt(-1, 1);
            verify(chunk, never()).getEntities();
        }
        var saved = new HashMap<Position, PlacedStack>();
        index.forEach((number, position, value) -> {
            assertEquals(saved.size(), number);
            saved.put(position, value);
        });
        assertEquals(java.util.Map.of(first, stack, next, stack, other, stack), saved);
    }
}
