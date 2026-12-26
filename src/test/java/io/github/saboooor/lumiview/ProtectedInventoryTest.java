package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Dispenser;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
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
    void checksBothChestHalvesBeforeBroadcastingInventoryClicks() {
        InventoryClickEvent click = mock(InventoryClickEvent.class);
        InventoryView view = mock(InventoryView.class);
        Player player = mock(Player.class);
        Inventory inventory = mock(Inventory.class);
        DoubleChest chest = mock(DoubleChest.class);
        Chest left = mock(Chest.class), right = mock(Chest.class);
        when(click.getView()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(inventory);
        when(click.getWhoClicked()).thenReturn(player);
        when(player.getLocation()).thenAnswer(call -> location.clone());
        when(click.getClickedInventory()).thenReturn(inventory);
        when(click.getAction()).thenReturn(InventoryAction.PICKUP_ALL);
        when(click.getCurrentItem()).thenReturn(item);
        when(inventory.getLocation()).thenReturn(location);
        when(inventory.getHolder(false)).thenReturn(chest);
        when(chest.getLeftSide(false)).thenReturn(left);
        labels.onInventoryClick(click);
        when(chest.getRightSide(false)).thenReturn(right);
        when(right.isLocked()).thenReturn(true);
        labels.onInventoryClick(click);
        when(right.isLocked()).thenReturn(false);
        when(left.getLootTable()).thenReturn(mock(LootTable.class));
        labels.onInventoryClick(click);
        verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());

        when(left.getLootTable()).thenReturn(null);
        labels.onInventoryClick(click);
        verify(labels).animateItem(eq(location), any(), any(), same(item), anyFloat(), anyInt());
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
