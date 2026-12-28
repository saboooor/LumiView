package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class ContainerCollectionTest {
    private final World world = mock(World.class);
    private final UUID worldId = UUID.randomUUID();
    private final Inventory top = mock(Inventory.class);
    private final InventoryView view = mock(InventoryView.class);
    private final Player player = mock(Player.class);
    private final Barrel barrel = mock(Barrel.class);
    private final ItemStack cursor = mock(ItemStack.class);
    private final ItemStack first = mock(ItemStack.class);
    private final ItemStack second = mock(ItemStack.class);
    private final ItemStack sample = mock(ItemStack.class);
    private final Location base = new Location(world, 4, 64, 4);

    @BeforeEach
    void setup() {
        when(world.getUID()).thenReturn(worldId);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.getLocation()).thenAnswer(i -> new Location(world, 5, 64, 4));
        when(player.isOnline()).thenReturn(true);
        when(player.getOpenInventory()).thenReturn(view);
        when(player.getItemOnCursor()).thenReturn(cursor);
        when(view.getTopInventory()).thenReturn(top);
        when(top.getLocation()).thenReturn(base);
        when(top.getHolder(false)).thenReturn(barrel);
        when(barrel.isPlaced()).thenReturn(true);
        when(barrel.getInventory()).thenReturn(top);
        when(cursor.getAmount()).thenReturn(4);
        when(cursor.getMaxStackSize()).thenReturn(64);
        when(first.getAmount()).thenReturn(8);
        when(second.getAmount()).thenReturn(3);
        when(cursor.isSimilar(first)).thenReturn(true);
        when(cursor.isSimilar(second)).thenReturn(true);
        when(first.clone()).thenReturn(sample);
        when(sample.isSimilar(cursor)).thenReturn(true);
        when(sample.isSimilar(first)).thenReturn(true);
        when(sample.isSimilar(second)).thenReturn(true);
        when(top.getStorageContents()).thenReturn(new ItemStack[]{first, null, second});
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void oneAnimationUsesOnlyTheAmountRemovedFromStorage(boolean inTop) {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        ActivityLabels labels = spy(new ActivityLabels(plugin, mock(PacketHolograms.Sender.class)));
        doNothing().when(labels).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        InventoryClickEvent event = mock(InventoryClickEvent.class);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getAction()).thenReturn(InventoryAction.COLLECT_TO_CURSOR);
        when(event.getView()).thenReturn(view);
        when(event.getCursor()).thenReturn(cursor);
        Inventory bottom = mock(Inventory.class);
        when(event.getClickedInventory()).thenReturn(inTop ? top : bottom);
        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            labels.onInventoryClick(event);
            verify(top).getHolder(false);
            var task = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTask(same(plugin), task.capture());
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
            // Six from the barrel, plus ten from the player's own inventory.
            when(cursor.getAmount()).thenReturn(20);
            when(first.getAmount()).thenReturn(5);
            when(top.getStorageContents()).thenReturn(new ItemStack[]{first, null, null});
            task.getValue().run();
            verify(sample).setAmount(6);
            verify(labels).animateItem(player, base, base.clone().add(.5, 1, .5), new Location(world, 5, 65.1, 4),
                    sample, ActivityLabels.ANIMATION_SCALE, ActivityLabels.ANIMATION_TICKS);
            verify(cursor, never()).clone();
            verify(first, never()).setAmount(anyInt());
            verifyNoInteractions(bottom);
        }
    }

    @Test
    void rejectsUnchangedOrUnrelatedMutationsAndClosedMenus() {
        var collection = ContainerCollection.capture(top, cursor);
        assertNotNull(collection);
        when(cursor.getAmount()).thenReturn(5);
        assertNull(collection.collectedBy(player));
        when(top.getStorageContents()).thenReturn(new ItemStack[0]);
        assertNull(collection.collectedBy(player));
        when(cursor.getAmount()).thenReturn(15);
        when(sample.isSimilar(cursor)).thenReturn(false, true);
        assertNull(collection.collectedBy(player));
        when(barrel.isLocked()).thenReturn(true, false);
        assertNull(collection.collectedBy(player));
        Inventory other = mock(Inventory.class);
        when(view.getTopInventory()).thenReturn(other);
        assertNull(collection.collectedBy(player));
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void checksBothChestHalvesAndRejectsASeparateMenuWithTheSameHolder() {
        DoubleChest pair = mock(DoubleChest.class);
        Chest left = mock(Chest.class), right = mock(Chest.class);
        when(top.getHolder(false)).thenReturn(pair);
        when(pair.getLeftSide(false)).thenReturn(left);
        when(pair.getRightSide(false)).thenReturn(right);
        when(left.isPlaced()).thenReturn(true);
        when(right.isPlaced()).thenReturn(true);
        when(right.isLocked()).thenReturn(true, false);
        when(pair.getInventory()).thenReturn(top);
        assertNull(ContainerCollection.capture(top, cursor));
        LootTable loot = mock(LootTable.class);
        when(left.getLootTable()).thenReturn(loot).thenReturn(null);
        assertNull(ContainerCollection.capture(top, cursor));
        when(pair.getInventory()).thenReturn(mock(Inventory.class), top);
        assertNull(ContainerCollection.capture(top, cursor));
        verify(top, never()).getStorageContents();
        assertNotNull(ContainerCollection.capture(top, cursor));
    }

    @Test
    void skipsPersonalLockedAndPendingLootInventoriesAndFullCursors() {
        when(top.getHolder(false)).thenReturn(player, barrel);
        assertNull(ContainerCollection.capture(top, cursor));
        when(barrel.isLocked()).thenReturn(true, false);
        assertNull(ContainerCollection.capture(top, cursor));
        when(barrel.getLootTable()).thenReturn(mock(LootTable.class));
        assertNull(ContainerCollection.capture(top, cursor));
        when(cursor.getAmount()).thenReturn(64);
        assertNull(ContainerCollection.capture(top, cursor));
        verify(top, never()).getStorageContents();
    }
}
