package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Arrays;
import java.util.List;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShelfStockTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final Shelf shelf = mock(Shelf.class);
    private final ShelfInventory real = mock(ShelfInventory.class);
    private final Barrel barrel = mock(Barrel.class);
    private final Inventory storage = mock(Inventory.class);

    @BeforeEach
    void setUp() {
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).shelfItems(any());
        doCallRealMethod().when(plugin).shelfStock(any(), anyInt());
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
        when(behind.getState()).thenReturn(barrel);
        when(barrel.getInventory()).thenReturn(storage);
    }

    private void enable(boolean counts) {
        var config = mock(FileConfiguration.class);
        when(plugin.getConfig()).thenReturn(config);
        when(config.getBoolean("shelves", true)).thenReturn(true);
        when(config.getBoolean("shelf-stock-counts", false)).thenReturn(counts);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            bukkit.when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));
            plugin.onEnable();
        }
    }

    @Test
    void aPreviewAndAnUncountedHoverReadOnlyTheRequiredSlots() {
        enable(false);
        ItemStack[] contents = new ItemStack[54];
        for (int i = 0; i < 3; i++) {
            contents[i] = mock(ItemStack.class);
            when(contents[i].clone()).thenReturn(mock(ItemStack.class));
        }
        var slots = Arrays.asList(contents);
        var preview = slots.listIterator();
        var hover = slots.listIterator();
        when(storage.iterator()).thenReturn(preview).thenReturn(hover);
        assertEquals(3, plugin.shelfItems(shelf).length);
        assertEquals(0, plugin.shelfStock(shelf, 0).total());
        assertEquals(3, preview.nextIndex());
        assertEquals(1, hover.nextIndex());
        verify(storage, never()).getStorageContents();
    }

    @Test
    void onlyCountsAccessibleLinkedStorageAndKeepsRealShelfSlotsSeparate() {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getAmount()).thenReturn(48);
        when(stack.clone()).thenReturn(mock(ItemStack.class));
        when(storage.iterator()).thenReturn(List.of(stack).listIterator());

        assertNull(plugin.shelfStock(shelf, 0));
        verify(shelf, never()).getBlockData();
        enable(true);
        when(barrel.isLocked()).thenReturn(true);
        assertNull(plugin.shelfStock(shelf, 0));
        when(barrel.isLocked()).thenReturn(false);
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        assertNull(plugin.shelfStock(shelf, 0));
        verifyNoInteractions(storage);
        when(barrel.getLootTable()).thenReturn(null);
        assertEquals(48, plugin.shelfStock(shelf, 0).total());

        when(real.isEmpty()).thenReturn(false);
        when(real.getItem(1)).thenReturn(stack);
        assertNull(plugin.shelfStock(shelf, 0));
        assertEquals(new PreviewItems.Stock(stack, 0), plugin.shelfStock(shelf, 1));
        verify(storage).iterator();
    }
}
