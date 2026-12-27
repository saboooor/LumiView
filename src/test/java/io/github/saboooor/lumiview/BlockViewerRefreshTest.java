package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Player;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BlockViewerRefreshTest {
    private static final long CHUNK = Chunk.getChunkKey(-1, -1);

    private Player viewer(World world, double x) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getEyeLocation()).thenReturn(new Location(world, x, 65, .5));
        when(player.isChunkSent(CHUNK)).thenReturn(true);
        return player;
    }

    @Test
    void usesTheBlockChunkAndExactDistanceWhenTheLabelCrossesAnEdge() {
        BlockViewers viewers = new BlockViewers(12, mock(PacketHolograms.Sender.class));
        World world = mock(World.class);
        Location base = new Location(world, -1, 64, -1);
        Location center = new Location(world, .04, 65, -.5);
        Player edge = viewer(world, 12.04), outside = viewer(world, 12.05), behind = viewer(world, -.02);
        when(edge.getEyeLocation()).thenReturn(center.clone().add(12, 0, 0));
        when(outside.getEyeLocation()).thenReturn(center.clone().add(12.01, 0, 0));
        when(behind.getEyeLocation()).thenReturn(center.clone().subtract(.06, 0, 0));
        when(world.getPlayers()).thenReturn(List.of(edge, outside, behind));

        assertEquals(Set.of(edge.getUniqueId()), viewers.select(base, center, BlockFace.EAST).keySet());
        assertEquals(Set.of(edge.getUniqueId(), behind.getUniqueId()), viewers.select(base, center, null).keySet());
        verify(world).getPlayers();
        verify(edge, times(2)).isChunkSent(CHUNK);
        World other = mock(World.class);
        assertFalse(viewers.hasCandidates(other, -1, -1));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void refreshesCountOnlyChangesForCurrentAndArrivingViewers(boolean brewing) {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(1, 2);
        World world = mock(World.class);
        Location base = new Location(world, -1, 64, -1);
        Block block = mock(Block.class);
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        when(world.getBlockAt(base)).thenReturn(block);
        Player first = viewer(world, .5), second = viewer(world, -1);
        when(world.getPlayers()).thenReturn(List.of(first)).thenReturn(List.of(first, second));
        ItemStack full = mock(ItemStack.class), last = mock(ItemStack.class);
        when(full.getAmount()).thenReturn(64);
        when(last.getAmount()).thenReturn(1);
        when(full.clone()).thenReturn(full);
        when(last.clone()).thenReturn(last);
        when(full.isSimilar(last)).thenReturn(true);
        when(last.isSimilar(last)).thenReturn(true);
        Runnable refresh;
        if (brewing) {
            var labels = new BrewingStandLabels(sender);
            BrewingStand stand = mock(BrewingStand.class);
            BrewerInventory inventory = mock(BrewerInventory.class);
            when(block.getState(false)).thenReturn(stand);
            when(stand.getInventory()).thenReturn(inventory);
            when(inventory.getItem(3)).thenReturn(full, last);
            labels.track(base);
            refresh = labels::refresh;
        } else {
            var labels = new FurnaceLabels(sender);
            Furnace furnace = mock(Furnace.class);
            var data = mock(org.bukkit.block.data.type.Furnace.class);
            FurnaceInventory inventory = mock(FurnaceInventory.class);
            when(block.getState(false)).thenReturn(furnace);
            when(furnace.getBlockData()).thenReturn(data);
            when(data.getFacing()).thenReturn(BlockFace.SOUTH);
            when(furnace.getType()).thenReturn(Material.FURNACE);
            when(furnace.getInventory()).thenReturn(inventory);
            when(inventory.getFuel()).thenReturn(full, last);
            labels.track(base);
            refresh = labels::refresh;
        }

        refresh.run();
        refresh.run();
        refresh.run();
        verify(sender).spawnItem(same(first), eq(1), any(), any(), same(full), anyFloat(), any());
        verify(sender).updateItem(first, 1, last);
        verify(sender).spawnItem(same(second), eq(1), any(), any(), same(last), anyFloat(), any());
        verify(sender, never()).updateItem(same(second), anyInt(), any());
    }

    @Test
    void skipsAllBlockReadsInUnwatchedChunksAndPrunesReplacementsOnReturn() {
        var sender = mock(PacketHolograms.Sender.class);
        var furnaces = new FurnaceLabels(sender);
        var stands = new BrewingStandLabels(sender);
        var tiles = new TileDisplayLabels(sender);
        World world = mock(World.class);
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        Block block = mock(Block.class);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        for (int x = -8; x < 0; x++) {
            for (int z = -8; z < 0; z++) {
                furnaces.track(new Location(world, x, 64, z));
                stands.track(new Location(world, x, 65, z));
                tiles.track(new Location(world, x, 66, z));
            }
        }
        Player player = viewer(world, 90);
        when(world.getPlayers()).thenReturn(List.of(player));
        Runnable refresh = () -> {
            furnaces.refresh();
            stands.refresh();
            tiles.refresh();
        };
        refresh.run();
        verify(block, never()).getState(false);
        verify(world, never()).getBlockAt(any(Location.class));
        verify(world, times(3)).isChunkLoaded(-1, -1);
        when(player.getEyeLocation()).thenReturn(new Location(world, -4, 65, -4));
        refresh.run(); // All 192 blocks were replaced while the player was away.
        refresh.run();
        verify(block, times(192)).getState(false);
        verifyNoInteractions(sender);
    }

    @Test
    void chunkAndWorldUnloadsRemoveOnlyTheirOwnLocations() {
        var labels = new BrewingStandLabels(mock(PacketHolograms.Sender.class));
        World first = mock(World.class), other = mock(World.class);
        for (World world : List.of(first, other)) {
            when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
            Player player = viewer(world, 0);
            when(world.getPlayers()).thenReturn(List.of(player));
            when(world.getBlockAt(any(Location.class))).thenReturn(mock(Block.class));
            labels.track(new Location(world, -1, 64, -1));
            labels.track(new Location(world, 0, 64, -1));
        }
        Chunk chunk = mock(Chunk.class);
        when(chunk.getWorld()).thenReturn(first);
        when(chunk.getX()).thenReturn(-1);
        when(chunk.getZ()).thenReturn(-1);
        var unload = mock(ChunkUnloadEvent.class);
        when(unload.getChunk()).thenReturn(chunk);
        labels.onUnload(unload);
        var unloadWorld = mock(WorldUnloadEvent.class);
        when(unloadWorld.getWorld()).thenReturn(other);
        labels.onWorldUnload(unloadWorld);
        labels.refresh();
        verify(first).getBlockAt(new Location(first, 0, 64, -1));
        verify(first, never()).getBlockAt(new Location(first, -1, 64, -1));
        verify(other, never()).getBlockAt(any(Location.class));
    }

    @Test
    void samplesEachPlayerOnceForManyStandsAndCleansUpDepartures() {
        var sender = mock(PacketHolograms.Sender.class);
        AtomicInteger ids = new AtomicInteger();
        when(sender.nextEntityId()).thenAnswer(call -> ids.incrementAndGet());
        var labels = new BrewingStandLabels(sender);
        World world = mock(World.class);
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        Block block = mock(Block.class);
        BrewingStand stand = mock(BrewingStand.class);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(block.getState(false)).thenReturn(stand);
        BrewerInventory inventory = mock(BrewerInventory.class);
        when(stand.getInventory()).thenReturn(inventory);
        ItemStack bottle = mock(ItemStack.class);
        when(bottle.clone()).thenReturn(bottle);
        when(bottle.isSimilar(bottle)).thenReturn(true);
        when(inventory.getItem(0)).thenReturn(bottle);
        for (int x = -6; x < 0; x++) {
            for (int z = -6; z < 0; z++) labels.track(new Location(world, x, 64, z));
        }

        Player first = viewer(world, .5), second = viewer(world, -1), distant = viewer(world, 90);
        when(world.getPlayers()).thenReturn(List.of(first, second, distant));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(first.getUniqueId())).thenReturn(first);
            bukkit.when(() -> Bukkit.getPlayer(second.getUniqueId())).thenReturn(second);
            labels.refresh();
            verify(sender, times(72)).spawnItem(any(), anyInt(), any(), any(), any(), anyFloat(), any());
            verify(world).getPlayers();
            verify(first).getEyeLocation();
            verify(distant).getEyeLocation();
            verify(distant, never()).isChunkSent(anyLong());

            when(first.getEyeLocation()).thenReturn(new Location(world, 80, 65, 0));
            labels.refresh();
            verify(sender, times(36)).destroy(same(first), anyInt());
            verify(sender, never()).destroy(same(second), anyInt());

            when(second.isChunkSent(CHUNK)).thenReturn(false);
            clearInvocations(stand, inventory);
            labels.refresh();
            verify(sender, times(36)).destroy(same(second), anyInt());
            verify(stand, never()).getInventory();
            verifyNoInteractions(inventory);

            when(second.isChunkSent(CHUNK)).thenReturn(true);
            labels.refresh();
            verify(sender, times(72)).spawnItem(same(second), anyInt(), any(), any(), any(), anyFloat(), any());
            verify(world, times(4)).getPlayers();

            clearInvocations(sender, block);
            when(world.getPlayers()).thenReturn(List.of(distant));
            labels.refresh();
            labels.refresh();
            verify(sender, times(36)).destroy(same(second), anyInt());
            verifyNoInteractions(block);

            when(world.getPlayers()).thenReturn(List.of(second));
            labels.refresh();
            verify(sender, times(36)).spawnItem(same(second), anyInt(), any(), any(), any(), anyFloat(), any());
            when(world.isChunkLoaded(-1, -1)).thenReturn(false);
            labels.refresh();
            verify(sender, times(72)).destroy(same(second), anyInt());
            verify(block, times(36)).getState(false);
        }
    }
}
