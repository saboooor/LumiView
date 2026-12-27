package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Shelf;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShelfInventory;
import org.bukkit.loot.LootTable;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;

class ShelfStockTest {
    @Test
    void onlyCountsAccessibleLinkedStorageAndKeepsRealShelfSlotsSeparate() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).shelfStock(any(), anyInt());
        FileConfiguration config = mock(FileConfiguration.class);
        when(plugin.getConfig()).thenReturn(config);
        Shelf shelf = mock(Shelf.class);
        ShelfInventory real = mock(ShelfInventory.class);
        when(shelf.getInventory()).thenReturn(real);
        when(real.isEmpty()).thenReturn(true);
        var data = mock(org.bukkit.block.data.type.Shelf.class);
        when(shelf.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        Block front = mock(Block.class), behind = mock(Block.class);
        when(shelf.getBlock()).thenReturn(front);
        when(front.getRelative(BlockFace.SOUTH)).thenReturn(behind);
        World world = mock(World.class);
        when(behind.getWorld()).thenReturn(world);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        Barrel barrel = mock(Barrel.class);
        when(behind.getState()).thenReturn(barrel);
        Inventory storage = mock(Inventory.class);
        when(barrel.getInventory()).thenReturn(storage);
        ItemStack stack = mock(ItemStack.class);
        when(stack.isSimilar(stack)).thenReturn(true);
        when(stack.getAmount()).thenReturn(48);
        when(stack.clone()).thenReturn(mock(ItemStack.class));
        when(storage.getStorageContents()).thenReturn(new ItemStack[]{stack});

        assertNull(plugin.shelfStock(shelf, 0));
        verify(shelf, never()).getBlockData();
        when(config.getBoolean("shelves", true)).thenReturn(true);
        when(config.getBoolean("shelf-stock-counts", false)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            bukkit.when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));
            plugin.onEnable();
        }
        when(barrel.isLocked()).thenReturn(true);
        assertNull(plugin.shelfStock(shelf, 0));
        when(barrel.isLocked()).thenReturn(false);
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        assertNull(plugin.shelfStock(shelf, 0));
        verify(storage, never()).getStorageContents();
        when(barrel.getLootTable()).thenReturn(null);
        assertEquals(48, plugin.shelfStock(shelf, 0).total());

        when(real.isEmpty()).thenReturn(false);
        when(real.getItem(1)).thenReturn(stack);
        assertNull(plugin.shelfStock(shelf, 0));
        assertEquals(new PreviewItems.Stock(stack, 0), plugin.shelfStock(shelf, 1));
        verify(storage).getStorageContents();
    }
}
