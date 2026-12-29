package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Crafter;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Hopper;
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

class ContainerSignalTest extends ItemComponentFixture {
    private final ContainerSignal listener = new ContainerSignal();
    private final InventoryView view = mock(InventoryView.class);
    private final Inventory top = mock(Inventory.class);
    private final Hopper holder = mock(Hopper.class);
    private final Block block = mock(Block.class);
    private final Player player = mock(Player.class);
    private final ItemStack comparator = mock(ItemStack.class);
    private final World world = mock(World.class);
    private final ItemStack[] contents = new ItemStack[5];

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(comparator);
        when(comparator.getType()).thenReturn(Material.COMPARATOR);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(new Location(world, 14, 65, 1));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(block.getType()).thenReturn(Material.HOPPER);
        when(view.getPlayer()).thenReturn(player);
        when(view.getTopInventory()).thenReturn(top);
        when(top.getLocation()).thenReturn(new Location(world, 15, 64, 2));
        when(top.getSize()).thenReturn(5);
        when(top.getMaxStackSize()).thenReturn(64);
        when(top.getHolder(false)).thenReturn(holder);
        when(holder.isPlaced()).thenReturn(true);
        when(holder.getInventory()).thenReturn(top);
        when(top.getContents()).thenReturn(contents);
    }

    @AfterEach
    void clear() { HologramGroup.clear(); }

    private static ItemStack stack(int count, int limit) {
        var item = mock(ItemStack.class);
        when(item.getAmount()).thenReturn(count);
        when(item.getMaxStackSize()).thenReturn(limit);
        return item;
    }

    private void close() {
        listener.onClose(new InventoryCloseEvent(view, InventoryCloseEvent.Reason.PLAYER));
    }

    @ParameterizedTest
    @CsvSource({"0,0", "1,1", "22,1", "23,2", "45,2", "46,3", "64,3"})
    void aHopperUsesTheExactStackThreshold(int count, int signal) {
        if (count > 0) contents[0] = stack(count, 64);
        close();
        verify(player).sendActionBar(Component.text("Comparator · " + signal + "/15 · Slots " + (count == 0 ? 0 : 1)
                + "/5", NamedTextColor.RED));
        verify(top).getContents();
        verify(top, never()).setContents(any());
        verify(player, never()).sendMessage(any(Component.class));
    }

    @Test
    void customInventoryLimitsAndIndividualStackSizesBothMatter() {
        when(top.getMaxStackSize()).thenReturn(32);
        contents[0] = stack(32, 64);
        contents[1] = stack(16, 16);
        contents[2] = stack(1, 1);
        contents[3] = stack(32, 99);
        contents[4] = stack(8, 16);
        assertEquals(Component.text("Comparator · 13/15 · Slots 5/5", NamedTextColor.RED), ContainerSignal.fullness(top, null));
        contents[4] = stack(16, 16);
        assertEquals(Component.text("Comparator · 15/15 · Slots 5/5", NamedTextColor.RED), ContainerSignal.fullness(top, null));
        components.when(() -> ItemComponents.hidesName(contents[3])).thenReturn(true);
        assertNull(ContainerSignal.fullness(top, null));
        when(top.getMaxStackSize()).thenReturn(0);
        assertNull(ContainerSignal.fullness(top, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"closedByServer", "wrongTool", "hiddenTool", "spectator", "hidden", "unsent", "far",
            "locked", "loot", "virtual", "unsupported", "unplaced"})
    void skipsUnrelatedOrProtectedMenusBeforeLookingAtSlots(String reason) {
        switch (reason) {
            case "wrongTool" -> when(comparator.getType()).thenReturn(Material.REPEATER);
            case "hiddenTool" -> components.when(() -> ItemComponents.hidesName(comparator)).thenReturn(true);
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "unsent" -> when(player.isChunkSent(0L)).thenReturn(false);
            case "far" -> when(player.getEyeLocation()).thenReturn(new Location(world, -1, 65, 1));
            case "locked" -> when(holder.isLocked()).thenReturn(true);
            case "loot" -> when(holder.getLootTable()).thenReturn(mock(LootTable.class));
            case "virtual" -> when(holder.getInventory()).thenReturn(mock(Inventory.class));
            case "unsupported" -> when(block.getType()).thenReturn(Material.ENDER_CHEST);
            case "unplaced" -> when(holder.isPlaced()).thenReturn(false);
        }
        if (reason.equals("closedByServer")) listener.onClose(new InventoryCloseEvent(view, InventoryCloseEvent.Reason.OPEN_NEW));
        else close();
        verify(top, never()).getContents();
        verify(top, never()).getItem(anyInt());
        verify(player, never()).sendActionBar(any(Component.class));
    }

    @Test
    void aSorterNeedsOneMatchingItemButRenamedFillersDoNotMerge() {
        var sample = stack(1, 64);
        when(player.getInventory().getItemInMainHand()).thenReturn(sample);
        contents[0] = stack(41, 64);
        for (int i = 1; i < 5; i++) contents[i] = stack(1, 64);
        when(sample.isSimilar(contents[0])).thenReturn(true, false);
        close();
        var current = Component.text("Comparator · 2/15 · Slots 5/5", NamedTextColor.RED);
        verify(player).sendActionBar(current.append(Component.text(" · Add 1 → 3/15", NamedTextColor.GREEN)));
        close();
        verify(player).sendActionBar(current.append(Component.text(" · No rise", NamedTextColor.GRAY)));
        verify(top, times(2)).getContents();
        verify(contents[0], never()).setAmount(anyInt());
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void aSingleUnstackableCanJumpSeveralLevelsAndSmallSamplesCanNeedMoreThanOneStack() {
        assertEquals(Component.text("Comparator · 0/15 · Slots 0/5", NamedTextColor.RED)
                        .append(Component.text(" · Add 1 → 3/15", NamedTextColor.GREEN)),
                ContainerSignal.fullness(top, stack(1, 1)));
        when(top.getSize()).thenReturn(54);
        var box = new ItemStack[54];
        box[53] = stack(1, 64);
        when(top.getContents()).thenReturn(box);
        assertEquals(Component.text("Comparator · 1/15 · Slots 1/54", NamedTextColor.RED)
                        .append(Component.text(" · Add 246 → 2/15", NamedTextColor.YELLOW)),
                ContainerSignal.fullness(top, stack(64, 64)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"furnace", "brew", "nested", "hidden"})
    void avoidsEstimatingRestrictedSlotsAndConcealedSamples(String reason) {
        var sample = stack(1, 64);
        when(player.getInventory().getItemInMainHand()).thenReturn(sample);
        switch (reason) {
            case "furnace" -> when(block.getType()).thenReturn(Material.BLAST_FURNACE);
            case "brew" -> when(block.getType()).thenReturn(Material.BREWING_STAND);
            case "nested" -> {
                when(block.getType()).thenReturn(Material.SHULKER_BOX);
                when(sample.getType()).thenReturn(Material.BLUE_SHULKER_BOX);
            }
            case "hidden" -> components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        }
        close();
        verify(player).sendActionBar(Component.text("Comparator · 0/15 · Slots 0/5", NamedTextColor.RED));
        verify(sample, never()).getMaxStackSize();
    }

    @Test
    void aCrafterCountsOccupiedAndDisabledCellsOnceAndIgnoresTheRecipeResult() {
        when(block.getType()).thenReturn(Material.CRAFTER);
        var crafter = mock(Crafter.class);
        when(top.getHolder(false)).thenReturn(crafter);
        when(crafter.getInventory()).thenReturn(top);
        when(crafter.isPlaced()).thenReturn(true);
        when(crafter.isSlotDisabled(0)).thenReturn(true);
        when(crafter.isSlotDisabled(1)).thenReturn(true);
        when(top.getSize()).thenReturn(10);
        var full = stack(64, 64);
        var single = stack(1, 64);
        when(top.getItem(1)).thenReturn(full);
        when(top.getItem(8)).thenReturn(single);
        close();
        verify(player).sendActionBar(Component.text("Comparator · 3/15 · 2 occupied · 1 disabled", NamedTextColor.RED));
        components.when(() -> ItemComponents.hidesName(single)).thenReturn(true);
        close();
        verify(top, never()).getItem(9);
        verify(top, never()).getContents();
        verify(player).sendActionBar(any(Component.class));
        verify(crafter, never()).setSlotDisabled(anyInt(), anyBoolean());
        when(crafter.isLocked()).thenReturn(true);
        close();
        verify(top, times(2)).getItem(0);
    }

    @Test
    void bothHalvesMustBeSentAndPublicBeforeCountingADoubleChest() {
        var both = mock(DoubleChestInventory.class);
        var pair = mock(DoubleChest.class);
        var right = mock(Inventory.class);
        var leftChest = mock(Chest.class);
        var rightChest = mock(Chest.class);
        when(block.getType()).thenReturn(Material.TRAPPED_CHEST);
        when(view.getTopInventory()).thenReturn(both);
        when(both.getLeftSide()).thenReturn(top);
        when(both.getRightSide()).thenReturn(right);
        when(right.getLocation()).thenReturn(new Location(world, 16, 64, 2));
        when(world.isChunkLoaded(1, 0)).thenReturn(true);
        when(both.getHolder(false)).thenReturn(pair);
        when(pair.getInventory()).thenReturn(both);
        when(pair.getLeftSide(false)).thenReturn(leftChest);
        when(pair.getRightSide(false)).thenReturn(rightChest);
        when(leftChest.isPlaced()).thenReturn(true);
        when(rightChest.isPlaced()).thenReturn(true);
        when(rightChest.isLocked()).thenReturn(true, false);
        when(both.getSize()).thenReturn(54);
        when(both.getMaxStackSize()).thenReturn(64);
        var slots = new ItemStack[54];
        slots[53] = stack(1, 1);
        when(both.getContents()).thenReturn(slots);
        close();
        verify(both, never()).getHolder(false);
        when(player.isChunkSent(1L)).thenReturn(true);
        close();
        verify(both, never()).getContents();
        close();
        verify(both).getContents();
        verify(player).sendActionBar(Component.text("Comparator · 1/15 · Slots 1/54", NamedTextColor.RED));
    }
}
