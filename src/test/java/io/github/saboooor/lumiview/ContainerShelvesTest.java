package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.stream.Stream;
import org.bukkit.World;
import org.bukkit.block.*;
import org.bukkit.block.data.type.Chest.Type;
import org.bukkit.inventory.Inventory;
import org.bukkit.loot.LootTable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class ContainerShelvesTest {
    static Stream<Class<? extends Container>> containers() {
        return Stream.of(Barrel.class, Furnace.class, BlastFurnace.class, Smoker.class,
                Hopper.class, Dispenser.class, Dropper.class, BrewingStand.class,
                ShulkerBox.class, Crafter.class);
    }

    @ParameterizedTest
    @MethodSource("containers")
    void linksOtherContainersRegardlessOfTheirFacing(Class<? extends Container> type) {
        Shelf shelf = mock(Shelf.class);
        var data = mock(org.bukkit.block.data.type.Shelf.class);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        when(shelf.getBlockData()).thenReturn(data);
        Block shelfBlock = mock(Block.class), behind = mock(Block.class);
        World world = mock(World.class);
        when(shelf.getBlock()).thenReturn(shelfBlock);
        when(shelfBlock.getRelative(BlockFace.SOUTH)).thenReturn(behind);
        when(behind.getWorld()).thenReturn(world);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        Container container = mock(type);
        when(behind.getState(false)).thenReturn(container);

        assertSame(container, LumiViewPlugin.containerBehind(shelf));
        verify(behind, never()).getState();

        when(world.isChunkLoaded(0, 0)).thenReturn(false);
        assertNull(LumiViewPlugin.containerBehind(shelf));
    }

    @Test
    void refusesShelfToShelfLinks() {
        Shelf shelf = mock(Shelf.class);
        var data = mock(org.bukkit.block.data.type.Shelf.class);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        when(shelf.getBlockData()).thenReturn(data);
        Block block = mock(Block.class), behind = mock(Block.class);
        World world = mock(World.class);
        when(shelf.getBlock()).thenReturn(block);
        when(block.getRelative(BlockFace.SOUTH)).thenReturn(behind);
        when(behind.getWorld()).thenReturn(world);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(behind.getState(false)).thenReturn(mock(Shelf.class));
        assertNull(LumiViewPlugin.containerBehind(shelf));
    }

    @Test
    void refusesLockedContainersAndUnresolvedLootBeforeReadingInventory() {
        Barrel barrel = mock(Barrel.class);
        when(barrel.isLocked()).thenReturn(true);
        assertFalse(LumiViewPlugin.safeToPreview(barrel));
        verify(barrel, never()).getInventory();
        when(barrel.isLocked()).thenReturn(false);
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        assertFalse(LumiViewPlugin.safeToPreview(barrel));
        verify(barrel, never()).getInventory();
    }

    @ParameterizedTest
    @CsvSource({
            "NORTH, LEFT, 15, 0, 1, 0", "NORTH, RIGHT, 0, 0, -1, 0",
            "SOUTH, LEFT, 0, 0, -1, 0", "SOUTH, RIGHT, 15, 0, 1, 0",
            "EAST, LEFT, 0, 15, 0, 1", "EAST, RIGHT, 0, 0, 0, -1",
            "WEST, LEFT, 0, 0, 0, -1", "WEST, RIGHT, 0, 15, 0, 1"
    })
    void requiresTheOtherChunkBeforeResolvingDoubleInventory(BlockFace facing, Type type,
            int x, int z, int partnerX, int partnerZ) {
        Chest chest = mock(Chest.class);
        World world = mock(World.class);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(chest.getWorld()).thenReturn(world);
        when(chest.getX()).thenReturn(x);
        when(chest.getZ()).thenReturn(z);
        var data = mock(org.bukkit.block.data.type.Chest.class);
        when(data.getType()).thenReturn(type);
        when(data.getFacing()).thenReturn(facing);
        when(chest.getBlockData()).thenReturn(data);
        Inventory inventory = mock(Inventory.class);
        when(chest.getInventory()).thenReturn(inventory);
        when(inventory.getHolder(false)).thenReturn(chest);

        assertFalse(LumiViewPlugin.safeToPreview(chest));
        assertTrue(LumiViewPlugin.blocked(chest));
        verify(chest, never()).getInventory();

        when(world.isChunkLoaded(partnerX, partnerZ)).thenReturn(true);
        // A single inventory is still insufficient when the block data expects two halves.
        assertFalse(LumiViewPlugin.safeToPreview(chest));
        verify(chest).getInventory();
    }

    @Test
    void singleChestNeedsNoPartnerAndStillChecksItsLid() {
        Chest chest = mock(Chest.class);
        var data = mock(org.bukkit.block.data.type.Chest.class);
        when(data.getType()).thenReturn(Type.SINGLE);
        when(chest.getBlockData()).thenReturn(data);
        assertTrue(LumiViewPlugin.safeToPreview(chest));
        assertFalse(LumiViewPlugin.blocked(chest));
        when(chest.isBlocked()).thenReturn(true);
        assertTrue(LumiViewPlugin.blocked(chest));
        verify(chest, never()).getInventory();
        verify(chest, never()).getWorld();
    }

    @Test
    void checksBothHalvesOfDoubleChest() {
        Chest chest = mock(Chest.class), other = mock(Chest.class);
        World world = mock(World.class);
        when(chest.getWorld()).thenReturn(world);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var data = mock(org.bukkit.block.data.type.Chest.class);
        when(data.getType()).thenReturn(Type.LEFT);
        when(data.getFacing()).thenReturn(BlockFace.NORTH);
        when(chest.getBlockData()).thenReturn(data);
        Inventory inventory = mock(Inventory.class);
        DoubleChest pair = mock(DoubleChest.class);
        when(chest.getInventory()).thenReturn(inventory);
        when(inventory.getHolder(false)).thenReturn(pair);
        when(pair.getLeftSide(false)).thenReturn(chest);
        when(pair.getRightSide(false)).thenReturn(other);
        assertTrue(LumiViewPlugin.safeToPreview(chest));
        assertFalse(LumiViewPlugin.blocked(chest));
        when(other.isBlocked()).thenReturn(true);
        assertTrue(LumiViewPlugin.blocked(chest));
        when(other.isLocked()).thenReturn(true);
        assertFalse(LumiViewPlugin.safeToPreview(chest));
        when(other.isLocked()).thenReturn(false);
        when(other.getLootTable()).thenReturn(mock(LootTable.class));
        assertFalse(LumiViewPlugin.safeToPreview(chest));
    }
}
