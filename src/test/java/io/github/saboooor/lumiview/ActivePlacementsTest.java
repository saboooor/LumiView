package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ActivePlacementsTest {
    private final PlacementIndex index = new PlacementIndex();
    private final UUID id = UUID.randomUUID();
    private final World world = mock(World.class);
    private final Chunk chunk = mock(Chunk.class);
    private final Position first = new Position(id, -1, 65, 16);
    private final Position second = new Position(id, -15, 66, 19);
    private final PlacedStack stack = mock(PlacedStack.class);

    @BeforeEach
    void setup() {
        when(world.getUID()).thenReturn(id);
        when(chunk.getWorld()).thenReturn(world);
        when(chunk.getX()).thenReturn(-1);
        when(chunk.getZ()).thenReturn(1);
        when(chunk.isEntitiesLoaded()).thenReturn(true);
        when(world.getChunkAt(-1, 1)).thenReturn(chunk);
        when(world.isChunkLoaded(-1, 1)).thenReturn(true);
    }

    @Test
    void validationOnlyProbesTheActiveChunkAmongThousandsOfSavedChunks() {
        for (int x = 0; x < 4095; x++) index.restore(new Position(id, x * 16, 64, 16), stack);
        index.restore(first, stack);
        index.activate(chunk);
        AtomicInteger probes = new AtomicInteger();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenAnswer(call -> {
                probes.incrementAndGet();
                return world;
            });
            assertEquals(List.of(first), index.loadedPositions());
            assertEquals(1, probes.get());
            verify(world, times(1)).isChunkLoaded(anyInt(), anyInt());
        }
        var saved = new HashMap<Position, PlacedStack>();
        index.forEach((number, position, value) -> saved.put(position, value));
        assertEquals(4096, saved.size());
    }

    @Test
    void loadingAndUnloadingDoesNotAlterStoredItemsOrActivateOtherWorlds() {
        Position elsewhere = new Position(UUID.randomUUID(), first.x(), first.y(), first.z());
        index.restore(first, stack);
        index.restore(elsewhere, stack);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            assertTrue(index.loadedPositions().isEmpty());
            index.activate(chunk);
            index.activate(chunk);
            assertEquals(List.of(first), index.loadedPositions());
            index.deactivate(chunk);
            assertTrue(index.loadedPositions().isEmpty());
            assertEquals(List.of(first), index.in(chunk));
            assertSame(stack, index.get(elsewhere));
            bukkit.verify(() -> Bukkit.getWorld(elsewhere.world()), never());
            index.activate(chunk);
            assertEquals(List.of(first), index.loadedPositions());
        }
    }

    @Test
    void liveEditsActivateAnEmptyChunkUntilTheLastRemovalAndSupportRollback() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            index.activate(chunk);
            assertTrue(index.loadedPositions().isEmpty());
            index.set(first, stack);
            index.set(second, stack);
            assertEquals(2, index.loadedPositions().size());
            index.set(first, null);
            assertEquals(List.of(second), index.loadedPositions());
            PlacedStack previous = index.set(second, null);
            assertTrue(index.loadedPositions().isEmpty());
            index.set(second, previous);
            assertEquals(List.of(second), index.loadedPositions());
            when(world.isChunkLoaded(-1, 1)).thenReturn(false);
            assertTrue(index.loadedPositions().isEmpty());
        }
    }
}
