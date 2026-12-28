package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.loot.LootTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class GolemChestTest extends ItemComponentFixture {
    private final GolemSorting sorting = new GolemSorting();
    private final InventoryView view = mock(InventoryView.class);
    private final Inventory top = mock(Inventory.class);
    private final Chest holder = mock(Chest.class);
    private final Block block = mock(Block.class);
    private final Player viewer = mock(Player.class);
    private final ItemStack ingot = mock(ItemStack.class);
    private final World world = mock(World.class);
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(ingot);
        when(ingot.getType()).thenReturn(Material.COPPER_INGOT);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.isOnline()).thenReturn(true);
        when(viewer.getWorld()).thenReturn(world);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 14, 65, 1));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(block.getType()).thenReturn(Material.COPPER_CHEST);
        components.when(() -> ItemComponents.copperChest(Material.COPPER_CHEST)).thenReturn(true);
        when(view.getPlayer()).thenReturn(viewer);
        when(view.getTopInventory()).thenReturn(top);
        when(top.getLocation()).thenReturn(new Location(world, 15, 64, 2));
        when(top.getSize()).thenReturn(27);
        when(top.getMaxStackSize()).thenReturn(64);
        when(top.getHolder(false)).thenReturn(holder);
        when(holder.isPlaced()).thenReturn(true);
        when(holder.getBlockInventory()).thenReturn(top);
        var data = mock(org.bukkit.block.data.type.Chest.class);
        when(data.getType()).thenReturn(org.bukkit.block.data.type.Chest.Type.SINGLE);
        when(holder.getBlockData()).thenReturn(data);
    }

    @AfterEach
    void clear() {
        HologramGroup.clear();
    }

    private static ItemStack stone(int count) {
        var type = mock(Material.class);
        when(type.translationKey()).thenReturn("block.minecraft.stone");
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(count);
        return item;
    }

    private void close() {
        sorting.onClose(new InventoryCloseEvent(view, InventoryCloseEvent.Reason.PLAYER));
    }

    private String reading() {
        var message = ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendActionBar(message.capture());
        return plain.serialize(message.getValue());
    }

    @ParameterizedTest
    @CsvSource({"1,1,2", "8,8,2", "16,16,2", "17,16,3", "64,16,5"})
    void countsTripsPerStackAndShowsTheFirstOccupiedSlot(int count, int next, int trips) {
        var first = stone(count);
        var last = stone(8);
        when(top.getItem(4)).thenReturn(first);
        when(top.getItem(26)).thenReturn(last);
        close();
        assertEquals("Pickup · Slot 5 · " + next + " × block.minecraft.stone · " + trips + " loads total", reading());
        verify(first, never()).setAmount(anyInt());
        verify(top, never()).setItem(anyInt(), any());
    }

    private static ItemStack cargo(Material type, int count) {
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(count);
        when(item.getMaxStackSize()).thenReturn(64);
        return item;
    }

    @ParameterizedTest
    @CsvSource({"CHEST,3,3", "TRAPPED_CHEST,16,16", "CHEST,64,16"})
    void checksOneLoadOnCloseWithoutMovingASample(Material type, int count, int load) {
        when(block.getType()).thenReturn(type);
        var sample = cargo(Material.STONE, count);
        when(viewer.getInventory().getItemInMainHand()).thenReturn(sample);
        close();
        assertEquals("Drop-off · Room for " + load + "/" + load + " · First slot 1", reading());
        verify(sample, never()).setAmount(anyInt());
        verify(top, never()).setItem(anyInt(), any());
    }

    @Test
    void aGapBeforeAMatchingStackReceivesTheWholeLoadButCannotQualifyTheChest() {
        var sample = cargo(Material.STONE, 16);
        var different = cargo(Material.GRANITE, 1);
        var same = cargo(Material.STONE, 1);
        when(top.getItem(0)).thenReturn(different);
        assertEquals("Drop-off · Needs matching material", plain.serialize(GolemSorting.delivery(top, sample)));
        when(top.getItem(26)).thenReturn(same);
        assertEquals("Drop-off · Room for 16/16 · First slot 2", plain.serialize(GolemSorting.delivery(top, sample)));
        verify(same, never()).isSimilar(any());
    }

    @Test
    void deliveryUsesCompatibleRoomInOrderEvenIfOnlyPartOfTheStackFits() {
        var sample = cargo(Material.STONE, 16);
        var renamed = cargo(Material.STONE, 1);
        var partial = cargo(Material.STONE, 61);
        when(partial.isSimilar(sample)).thenReturn(true);
        when(top.getItem(anyInt())).thenReturn(renamed);
        assertEquals("Drop-off · Material matches but no room", plain.serialize(GolemSorting.delivery(top, sample)));
        when(top.getItem(2)).thenReturn(partial);
        when(top.getItem(7)).thenReturn(partial);
        assertEquals("Drop-off · Room for 6/16 · First slot 3", plain.serialize(GolemSorting.delivery(top, sample)));
        when(top.getItem(8)).thenReturn(null);
        assertEquals("Drop-off · Room for 16/16 · First slot 3", plain.serialize(GolemSorting.delivery(top, sample)));
        verify(partial, never()).setAmount(anyInt());
    }

    @Test
    void suppressesDeliveryForSecretsAndCustomLimitsThatWouldClampTheTransfer() {
        var sample = cargo(Material.STONE, 16);
        var secret = cargo(Material.STONE, 8);
        components.when(() -> ItemComponents.hidesName(secret)).thenReturn(true);
        assertNull(GolemSorting.delivery(top, secret));
        assertNull(GolemSorting.delivery(top, null));
        verify(top, never()).getItem(anyInt());
        when(top.getItem(26)).thenReturn(secret);
        assertNull(GolemSorting.delivery(top, sample));
        when(top.getItem(26)).thenReturn(null);
        when(top.getMaxStackSize()).thenReturn(8);
        assertNull(GolemSorting.delivery(top, sample));
        verify(secret, never()).getType();
    }

    @Test
    void hiddenItemsStopTheScanAndNeverContributeToTheTotal() {
        var secret = stone(64);
        components.when(() -> ItemComponents.hidesName(secret)).thenReturn(true);
        when(top.getItem(1)).thenReturn(secret);
        assertNull(GolemSorting.pickup(top));
        var first = stone(1);
        when(top.getItem(0)).thenReturn(first);
        assertEquals("Pickup · Slot 1 · 1 × block.minecraft.stone", plain.serialize(GolemSorting.pickup(top)));
        verify(secret, never()).getAmount();
        verify(top, never()).getItem(2);
    }

    @Test
    void waitsForBothHalvesAndChecksBothLocksBeforeReadingTheSecondHalf() {
        var both = mock(DoubleChestInventory.class);
        var right = mock(Inventory.class);
        var pair = mock(DoubleChest.class);
        var second = mock(Chest.class);
        when(view.getTopInventory()).thenReturn(both);
        when(both.getLeftSide()).thenReturn(top);
        when(both.getRightSide()).thenReturn(right);
        when(right.getLocation()).thenReturn(new Location(world, 16, 64, 2));
        when(both.getSize()).thenReturn(54);
        when(both.getHolder(false)).thenReturn(pair);
        when(pair.getLeftSide(false)).thenReturn(holder);
        when(pair.getRightSide(false)).thenReturn(second);
        when(pair.getInventory()).thenReturn(both);
        when(second.isPlaced()).thenReturn(true);
        when(second.isLocked()).thenReturn(true, false);
        var last = stone(3);
        when(both.getItem(53)).thenReturn(last);
        close();
        verify(both, never()).getHolder(false);
        when(world.isChunkLoaded(1, 0)).thenReturn(true);
        when(viewer.isChunkSent(org.bukkit.Chunk.getChunkKey(1, 0))).thenReturn(true);
        close();
        verify(both, never()).getItem(anyInt());
        close();
        assertEquals("Pickup · Slot 54 · 3 × block.minecraft.stone · 1 load total", reading());
    }

    @ParameterizedTest
    @ValueSource(strings = {"forced", "spectator", "activity", "ingot", "concealed", "remote", "virtual", "lock", "loot", "other"})
    void ignoresUnsupportedMenusAndPrivateStorage(String condition) {
        switch (condition) {
            case "forced" -> {
                sorting.onClose(new InventoryCloseEvent(view, InventoryCloseEvent.Reason.OPEN_NEW));
                verify(top, never()).getHolder(false);
                return;
            }
            case "spectator" -> when(viewer.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(viewer, true);
            case "ingot" -> when(ingot.getType()).thenReturn(Material.IRON_INGOT);
            case "concealed" -> components.when(() -> ItemComponents.hidesName(ingot)).thenReturn(true);
            case "remote" -> when(top.getLocation()).thenReturn(new Location(world, 1, 64, 2));
            case "virtual" -> when(holder.getBlockInventory()).thenReturn(mock(Inventory.class));
            case "lock" -> when(holder.isLocked()).thenReturn(true);
            case "loot" -> when(holder.getLootTable()).thenReturn(mock(LootTable.class));
            case "other" -> when(block.getType()).thenReturn(Material.BARREL);
        }
        close();
        verify(top, never()).getItem(anyInt());
        verify(viewer, never()).sendActionBar(any(Component.class));
    }
}
