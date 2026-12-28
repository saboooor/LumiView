package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Dispenser;
import org.bukkit.block.data.type.Chest.Type;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProtectedInventoryTest {
    private final ActivityLabels labels = spy(new ActivityLabels(null, mock(PacketHolograms.Sender.class)));
    private final World world = mock(World.class);
    private final Location location = new Location(world, 3, 64, 6);
    private final ItemStack item = mock(ItemStack.class);

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void automatedTransfersRequireVisibilityOfBothVehicles(int mobile) {
        var sender = mock(PacketHolograms.Sender.class);
        var activity = new ActivityLabels(null, sender);
        var move = mock(InventoryMoveItemEvent.class);
        var source = mock(Inventory.class);
        var destination = mock(Inventory.class);
        var boat = mock(ChestBoat.class);
        var cart = mock(HopperMinecart.class);
        if ((mobile & 1) != 0) when(source.getHolder(false)).thenReturn(boat);
        if ((mobile & 2) != 0) when(destination.getHolder(false)).thenReturn(cart);
        when(boat.isValid()).thenReturn(true);
        when(cart.isValid()).thenReturn(true);
        when(boat.getInventory()).thenReturn(source);
        when(cart.getInventory()).thenReturn(destination);
        when(move.getSource()).thenReturn(source);
        when(move.getDestination()).thenReturn(destination);
        when(move.getItem()).thenReturn(item);
        when(item.clone()).thenReturn(item);
        when(destination.getLocation()).thenReturn(location);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var visible = mock(Player.class);
        var hidden = mock(Player.class);
        var viewers = List.of(visible, hidden);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(viewers);
        for (var viewer : viewers) {
            when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
            when(viewer.getEyeLocation()).thenReturn(location);
            when(viewer.isChunkSent(0L)).thenReturn(true);
            when(viewer.canSee(boat)).thenReturn(viewer == visible || mobile == 3);
            when(viewer.canSee(cart)).thenReturn(true);
            when(boat.isTrackedBy(viewer)).thenReturn(true);
            when(cart.isTrackedBy(viewer)).thenReturn(viewer == visible);
        }
        if (mobile == 1) when(boat.isInvisible()).thenReturn(true, false);
        else when(cart.isInvisible()).thenReturn(true, false);
        activity.onMove(move);
        verifyNoInteractions(sender);
        activity.onMove(move);
        verify(sender).spawnItem(same(visible), anyInt(), any(), any(), same(item), anyFloat(), any());
        verify(sender, never()).spawnItem(same(hidden), anyInt(), any(), any(), any(), anyFloat(), any());
        verify(source, times(2)).getHolder(false);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void checksBothTransferEndpointsBeforeStartingTheCooldown(boolean sourceLocked) {
        InventoryMoveItemEvent move = mock(InventoryMoveItemEvent.class);
        Inventory source = mock(Inventory.class), destination = mock(Inventory.class);
        Barrel barrel = mock(Barrel.class);
        when(move.getSource()).thenReturn(source);
        when(move.getDestination()).thenReturn(destination);
        when(move.getItem()).thenReturn(item);
        when(destination.getLocation()).thenReturn(location);
        when((sourceLocked ? source : destination).getHolder(false)).thenReturn(barrel);
        when(barrel.isPlaced()).thenReturn(true);
        when(barrel.getInventory()).thenReturn(sourceLocked ? source : destination);
        when(barrel.isLocked()).thenReturn(true);
        labels.onMove(move);
        when(barrel.isLocked()).thenReturn(false);
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        labels.onMove(move);
        verify(labels, never()).showItem(any(), any(), any(), anyFloat(), anyInt());

        when(barrel.getLootTable()).thenReturn(null);
        labels.onMove(move);
        verify(labels).showItem(eq(location), any(), same(item), anyFloat(), anyInt());
    }

    @Test
    void aSingleHalfCannotBypassProtectionOnTheOtherHalf() {
        var half = mock(Inventory.class);
        var chest = mock(Chest.class);
        var data = mock(org.bukkit.block.data.type.Chest.class);
        when(half.getHolder(false)).thenReturn(chest);
        when(chest.isPlaced()).thenReturn(true);
        when(chest.getBlockInventory()).thenReturn(half);
        when(chest.getBlockData()).thenReturn(data);
        when(data.getType()).thenReturn(Type.LEFT, Type.RIGHT, Type.SINGLE);
        assertFalse(InventoryVisibility.canDisplay(half));
        assertFalse(InventoryVisibility.canDisplay(half));
        assertTrue(InventoryVisibility.canDisplay(half));
        verify(chest, never()).getInventory();
    }

    @Test
    void rejectsSnapshotsAndOtherInventoriesUsingTheSameHolder() {
        var menu = mock(Inventory.class);
        var barrel = mock(Barrel.class);
        when(menu.getHolder(false)).thenReturn(barrel);
        when(barrel.getInventory()).thenReturn(menu);
        assertFalse(InventoryVisibility.canDisplay(menu));
        when(barrel.isPlaced()).thenReturn(true);
        when(barrel.getInventory()).thenReturn(mock(Inventory.class));
        assertFalse(InventoryVisibility.canDisplay(menu));
    }

    @Test
    void lockedDispensersNeverShowTheirContents() {
        BlockDispenseEvent event = mock(BlockDispenseEvent.class);
        Block block = mock(Block.class);
        Dispenser dispenser = mock(Dispenser.class);
        when(event.getBlock()).thenReturn(block);
        when(event.getItem()).thenReturn(item);
        when(block.getState(false)).thenReturn(dispenser);
        when(block.getLocation()).thenAnswer(call -> location.clone());
        when(dispenser.isLocked()).thenReturn(true);
        labels.onDispense(event);
        verify(labels, never()).showItem(any(), any(), any(), anyFloat(), anyInt());
    }
}
