package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.Shelf;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShelfInventory;
import org.bukkit.loot.LootTable;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ShelfInteractionTest {
    enum Change { NONE, BARREL, BOOK, DENY, LOCK, LOOT, REPLACE, FILL_SHELF, UNLOAD, DISCONNECT, TELEPORT, DEATH }

    @ParameterizedTest
    @EnumSource(Change.class)
    void onlyOpensTheCurrentAuthorizedContainer(Change change) {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        FileConfiguration config = mock(FileConfiguration.class);
        when(config.getBoolean("shelves", true)).thenReturn(true);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).onInteract(any());
        doCallRealMethod().when(plugin).isContainerCheck(any());

        World world = mock(World.class);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        Player player = mock(Player.class);
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        Block front = mock(Block.class), behind = mock(Block.class);
        when(front.getType()).thenReturn(Material.SPRUCE_SHELF);
        when(front.getWorld()).thenReturn(world);
        when(behind.getWorld()).thenReturn(world);
        when(behind.getType()).thenReturn(Material.BARREL);
        when(front.getRelative(BlockFace.SOUTH)).thenReturn(behind);
        Shelf shelf = mock(Shelf.class);
        var data = mock(org.bukkit.block.data.type.Shelf.class);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        when(shelf.getBlockData()).thenReturn(data);
        when(front.getBlockData()).thenReturn(data);
        when(shelf.getBlock()).thenReturn(front);
        when(front.getState(false)).thenReturn(shelf);
        ShelfInventory contents = mock(ShelfInventory.class);
        when(shelf.getInventory()).thenReturn(contents);
        when(contents.isEmpty()).thenReturn(true);

        Barrel before = mock(Barrel.class), after = mock(Barrel.class);
        when(behind.getState(false)).thenReturn(before);
        when(before.getBlock()).thenReturn(behind);
        when(after.getBlock()).thenReturn(behind);
        when(before.getType()).thenReturn(Material.BARREL);
        when(after.getType()).thenReturn(Material.BARREL);
        Inventory oldInventory = mock(Inventory.class), currentInventory = mock(Inventory.class);
        when(before.getInventory()).thenReturn(oldInventory);
        when(after.getInventory()).thenReturn(currentInventory);
        ItemStack book = mock(ItemStack.class);
        when(book.getType()).thenReturn(Material.BOOK);
        when(book.getAmount()).thenReturn(1);
        if (change == Change.BOOK) {
            when(plugin.namespace()).thenReturn("lumiview");
            BlockData barrel = mock(BlockData.class);
            when(barrel.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
            when(behind.getBlockData()).thenReturn(barrel);
            when(behind.getRelative(BlockFace.UP)).thenReturn(mock(Block.class));
        }
        PluginManager manager = mock(PluginManager.class);
        doAnswer(call -> {
            PlayerInteractEvent check = call.getArgument(0);
            assertSame(behind, check.getClickedBlock());
            when(behind.getState(false)).thenReturn(after);
            switch (change) {
                case BOOK -> {
                    assertSame(book, check.getItem());
                    assertEquals(BlockFace.UP, check.getBlockFace());
                    new PlacedItems(plugin).place(check);
                    verify(behind, never()).getRelative(BlockFace.UP);
                }
                case DENY -> check.setUseInteractedBlock(Event.Result.DENY);
                case LOCK -> when(after.isLocked()).thenReturn(true);
                case LOOT -> when(after.getLootTable()).thenReturn(mock(LootTable.class));
                case REPLACE -> when(behind.getState(false)).thenReturn(mock(org.bukkit.block.Furnace.class));
                case FILL_SHELF -> when(contents.isEmpty()).thenReturn(false);
                case UNLOAD -> when(world.isChunkLoaded(0, 0)).thenReturn(false);
                case DISCONNECT -> when(player.isOnline()).thenReturn(false);
                case TELEPORT -> when(player.getX()).thenReturn(500.0);
                case DEATH -> when(player.isDead()).thenReturn(true);
                case NONE -> { }
            }
            return null;
        }).when(manager).callEvent(any(PlayerInteractEvent.class));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            bukkit.when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));
            plugin.onEnable();
            if (change == Change.BARREL) {
                var normal = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, null,
                        behind, BlockFace.UP, EquipmentSlot.HAND);
                plugin.onInteract(normal);
                verify(behind, never()).getState(false);
                assertNotEquals(Event.Result.DENY, normal.useInteractedBlock());
                return;
            }
            var click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                    change == Change.BOOK ? book : null, front,
                    change == Change.BOOK ? BlockFace.UP : BlockFace.NORTH, EquipmentSlot.HAND);
            assertFalse(PlacedItems.isPlacement(click));
            plugin.onInteract(click);
            assertEquals(Event.Result.DENY, click.useInteractedBlock());
            verify(manager).callEvent(any(PlayerInteractEvent.class));
            verify(before, never()).getInventory();
            verify(front, never()).getState();
            verify(behind, never()).getState();
            if (change == Change.NONE || change == Change.BOOK) verify(player).openInventory(currentInventory);
            else verify(player, never()).openInventory(any(Inventory.class));
            if (change == Change.UNLOAD) verify(front).getState(false);
        }
    }
}
