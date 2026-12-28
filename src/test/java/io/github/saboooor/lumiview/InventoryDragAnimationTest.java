package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class InventoryDragAnimationTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private MockedStatic<Bukkit> bukkit;
    private ActivityLabels labels;
    private final InventoryDragEvent drag = mock(InventoryDragEvent.class);
    private final Inventory top = mock(Inventory.class);
    private final Barrel barrel = mock(Barrel.class);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Location base = new Location(world, 16, 66, -1);
    private final ItemStack item = mock(ItemStack.class);
    private final ItemStack stored = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        labels = spy(new ActivityLabels(plugin, mock(PacketHolograms.Sender.class)));
        doNothing().when(labels).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        InventoryView view = mock(InventoryView.class);
        when(player.getOpenInventory()).thenReturn(view);
        when(player.isOnline()).thenReturn(true);
        when(drag.getWhoClicked()).thenReturn(player);
        when(drag.getView()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(top);
        when(top.getSize()).thenReturn(27);
        when(top.getLocation()).thenReturn(base);
        when(top.getHolder(false)).thenReturn(barrel);
        when(barrel.isPlaced()).thenReturn(true);
        when(barrel.getInventory()).thenReturn(top);
        when(world.isChunkLoaded(1, -1)).thenReturn(true);
        when(player.getLocation()).thenAnswer(call -> new Location(world, 16, 66, 1));
        when(drag.getNewItems()).thenReturn(Map.of(1, item));
        when(item.getAmount()).thenReturn(4);
        when(item.getMaxStackSize()).thenReturn(64);
        when(item.isSimilar(item)).thenReturn(true);
        when(item.isSimilar(stored)).thenReturn(true);
        when(item.clone()).thenReturn(item);
        when(stored.getAmount()).thenReturn(4);
        when(stored.getMaxStackSize()).thenReturn(64);
        UUID id = UUID.randomUUID();
        when(world.getUID()).thenReturn(id);
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
    }

    @AfterEach
    void close() { bukkit.close(); }

    private Runnable schedule() {
        labels.onInventoryDrag(drag);
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        return task.getValue();
    }

    @Test
    void playsOneIncomingAnimationEvenWhenSeveralSlotsAndBothInventoriesChange() {
        ItemStack personal = mock(ItemStack.class);
        when(drag.getNewItems()).thenReturn(Map.of(27, personal, 0, item, 26, item, 12, item));
        ItemStack before = mock(ItemStack.class);
        when(top.getItem(0)).thenReturn(before);
        when(item.isSimilar(before)).thenReturn(true);
        when(before.getAmount()).thenReturn(2);
        Runnable task = schedule();
        ItemStack moved = mock(ItemStack.class);
        when(stored.asQuantity(10)).thenReturn(moved); // Two added to slot zero, four each to two other slots.
        for (int slot : new int[]{0, 12, 26}) when(top.getItem(slot)).thenReturn(stored);
        task.run();
        verify(labels).animateItem(player, base, new Location(world, 16, 67.1, 1),
                base.clone().add(.5, 1, .5), moved, .26f, 6);
        verify(labels).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        verifyNoInteractions(personal);
        verify(drag, never()).getOldCursor();
        verify(drag, never()).setCancelled(anyBoolean());
    }

    enum Change { REJECTED, COUNT, DIFFERENT, LOCKED, CLOSED, REMOTE, DIED }

    @ParameterizedTest
    @EnumSource(Change.class)
    void neverAnimatesUnconfirmedOrInaccessibleDeposits(Change change) {
        Runnable task = schedule();
        when(top.getItem(1)).thenReturn(stored);
        switch (change) {
            case REJECTED -> when(top.getItem(1)).thenReturn(null);
            case COUNT -> when(stored.getAmount()).thenReturn(3);
            case DIFFERENT -> when(item.isSimilar(stored)).thenReturn(false);
            case LOCKED -> when(barrel.isLocked()).thenReturn(true);
            case CLOSED -> when(player.getOpenInventory()).thenReturn(mock(InventoryView.class));
            case REMOTE -> when(player.getLocation()).thenReturn(new Location(world, 150, 64, 0));
            case DIED -> when(player.isDead()).thenReturn(true);
        }
        task.run();
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
    }

    @Test
    void limitsCreativeDragsToOneFullDisplayStack() {
        when(item.getAmount()).thenReturn(64);
        when(stored.getAmount()).thenReturn(64);
        when(drag.getNewItems()).thenReturn(Map.of(0, item, 1, item, 2, item));
        Runnable task = schedule();
        when(top.getItem(anyInt())).thenReturn(stored);
        task.run();
        verify(labels).animateItem(any(), any(), any(), any(), same(stored), anyFloat(), anyInt());
        verify(stored, never()).asQuantity(anyInt());
    }

    @Test
    void skipsUnchangedOrIncompatibleDestinationsBeforeScheduling() {
        when(top.getItem(1)).thenReturn(stored);
        labels.onInventoryDrag(drag);
        when(item.isSimilar(stored)).thenReturn(false);
        labels.onInventoryDrag(drag);
        when(drag.getNewItems()).thenReturn(Map.of(0, item, 1, stored));
        labels.onInventoryDrag(drag);
        verifyNoInteractions(scheduler);
    }

    @Test
    void ignoresBottomInventoryOutsideAndEmptySlotsBeforeLookingUpTheBlock() {
        var empty = mock(ItemStack.class);
        when(empty.isEmpty()).thenReturn(true);
        when(drag.getNewItems()).thenReturn(Map.of(-1, item, 27, item, 29, item, 10, empty));
        labels.onInventoryDrag(drag);
        verify(top, never()).getLocation();
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
    }

    @Test
    void neverBroadcastsPersonalLockedOrUnclaimedLootInventories() {
        when(top.getHolder(false)).thenReturn(player, barrel);
        when(barrel.isLocked()).thenReturn(true, false);
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        for (int i = 0; i < 3; i++) labels.onInventoryDrag(drag);
        verifyNoInteractions(scheduler);
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
    }

    @Test
    void rejectsUnplacedHoldersAndMenusUsingAnotherInventory() {
        when(barrel.isPlaced()).thenReturn(false);
        labels.onInventoryDrag(drag);
        when(barrel.isPlaced()).thenReturn(true);
        when(barrel.getInventory()).thenReturn(mock(Inventory.class));
        labels.onInventoryDrag(drag);
        verifyNoInteractions(scheduler);
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
    }

    @Test
    void checksSingleChestStorageWithoutResolvingAnAdjacentChest() {
        var chest = mock(Chest.class);
        var data = mock(org.bukkit.block.data.type.Chest.class);
        when(top.getHolder(false)).thenReturn(chest);
        when(chest.isPlaced()).thenReturn(true);
        when(chest.getBlockInventory()).thenReturn(top);
        when(chest.getBlockData()).thenReturn(data);
        when(data.getType()).thenReturn(org.bukkit.block.data.type.Chest.Type.SINGLE,
                org.bukkit.block.data.type.Chest.Type.SINGLE,
                org.bukkit.block.data.type.Chest.Type.LEFT);
        Runnable task = schedule();
        when(top.getItem(1)).thenReturn(stored);
        task.run();
        verify(labels).animateItem(any(), any(), any(), any(), same(stored), anyFloat(), anyInt());
        labels.onInventoryDrag(drag);
        verify(scheduler).runTask(same(plugin), any(Runnable.class));
        verify(labels).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        verify(chest, never()).getInventory();
    }

    @Test
    void checksBothHalvesEvenIfTheLeftChestNoLongerReportsThePair() {
        var pair = mock(DoubleChest.class);
        var left = mock(Chest.class);
        var right = mock(Chest.class);
        when(top.getHolder(false)).thenReturn(pair);
        when(pair.getInventory()).thenReturn(top);
        when(pair.getLeftSide(false)).thenReturn(left);
        when(pair.getRightSide(false)).thenReturn(right);
        when(left.isPlaced()).thenReturn(true);
        when(right.isPlaced()).thenReturn(true);
        when(left.getInventory()).thenReturn(mock(Inventory.class));
        when(right.isLocked()).thenReturn(true);
        labels.onInventoryDrag(drag);
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());

        when(right.isLocked()).thenReturn(false);
        when(left.getInventory()).thenReturn(top);
        Runnable task = schedule();
        when(top.getItem(1)).thenReturn(stored);
        task.run();
        verify(labels).animateItem(player, base, new Location(world, 16, 67.1, 1),
                base.clone().add(.5, 1, .5), stored, .26f, 6);
    }

    @Test
    void ignoresUnloadedRemoteAndCrossWorldDestinations() {
        when(world.isChunkLoaded(1, -1)).thenReturn(false, true);
        World other = mock(World.class);
        when(player.getLocation()).thenReturn(new Location(world, 35, 66, 1))
                .thenAnswer(call -> new Location(other, 16, 66, 1));
        for (int i = 0; i < 3; i++) labels.onInventoryDrag(drag);
        verify(top, never()).getHolder(false);
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
    }

    @Test
    void respectsInventoryAnimationsSetting() {
        var plugin = mock(LumiViewPlugin.class);
        var config = new YamlConfiguration();
        config.set("inventory-animations", false);
        when(plugin.getConfig()).thenReturn(config);
        var sender = mock(PacketHolograms.Sender.class);
        new ActivityLabels(plugin, sender).onInventoryDrag(drag);
        verifyNoInteractions(drag, sender);
    }
}
