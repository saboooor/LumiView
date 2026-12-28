package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Display;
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
    void workstationPreviewsAndBlockLabelsFilterViewersSeparately() {
        var sender = mock(PacketHolograms.Sender.class);
        World world = mock(World.class);
        var base = new Location(world, -1, 64, -1);
        var blocks = viewer(world, .5);
        var stations = viewer(world, .5);
        when(world.getPlayers()).thenReturn(List.of(blocks, stations));
        try {
            HologramGroup.BLOCKS.setHidden(stations, true);
            HologramGroup.WORKSTATIONS.setHidden(blocks, true);
            assertEquals(Set.of(blocks.getUniqueId()), new BlockViewers(12, sender, HologramGroup.BLOCKS)
                    .select(base, base, null).keySet());
            assertEquals(Set.of(stations.getUniqueId()), new BlockViewers(12, sender, HologramGroup.WORKSTATIONS)
                    .select(base, base, null).keySet());
        } finally {
            HologramGroup.clear();
        }
    }

    @Test
    void checksThePrivateStationOwnerDirectlyOnEachRefresh() {
        var group = HologramGroup.WORKSTATIONS;
        var viewers = new BlockViewers(12, mock(PacketHolograms.Sender.class), group);
        var world = mock(World.class);
        var center = new Location(world, -.5, 65, -.5);
        var player = viewer(world, 0);
        var owner = player.getUniqueId();
        try (var bukkit = mockStatic(Bukkit.class)) {
            assertTrue(viewers.selectStation(center, owner).isEmpty());
            bukkit.when(() -> Bukkit.getPlayer(owner)).thenReturn(player);
            when(player.getEyeLocation()).thenReturn(center.clone().add(12, 0, 0));
            assertEquals(Map.of(owner, player), viewers.selectStation(center, owner));
            group.setHidden(player, true);
            assertTrue(viewers.selectStation(center, owner).isEmpty());
            group.setHidden(player, false);
            when(player.isChunkSent(CHUNK)).thenReturn(false);
            assertTrue(viewers.selectStation(center, owner).isEmpty());
            when(player.isChunkSent(CHUNK)).thenReturn(true);
            when(player.getEyeLocation()).thenReturn(center.clone().add(12.01, 0, 0));
            assertTrue(viewers.selectStation(center, owner).isEmpty());
            var other = mock(World.class);
            when(player.getEyeLocation()).thenReturn(new Location(other, -.5, 65, -.5));
            assertTrue(viewers.selectStation(center, owner).isEmpty());
            verify(world, never()).getPlayers();
        } finally {
            HologramGroup.clear();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 16, 17, 40})
    void bothStationPathsSampleOnceAndCheckDeliveryPerChunk(int stations) {
        var group = HologramGroup.WORKSTATIONS;
        var viewers = new BlockViewers(12, mock(PacketHolograms.Sender.class), group, stations);
        var world = mock(World.class);
        var other = mock(World.class);
        var west = new Location(world, -.5, 65, -.5);
        var east = west.clone().add(1, 0, 0);
        var edge = viewer(world, 0);
        var hidden = viewer(world, 0);
        var moved = viewer(other, 0);
        var both = viewer(world, 0);
        when(edge.getEyeLocation()).thenReturn(west.clone().add(0, 12, 0));
        when(edge.isChunkSent(Chunk.getChunkKey(east))).thenReturn(true);
        when(both.isChunkSent(Chunk.getChunkKey(east))).thenReturn(true);
        var onlyWest = viewer(world, 0);
        when(world.getPlayers()).thenReturn(List.of(edge, both, hidden, moved, onlyWest));
        try {
            group.setHidden(hidden, true);
            assertEquals(Set.of(both.getUniqueId(), edge.getUniqueId(), onlyWest.getUniqueId()),
                    viewers.selectStation(west, null).keySet());
            assertEquals(Set.of(both.getUniqueId()), viewers.selectStation(east, null).keySet());
            verify(world).getPlayers();
            verify(hidden, never()).getEyeLocation();
            verify(both).getEyeLocation();
            verify(onlyWest).getEyeLocation();
        } finally {
            HologramGroup.clear();
        }
    }

    @Test
    void usesTheBlockChunkAndExactDistanceWhenTheLabelCrossesAnEdge() {
        BlockViewers viewers = new BlockViewers(12, mock(PacketHolograms.Sender.class), HologramGroup.BLOCKS);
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
        verify(edge).isChunkSent(CHUNK);
        World other = mock(World.class);
        assertNull(viewers.blockRange(other, -1, -1));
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
    void stableSlotsSkipThePerViewerPacketLoop() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(1, 2);
        var nearby = new BlockViewers(12, sender, HologramGroup.BLOCKS);
        World world = mock(World.class);
        var base = new Location(world, -1, 64, -1);
        var display = new BlockHolograms(base, sender, 2);
        var viewers = spy(new HashMap<UUID, Player>());
        Player player = viewer(world, 1);
        viewers.put(player.getUniqueId(), player);
        var item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        Runnable refresh = () -> {
            display.begin(nearby, viewers, Display.Billboard.CENTER);
            display.item(viewers, 0, item, base.clone(), .2f);
            display.text(viewers, 1, Component.text("Ready"), base.clone(), .2f);
            display.finish(viewers);
        };
        refresh.run();
        clearInvocations(sender, viewers);
        refresh.run();
        verifyNoInteractions(sender);
        verify(viewers, never()).entrySet();
        verify(viewers, never()).keySet();
        verify(viewers, never()).values();
        verify(item).clone();
    }

    @Test
    void rotatingAFurnaceMovesExistingDisplaysAndSwapsViewersWithoutStaleCounts() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(41, 42);
        var labels = new FurnaceLabels(sender);
        World world = mock(World.class);
        Location base = new Location(world, -1, 64, -1);
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        Player stays = viewer(world, 1), leaves = viewer(world, 2), arrives = viewer(world, 3);
        when(world.getPlayers()).thenReturn(List.of(stays, leaves)).thenReturn(List.of(stays, arrives));
        var block = mock(Block.class);
        var furnace = mock(Furnace.class);
        var data = mock(org.bukkit.block.data.type.Furnace.class);
        var inventory = mock(FurnaceInventory.class);
        when(world.getBlockAt(base)).thenReturn(block);
        when(block.getState(false)).thenReturn(furnace);
        when(furnace.getType()).thenReturn(Material.FURNACE);
        when(furnace.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(BlockFace.SOUTH, BlockFace.EAST);
        when(furnace.getInventory()).thenReturn(inventory);
        var pair = mock(ItemStack.class);
        when(pair.getAmount()).thenReturn(2);
        when(pair.clone()).thenReturn(pair);
        when(pair.isSimilar(pair)).thenReturn(true);
        when(inventory.getFuel()).thenReturn(pair);
        labels.track(base);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(leaves.getUniqueId())).thenReturn(leaves);
            labels.refresh();
            clearInvocations(sender);
            labels.refresh();
            verify(sender).destroy(leaves, 41, 42);
            verify(sender).teleport(same(stays), eq(41), argThat(at -> at.getYaw() == -90f));
            verify(sender).teleport(same(stays), eq(42), argThat(at -> at.getYaw() == -90f));
            verify(sender).spawnItem(same(arrives), eq(41), any(), any(), same(pair), anyFloat(), any());
            verify(sender).spawnText(same(arrives), eq(42), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
            verifyNoMoreInteractions(sender);

            clearInvocations(sender);
            labels.refresh();
            verifyNoInteractions(sender);
            var last = mock(ItemStack.class);
            when(last.getAmount()).thenReturn(1);
            when(last.clone()).thenReturn(last);
            when(inventory.getFuel()).thenReturn(last);
            labels.refresh();
            for (Player viewer : List.of(stays, arrives)) {
                verify(sender).destroy(viewer, 42);
                verify(sender).updateItem(viewer, 41, last);
            }
            verifyNoMoreInteractions(sender);
        }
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
    void keepTheEntireViewingSphereForTheHighestAndWidestLabels() {
        var world = mock(World.class);
        var base = new Location(world, -16, 64, -16);
        var player = viewer(world, 0);
        when(world.getPlayers()).thenReturn(List.of(player));
        var sender = mock(PacketHolograms.Sender.class);
        for (var offset : List.of(base.clone().add(.5, 1.46, .5), base.clone().add(-.04, .55, .5),
                base.clone().add(.5, .66, 1.04))) {
            for (var face : List.of(BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                when(player.getEyeLocation()).thenReturn(offset.clone().add(face.getDirection().multiply(12)));
                var nearby = new BlockViewers(12, sender, HologramGroup.BLOCKS);
                var reach = nearby.blockRange(world, -1, -1);
                assertNotNull(reach);
                assertTrue(reach.contains(base.clone().add(.5, .5, .5).toVector()));
                assertFalse(reach.contains(base.clone().add(.5, 30.5, .5).toVector()));
            }
        }
    }

    @Test
    void boundsCoverAllDeliveredFloorsButKeepIndependentRecipients() {
        var world = mock(World.class);
        Player below = viewer(world, -1), above = viewer(world, -1), unsent = viewer(world, -1);
        when(world.getPlayers()).thenReturn(List.of(above, unsent, below));
        when(below.getEyeLocation()).thenReturn(new Location(world, -1, -40, -1));
        when(above.getEyeLocation()).thenReturn(new Location(world, -1, 160, -1));
        when(unsent.getEyeLocation()).thenReturn(new Location(world, -1, 290, -1));
        when(unsent.isChunkSent(CHUNK)).thenReturn(false);
        var nearby = new BlockViewers(12, mock(PacketHolograms.Sender.class), HologramGroup.BLOCKS);
        var bounds = nearby.blockRange(world, -1, -1);
        assertNotNull(bounds);
        assertFalse(bounds.contains(-1, 290, -1));
        for (Player viewer : List.of(below, above)) {
            var center = viewer.getEyeLocation();
            assertTrue(bounds.contains(center.toVector()));
            assertEquals(Set.of(viewer.getUniqueId()), nearby.select(center, center, null).keySet());
        }
        var between = new Location(world, -1, 64, -1);
        assertTrue(nearby.select(between, between, null).isEmpty());
    }

    @Test
    void skipOtherFloorsAndUnsentColumnsButKeepTheBeaconHeightMargin() {
        World world = mock(World.class);
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        var player = viewer(world, -.5);
        when(world.getPlayers()).thenReturn(List.of(player));
        var lower = new Location(world, -1, -48, -1);
        var upper = new Location(world, -1, 180, -1);
        var block = mock(Block.class);
        var beacon = mock(Beacon.class);
        when(beacon.getTier()).thenReturn(2);
        when(block.getState(false)).thenReturn(beacon);
        when(world.getBlockAt(lower)).thenReturn(block);
        when(world.getBlockAt(upper)).thenReturn(block);
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(12, 13, 14);
        var labels = new TileDisplayLabels(sender);
        labels.track(lower);
        labels.track(upper);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(player.getUniqueId())).thenReturn(player);
            labels.refresh();
            verify(world, never()).getBlockAt(any(Location.class));
            when(player.getEyeLocation()).thenReturn(lower.clone().add(.5, 13.25, .5));
            labels.refresh(); // Exactly 12 blocks above the beacon's label.
            verify(world).getBlockAt(lower);
            verify(world, never()).getBlockAt(upper);
            verify(sender).spawnText(same(player), eq(12), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
            when(player.getEyeLocation()).thenReturn(upper.clone().add(.5, 1.5, .5));
            labels.refresh();
            verify(sender).destroy(player, 12);
            verify(world).getBlockAt(upper);
            when(player.isChunkSent(CHUNK)).thenReturn(false);
            labels.refresh();
            verify(sender).destroy(player, 13);
            verify(block, times(2)).getState(false);
            when(player.isChunkSent(CHUNK)).thenReturn(true);
            when(player.getEyeLocation()).thenReturn(lower.clone().add(.5, 1.5, .5));
            labels.refresh();
            verify(sender).spawnText(same(player), eq(14), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
            verify(block, times(3)).getState(false);
        }
    }

    @Test
    void chunkAndWorldUnloadsRemoveOnlyTheirOwnLocations() {
        var labels = new BrewingStandLabels(mock(PacketHolograms.Sender.class));
        World first = mock(World.class), other = mock(World.class);
        for (World world : List.of(first, other)) {
            when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
            Player player = viewer(world, 0);
            when(player.isChunkSent(Chunk.getChunkKey(0, -1))).thenReturn(true);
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
            verify(first).isChunkSent(CHUNK);
            verify(second).isChunkSent(CHUNK);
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
