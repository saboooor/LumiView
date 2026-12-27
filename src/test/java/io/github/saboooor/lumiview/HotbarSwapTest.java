package io.github.saboooor.lumiview;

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
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class HotbarSwapTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final InventoryClickEvent event = mock(InventoryClickEvent.class);
    private final Player player = mock(Player.class);
    private final Barrel barrel = mock(Barrel.class);
    private final Inventory top = mock(Inventory.class);
    private final World world = mock(World.class);
    private final UUID worldId = UUID.randomUUID();
    private final Location base = new Location(world, 3, 64, 5);
    private final Location center = base.clone().add(.5, 1, .5);
    private final Location hand = new Location(world, 5, 65.1, 5);
    private final ItemStack before = mock(ItemStack.class);
    private final ItemStack after = mock(ItemStack.class);
    private ActivityLabels labels;

    @BeforeEach
    void setUp() {
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        labels = spy(new ActivityLabels(plugin, mock(PacketHolograms.Sender.class)));
        doNothing().when(labels).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
        when(world.getUID()).thenReturn(worldId);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isOnline()).thenReturn(true);
        when(player.getLocation()).thenAnswer(call -> new Location(world, 5, 64, 5));
        InventoryView view = mock(InventoryView.class);
        when(event.getView()).thenReturn(view);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(top);
        when(top.getLocation()).thenReturn(base);
        when(top.getSize()).thenReturn(27);
        when(top.getHolder(false)).thenReturn(barrel);
        when(barrel.isPlaced()).thenReturn(true);
        when(barrel.getInventory()).thenReturn(top);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getClickedInventory()).thenReturn(top);
        when(event.getAction()).thenReturn(InventoryAction.HOTBAR_SWAP);
        when(event.getSlot()).thenReturn(3);
        when(event.getCurrentItem()).thenReturn(before);
        when(before.clone()).thenReturn(before);
    }

    private Runnable schedule(MockedStatic<Bukkit> bukkit) {
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
        labels.onInventoryClick(event);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
        return task.getValue();
    }

    @ParameterizedTest
    @CsvSource({"NUMBER_KEY,true,true", "SWAP_OFFHAND,true,true", "SWAP_OFFHAND,false,true", "NUMBER_KEY,true,false"})
    void usesOnlyTheChangedContainerSlot(ClickType click, boolean outgoing, boolean incoming) {
        when(event.getClick()).thenReturn(click);
        if (!outgoing) when(event.getCurrentItem()).thenReturn(null);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(top.getItem(3)).thenReturn(incoming ? after : null);
            task.run();
            verify(labels, times(outgoing ? 1 : 0)).animateItem(base, center, hand, before, .26f, 6);
            verify(labels, times(incoming ? 1 : 0)).animateItem(base, hand, center, after, .26f, 6);
            verify(player, never()).getInventory();
        }
    }

    @Test
    void rejectedSwapsStayQuietAndStackChangesMoveInOneDirection() {
        when(top.getItem(3)).thenReturn(after);
        when(before.isSimilar(after)).thenReturn(true);
        when(before.getAmount()).thenReturn(4);
        when(after.getAmount()).thenReturn(4);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            task.run();
            verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
            when(after.getAmount()).thenReturn(9);
            task.run();
            verify(labels).animateItem(base, hand, center, after, .26f, 6);
            verify(labels, never()).animateItem(base, center, hand, before, .26f, 6);
        }
    }

    @Test
    void ignoresPersonalLockedAndBottomSlotsBeforeReadingItems() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            when(top.getHolder(false)).thenReturn(player);
            labels.onInventoryClick(event);
            when(top.getHolder(false)).thenReturn(barrel);
            when(barrel.isLocked()).thenReturn(true);
            labels.onInventoryClick(event);
            when(event.getClickedInventory()).thenReturn(mock(Inventory.class));
            labels.onInventoryClick(event);
            verify(event, never()).getCurrentItem();
            verifyNoInteractions(scheduler);
        }
    }

    @Test
    void skipsASeparateMenuWithTheSameHolderAndAnUnplacedSnapshot() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            when(barrel.getInventory()).thenReturn(mock(Inventory.class));
            labels.onInventoryClick(event);
            when(barrel.getInventory()).thenReturn(top);
            when(barrel.isPlaced()).thenReturn(false);
            labels.onInventoryClick(event);
            verify(event, never()).getCurrentItem();
            verifyNoInteractions(scheduler);
        }
    }

    @Test
    void skipsClosedMenusAndAProtectedSecondHalfBeforeReadingTheSlotAgain() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            var view = player.getOpenInventory();
            when(view.getTopInventory()).thenReturn(mock(Inventory.class), top);
            task.run();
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
            task.run();
            verify(top, never()).getItem(anyInt());
        }
    }

    @Test
    void rechecksWorldRangeAndProtectionBeforeReadingTheResult() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(world.isChunkLoaded(0, 0)).thenReturn(false, true);
            task.run();
            when(player.getLocation()).thenReturn(new Location(world, 120, 64, 5), new Location(world, 5, 64, 5));
            task.run();
            when(barrel.isLocked()).thenReturn(true);
            task.run();
            verify(top, never()).getItem(anyInt());
            verify(labels, never()).animateItem(any(), any(), any(), any(), anyFloat(), anyInt());
        }
    }
}
