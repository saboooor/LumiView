package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Shelf;
import org.bukkit.block.data.type.Chest.Type;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShelfInventory;
import org.bukkit.loot.LootTable;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class ShelfStockTest {
    private final MockedStatic<ItemComponents> components = mockStatic(ItemComponents.class);

    @AfterEach
    void closeRegistry() { components.close(); }

    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final Shelf shelf = mock(Shelf.class);
    private final ShelfInventory real = mock(ShelfInventory.class);
    private final Barrel barrel = mock(Barrel.class);
    private final Inventory storage = mock(Inventory.class);
    private final World world = mock(World.class);
    private final Block behind = mock(Block.class);
    private final Player viewer = mock(Player.class);
    private ShelfUpdates updates;

    @BeforeEach
    void setUp() {
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).shelfPreview(any());
        doCallRealMethod().when(plugin).shelfStock(any(), any(), anyInt());
        when(shelf.getInventory()).thenReturn(real);
        when(real.isEmpty()).thenReturn(true);
        var data = mock(org.bukkit.block.data.type.Shelf.class);
        when(shelf.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        Block front = mock(Block.class);
        when(shelf.getBlock()).thenReturn(front);
        when(front.getRelative(BlockFace.SOUTH)).thenReturn(behind);
        when(behind.getWorld()).thenReturn(world);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(behind.getState(false)).thenReturn(barrel);
        when(barrel.getInventory()).thenReturn(storage);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(viewer));
    }

    private Runnable enable(boolean counts, int seconds) {
        var config = mock(FileConfiguration.class);
        when(plugin.getConfig()).thenReturn(config);
        when(config.getBoolean("shelves", true)).thenReturn(true);
        when(config.getBoolean("shelf-stock-counts", false)).thenReturn(counts);
        when(config.getInt("shelf-page-seconds", 0)).thenReturn(seconds);
        var scheduler = mock(BukkitScheduler.class);
        var manager = mock(PluginManager.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            plugin.onEnable();
        }
        var refresh = ArgumentCaptor.forClass(Runnable.class);
        var listener = ArgumentCaptor.forClass(ShelfUpdates.class);
        verify(manager).registerEvents(listener.capture(), same(plugin));
        updates = listener.getValue();
        verify(scheduler).runTaskTimer(same(plugin), refresh.capture(), eq(1L), eq(10L));
        return refresh.getValue();
    }

    private void track(Shelf target, int x) {
        var location = new Location(world, x, 64, 3);
        var block = target.getBlock();
        when(target.getLocation()).thenReturn(location);
        when(world.getBlockAt(location)).thenReturn(block);
        when(block.getState(false)).thenReturn(target);
        var outgoing = mock(Shelf.class);
        when(block.getState()).thenReturn(outgoing);
        when(outgoing.getSnapshotInventory()).thenReturn(mock(ShelfInventory.class));
        updates.track(location);
    }

    @Test
    void hopperMovesCannotShowNewStockBeforeItsPreviewIsSent() {
        Runnable refresh = enable(false, 0);
        track(shelf, 3);
        var old = mock(ItemStack.class);
        var next = mock(ItemStack.class);
        when(old.clone()).thenReturn(old);
        when(next.clone()).thenReturn(next);
        var contents = new ItemStack[]{old};
        when(storage.iterator()).thenAnswer(call -> Arrays.asList(contents).listIterator());
        refresh.run();
        contents[0] = next;
        for (int tick = 0; tick < 5; tick++) assertSame(old, plugin.shelfStock(viewer, shelf, 0).item());
        verify(storage).iterator();
        refresh.run();
        assertSame(next, plugin.shelfStock(viewer, shelf, 0).item());
        verify(storage, times(2)).iterator();
    }

    @Test
    void aPreviewReadsOnlyTheRequiredSlotsAndAnUncountedHoverDoesNotReopenStorage() {
        var refresh = enable(false, 0);
        track(shelf, 3);
        ItemStack[] contents = new ItemStack[54];
        for (int i = 0; i < 3; i++) {
            contents[i] = mock(ItemStack.class);
            when(contents[i].clone()).thenReturn(mock(ItemStack.class));
        }
        var preview = Arrays.asList(contents).listIterator();
        when(storage.iterator()).thenReturn(preview);
        assertNull(plugin.shelfStock(viewer, shelf, 0));
        refresh.run();
        assertEquals(3, preview.nextIndex());
        clearInvocations(storage, barrel);
        assertEquals(0, plugin.shelfStock(viewer, shelf, 0).total());
        assertNull(plugin.shelfStock(mock(Player.class), shelf, 0));
        assertNull(plugin.shelfStock(viewer, shelf, 3));
        assertNull(plugin.shelfStock(viewer, shelf, -1));
        when(barrel.isLocked()).thenReturn(true);
        assertNull(plugin.shelfStock(viewer, shelf, 0));
        when(barrel.isLocked()).thenReturn(false);
        updates.forgetViewer(viewer.getUniqueId());
        assertNull(plugin.shelfStock(viewer, shelf, 0));
        verify(barrel, never()).getInventory();
        verifyNoInteractions(storage);
    }

    @Test
    void theSecondChestShelfUsesTheNextThreeItemsOnlyWhenTheFirstShelfIsEmpty() {
        enable(false, 0);
        Chest left = mock(Chest.class), right = mock(Chest.class);
        var pair = mock(DoubleChest.class);
        when(storage.getHolder(false)).thenReturn(pair);
        when(pair.getLeftSide(false)).thenReturn(left);
        when(pair.getRightSide(false)).thenReturn(right);
        for (Chest chest : List.of(left, right)) {
            int x = chest == left ? 3 : 4;
            when(chest.getX()).thenReturn(x);
            when(chest.getWorld()).thenReturn(world);
            when(chest.getLocation()).thenReturn(new Location(world, x, 64, 4));
            when(chest.getInventory()).thenReturn(storage);
            var data = mock(org.bukkit.block.data.type.Chest.class);
            when(data.getType()).thenReturn(chest == left ? Type.LEFT : Type.RIGHT);
            when(data.getFacing()).thenReturn(BlockFace.NORTH);
            when(chest.getBlockData()).thenReturn(data);
        }
        when(behind.getState(false)).thenReturn(left, right);
        var contents = new ItemStack[6];
        var previews = new ItemStack[6];
        for (int i = 0; i < 6; i++) {
            contents[i] = mock(ItemStack.class);
            previews[i] = mock(ItemStack.class);
            when(contents[i].clone()).thenReturn(previews[i]);
        }
        when(storage.iterator()).thenAnswer(call -> Arrays.asList(contents).listIterator());
        assertEquals(Arrays.asList(previews).subList(0, 3), plugin.shelfPreview(shelf));
        verify(right, never()).getBlock();

        Block partner = mock(Block.class), front = mock(Block.class);
        when(left.getBlock()).thenReturn(partner);
        when(partner.getRelative(BlockFace.NORTH)).thenReturn(front);
        when(front.getWorld()).thenReturn(world);
        var firstShelf = mock(Shelf.class);
        var firstInventory = mock(ShelfInventory.class);
        var facing = mock(org.bukkit.block.data.type.Shelf.class);
        when(front.getState(false)).thenReturn(firstShelf);
        when(firstShelf.getInventory()).thenReturn(firstInventory);
        when(firstInventory.isEmpty()).thenReturn(true, false);
        when(firstShelf.getBlockData()).thenReturn(facing);
        when(facing.getFacing()).thenReturn(BlockFace.NORTH);
        when(firstShelf.getBlock()).thenReturn(front);
        when(front.getRelative(BlockFace.SOUTH)).thenReturn(partner);
        when(partner.getWorld()).thenReturn(world);
        when(partner.getState(false)).thenReturn(left);
        assertEquals(Arrays.asList(previews).subList(3, 6), plugin.shelfPreview(shelf));
        assertEquals(Arrays.asList(previews).subList(0, 3), plugin.shelfPreview(shelf));
        verify(front, never()).getState();
        verify(pair, never()).getLeftSide();
        verify(pair, never()).getRightSide();
    }

    @Test
    void rotatedChestPagesKeepHoverCountsAndBothShelvesInSync() {
        Runnable refresh = enable(true, 1);
        Shelf other = mock(Shelf.class);
        var otherInventory = mock(ShelfInventory.class);
        when(other.getInventory()).thenReturn(otherInventory);
        when(otherInventory.isEmpty()).thenReturn(true);
        when(other.getBlock()).thenReturn(mock(Block.class));
        var facing = shelf.getBlockData();
        when(other.getBlockData()).thenReturn(facing);
        Chest left = link(shelf, behind, 3, Type.LEFT);
        Chest right = link(other, mock(Block.class), 4, Type.RIGHT);
        track(shelf, 3);
        track(other, 4);
        var pair = mock(DoubleChest.class);
        when(storage.getHolder(false)).thenReturn(pair);
        when(pair.getLeftSide(false)).thenReturn(left);
        when(pair.getRightSide(false)).thenReturn(right);
        var contents = new ItemStack[11];
        var previews = new ItemStack[10];
        for (int i = 0; i < previews.length; i++) {
            contents[i] = mock(ItemStack.class);
            previews[i] = mock(ItemStack.class);
            when(contents[i].clone()).thenReturn(previews[i]);
            when(contents[i].asOne()).thenReturn(previews[i]);
            when(previews[i].isSimilar(contents[i])).thenReturn(true);
            when(contents[i].getAmount()).thenReturn(i + 1);
        }
        contents[10] = contents[9];
        when(storage.iterator()).thenAnswer(call -> Arrays.asList(contents).listIterator());
        var expected = Arrays.asList(previews);
        refresh.run();
        refresh.run();
        assertEquals(expected.subList(0, 3), plugin.shelfPreview(shelf));
        assertEquals(expected.subList(3, 6), plugin.shelfPreview(other));
        refresh.run();
        assertEquals(expected.subList(6, 9), plugin.shelfPreview(shelf));
        assertEquals(expected.subList(9, 10), plugin.shelfPreview(other));
        assertEquals(new PreviewItems.Stock(previews[9], 20), plugin.shelfStock(viewer, other, 0));
        assertNull(plugin.shelfStock(viewer, other, 1));
        assertEquals(new PreviewItems.Stock(previews[8], 9), plugin.shelfStock(viewer, shelf, 2));
        when(otherInventory.isEmpty()).thenReturn(false);
        assertEquals(expected.subList(3, 6), plugin.shelfPreview(shelf));
        assertTrue(plugin.shelfPreview(other).isEmpty());
        when(otherInventory.isEmpty()).thenReturn(true);
        refresh.run();
        refresh.run();
        assertEquals(expected.subList(0, 3), plugin.shelfPreview(shelf));
        assertEquals(expected.subList(3, 6), plugin.shelfPreview(other));
        clearInvocations(storage);
        when(right.isLocked()).thenReturn(true);
        assertTrue(plugin.shelfPreview(shelf).isEmpty());
        assertNull(plugin.shelfStock(viewer, shelf, 0));
        verify(storage, never()).iterator();
    }

    private Chest link(Shelf front, Block container, int x, Type type) {
        var chest = mock(Chest.class);
        var data = mock(org.bukkit.block.data.type.Chest.class);
        var block = front.getBlock();
        when(block.getState(false)).thenReturn(front);
        when(block.getWorld()).thenReturn(world);
        when(block.getRelative(BlockFace.SOUTH)).thenReturn(container);
        when(container.getRelative(BlockFace.NORTH)).thenReturn(block);
        when(container.getState(false)).thenReturn(chest);
        when(container.getWorld()).thenReturn(world);
        when(chest.getBlock()).thenReturn(container);
        when(chest.getBlockData()).thenReturn(data);
        when(chest.getLocation()).thenReturn(new Location(world, x, 64, 4));
        when(chest.getInventory()).thenReturn(storage);
        when(chest.getWorld()).thenReturn(world);
        when(chest.getX()).thenReturn(x);
        when(data.getType()).thenReturn(type);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        return chest;
    }

    @Test
    void onlyCountsAccessibleLinkedStorageAndKeepsRealShelfSlotsSeparate() {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getAmount()).thenReturn(48);
        var image = mock(ItemStack.class);
        when(stack.clone()).thenReturn(image);
        when(image.isSimilar(stack)).thenReturn(true);
        var replacement = mock(ItemStack.class);
        when(replacement.getAmount()).thenReturn(55);
        var current = new ItemStack[]{stack, null};
        when(storage.iterator()).thenAnswer(call -> Arrays.asList(current).listIterator());

        assertNull(plugin.shelfStock(viewer, shelf, 0));
        verify(shelf, never()).getBlockData();
        var refresh = enable(true, 0);
        track(shelf, 3);
        refresh.run();
        clearInvocations(storage);
        when(barrel.isLocked()).thenReturn(true);
        assertNull(plugin.shelfStock(viewer, shelf, 0));
        when(barrel.isLocked()).thenReturn(false);
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        assertNull(plugin.shelfStock(viewer, shelf, 0));
        verifyNoInteractions(storage);
        when(barrel.getLootTable()).thenReturn(null);
        current[0] = replacement;
        current[1] = stack;
        assertEquals(48, plugin.shelfStock(viewer, shelf, 0).total());

        when(real.isEmpty()).thenReturn(false);
        when(real.getItem(1)).thenReturn(stack);
        assertNull(plugin.shelfStock(viewer, shelf, 0));
        assertEquals(new PreviewItems.Stock(stack, 0), plugin.shelfStock(viewer, shelf, 1));
        verify(storage).iterator();
    }
}
