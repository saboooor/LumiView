package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.Map;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InventoryDragAnimationTest {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final InventoryDragEvent drag = mock(InventoryDragEvent.class);
    private final Inventory top = mock(Inventory.class);
    private final Barrel barrel = mock(Barrel.class);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Location base = new Location(world, 16, 66, -1);
    private final ItemStack item = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        doCallRealMethod().when(labels).onInventoryDrag(any());
        InventoryView view = mock(InventoryView.class);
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
    }

    @Test
    void playsOneIncomingAnimationEvenWhenSeveralSlotsAndBothInventoriesChange() {
        ItemStack personal = mock(ItemStack.class);
        when(drag.getNewItems()).thenReturn(Map.of(27, personal, 0, item, 26, item, 12, item));
        labels.onInventoryDrag(drag);
        verify(labels).animateItem(base, new Location(world, 16, 67.1, 1),
                base.clone().add(.5, 1, .5), item, .26f, 6);
        verify(labels).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
        verifyNoInteractions(personal);
        verify(drag, never()).getOldCursor();
        verify(drag, never()).setCancelled(anyBoolean());
    }

    @Test
    void ignoresBottomInventoryOutsideAndEmptySlotsBeforeLookingUpTheBlock() {
        var empty = mock(ItemStack.class);
        when(empty.isEmpty()).thenReturn(true);
        when(drag.getNewItems()).thenReturn(Map.of(-1, item, 27, item, 29, item, 10, empty));
        labels.onInventoryDrag(drag);
        verify(top, never()).getLocation();
        verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
    }

    @Test
    void neverBroadcastsPersonalLockedOrUnclaimedLootInventories() {
        when(top.getHolder(false)).thenReturn(player, barrel);
        when(barrel.isLocked()).thenReturn(true, false);
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        for (int i = 0; i < 3; i++) labels.onInventoryDrag(drag);
        verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
    }

    @Test
    void rejectsUnplacedHoldersAndMenusUsingAnotherInventory() {
        when(barrel.isPlaced()).thenReturn(false);
        labels.onInventoryDrag(drag);
        when(barrel.isPlaced()).thenReturn(true);
        when(barrel.getInventory()).thenReturn(mock(Inventory.class));
        labels.onInventoryDrag(drag);
        verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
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
                org.bukkit.block.data.type.Chest.Type.LEFT);
        labels.onInventoryDrag(drag);
        verify(labels).animateItem(any(), any(), any(), same(item), anyFloat(), anyInt());
        labels.onInventoryDrag(drag);
        verify(labels).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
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
        verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());

        when(right.isLocked()).thenReturn(false);
        when(left.getInventory()).thenReturn(top);
        labels.onInventoryDrag(drag);
        verify(labels).animateItem(base, new Location(world, 16, 67.1, 1),
                base.clone().add(.5, 1, .5), item, .26f, 6);
    }

    @Test
    void ignoresUnloadedRemoteAndCrossWorldDestinations() {
        when(world.isChunkLoaded(1, -1)).thenReturn(false, true);
        World other = mock(World.class);
        when(player.getLocation()).thenReturn(new Location(world, 35, 66, 1))
                .thenAnswer(call -> new Location(other, 16, 66, 1));
        for (int i = 0; i < 3; i++) labels.onInventoryDrag(drag);
        verify(top, never()).getHolder(false);
        verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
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
