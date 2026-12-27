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
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BrewingStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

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
        assertFalse(viewers.hasCandidates(new Location(other, -1, 64, -1)));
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
        }
    }
}
