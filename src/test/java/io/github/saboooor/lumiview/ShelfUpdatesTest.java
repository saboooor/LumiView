package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Shelf;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShelfInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShelfUpdatesTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final Shelf shelf = mock(Shelf.class);
    private final ShelfInventory real = mock(ShelfInventory.class), snapshot = mock(ShelfInventory.class);
    private final Player viewer = mock(Player.class), waiting = mock(Player.class);
    private final Location first = new Location(world, -2, 64, 5);
    private final Location second = new Location(world, -1, 64, 5);

    @BeforeEach
    void setUp() {
        doCallRealMethod().when(plugin).sendShelves(anySet(), anyBoolean());
        when(world.getUID()).thenReturn(UUID.randomUUID());
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(block.getState()).thenReturn(shelf);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Shelf.class));
        when(shelf.getInventory()).thenReturn(real);
        when(shelf.getSnapshotInventory()).thenReturn(snapshot);
        when(real.isEmpty()).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        when(world.getPlayersSeeingChunk(-1, 0)).thenReturn(List.of(viewer, waiting));
    }

    @Test
    void looksUpViewersOncePerChunkAndOnlyChangesSnapshots() {
        ItemStack display = mock(ItemStack.class);
        when(plugin.shelfItems(shelf)).thenReturn(new ItemStack[]{display});
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(world.getUID())).thenReturn(world);
            plugin.sendShelves(Set.of(first, second), true);
        }
        verify(world).getPlayersSeeingChunk(-1, 0);
        verify(world, never()).getPlayers();
        verify(viewer).isChunkSent(Chunk.getChunkKey(-1, 0));
        verify(viewer).sendBlockUpdate(first, shelf);
        verify(viewer).sendBlockUpdate(second, shelf);
        verify(waiting, never()).sendBlockUpdate(any(), any());
        verify(snapshot, times(2)).setItem(0, display);
        verify(real, never()).setItem(anyInt(), any());
    }

    @Test
    void skipsUnwatchedSnapshotsAndRechecksViewersWhenRestoringRealContents() {
        when(world.getPlayersSeeingChunk(-1, 0)).thenReturn(List.of(waiting)).thenReturn(List.of(viewer));
        Set<Location> locations = new HashSet<>(Set.of(first, second));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(world.getUID())).thenReturn(world);
            plugin.sendShelves(locations, true);
            verify(block, never()).getState();
            assertEquals(2, locations.size());
            plugin.sendShelves(locations, false);
        }
        verify(viewer, times(2)).sendBlockUpdate(any(), same(shelf));
        verify(plugin, never()).shelfItems(any());
        verifyNoInteractions(snapshot);
    }

    @Test
    void removesUnloadedAndReplacedShelvesAndPreservesOccupiedSlots() {
        Location unloaded = new Location(world, 0, 64, 5);
        Set<Location> locations = new HashSet<>(Set.of(first, second, unloaded));
        Block removed = mock(Block.class);
        when(world.getBlockAt(second)).thenReturn(removed);
        when(real.isEmpty()).thenReturn(false);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(world.getUID())).thenReturn(world);
            plugin.sendShelves(locations, true);
        }
        assertEquals(Set.of(first), locations);
        verify(world, never()).getPlayersSeeingChunk(0, 0);
        verify(viewer).sendBlockUpdate(first, shelf);
        verify(plugin, never()).shelfItems(any());
        verifyNoInteractions(snapshot);
    }
}
