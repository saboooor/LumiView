package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class InventoryShortcutTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final InventoryClickEvent event = mock(InventoryClickEvent.class);
    private final Player player = mock(Player.class);
    private final Barrel barrel = mock(Barrel.class);
    private final Inventory top = mock(Inventory.class);
    private final Inventory bottom = mock(Inventory.class);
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
        doNothing().when(labels).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        when(world.getUID()).thenReturn(worldId);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isOnline()).thenReturn(true);
        when(player.getLocation()).thenAnswer(call -> new Location(world, 5, 64, 5));
        InventoryView view = mock(InventoryView.class);
        when(event.getView()).thenReturn(view);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(top);
        when(view.getBottomInventory()).thenReturn(bottom);
        when(bottom.getSize()).thenReturn(36);
        when(bottom.getStorageContents()).thenReturn(new ItemStack[0]);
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
        verify(top).getHolder(false);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        return task.getValue();
    }

    @ParameterizedTest
    @EnumSource(value = InventoryAction.class, names = {"PICKUP_ALL", "MOVE_TO_OTHER_INVENTORY", "SWAP_WITH_CURSOR"})
    void aVehicleClickRechecksTheCarrierAndEachViewerBeforeAnimating(InventoryAction action) {
        var sender = mock(PacketHolograms.Sender.class);
        labels = spy(new ActivityLabels(plugin, sender));
        var boat = mock(ChestBoat.class);
        when(boat.isValid()).thenReturn(true);
        when(boat.getInventory()).thenReturn(top);
        when(top.getHolder(false)).thenReturn(boat);
        when(event.getAction()).thenReturn(action);
        when(event.getSlotType()).thenReturn(SlotType.CONTAINER);
        when(before.getAmount()).thenReturn(7);
        var observer = mock(Player.class);
        var viewers = List.of(player, observer);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(viewers);
        when(observer.canSee(player)).thenReturn(true);
        for (var viewer : viewers) {
            when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
            when(viewer.getEyeLocation()).thenReturn(base);
            when(viewer.isChunkSent(0L)).thenReturn(true);
            when(viewer.canSee(boat)).thenReturn(true);
            when(boat.isTrackedBy(viewer)).thenReturn(true);
        }
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(before.isSimilar(before)).thenReturn(true);
            when(bottom.getStorageContents()).thenReturn(new ItemStack[]{before});
            when(boat.isInvisible()).thenReturn(true, false);
            task.run();
            verifyNoInteractions(sender);
            when(top.getHolder(false)).thenReturn(barrel, boat);
            task.run();
            verifyNoInteractions(sender);
            when(observer.canSee(boat)).thenReturn(false);
            task.run();
            verify(sender).animateItem(same(player), anyInt(), any(), any(), any(), same(before), anyFloat(), anyInt());
            verify(sender, never()).animateItem(same(observer), anyInt(), any(), any(), any(), any(), anyFloat(), anyInt());
        }
    }

    @ParameterizedTest
    @EnumSource(value = InventoryAction.class, names = {"PICKUP_ALL", "PICKUP_ALL_INTO_BUNDLE"})
    void onlyAnEmptiedPublicSlotConfirmsAFullPickup(InventoryAction action) {
        when(event.getAction()).thenReturn(action);
        when(event.getSlotType()).thenReturn(SlotType.CONTAINER);
        when(before.getAmount()).thenReturn(19);
        when(before.isSimilar(before)).thenReturn(true);
        when(top.getItem(3)).thenReturn(before, after, after, null);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            task.run(); // No change.
            task.run(); // An unrelated replacement.
            when(before.isSimilar(after)).thenReturn(true);
            when(after.getAmount()).thenReturn(3);
            task.run(); // A partial change cannot confirm this full pickup.
            verify(before, never()).asQuantity(anyInt());
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
            task.run();
            verify(labels).animateItem(player, base, center, hand, before, .26f, 6);
            verify(event, never()).getCursor();
        }
    }

    @Test
    void lockingTheContainerAfterAFullPickupSuppressesTheAnimation() {
        when(event.getAction()).thenReturn(InventoryAction.PICKUP_ALL);
        when(event.getSlotType()).thenReturn(SlotType.CONTAINER);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(barrel.isLocked()).thenReturn(true);
            task.run();
            verify(top, never()).getItem(anyInt());
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        }
    }

    @Test
    void checksBothChestHalvesBeforeBroadcastingInventoryClicks() {
        var pair = mock(DoubleChest.class);
        var left = mock(Chest.class);
        var right = mock(Chest.class);
        when(event.getAction()).thenReturn(InventoryAction.PICKUP_ALL);
        when(event.getSlotType()).thenReturn(SlotType.CONTAINER);
        when(top.getHolder(false)).thenReturn(pair);
        when(pair.getInventory()).thenReturn(top);
        when(left.isPlaced()).thenReturn(true);
        when(right.isPlaced()).thenReturn(true);
        when(pair.getLeftSide(false)).thenReturn(left);
        try (var bukkit = mockStatic(Bukkit.class)) {
            labels.onInventoryClick(event);
            when(pair.getRightSide(false)).thenReturn(right);
            when(right.isLocked()).thenReturn(true);
            labels.onInventoryClick(event);
            when(right.isLocked()).thenReturn(false);
            when(left.getLootTable()).thenReturn(mock(LootTable.class));
            labels.onInventoryClick(event);
            verify(event, never()).getCurrentItem();
            clearInvocations(top);
            when(left.getLootTable()).thenReturn(null);
            schedule(bukkit).run();
            verify(labels).animateItem(player, base, center, hand, before, .26f, 6);
        }
    }

    @Test
    void disablingPrivacyBeforeTheDelayedSlotCheckNeverSharesAPrivateTransfer() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(top.getItem(3)).thenReturn(after);
        try (var bukkit = mockStatic(Bukkit.class)) {
            HologramGroup.setPrivateInventory(player, true);
            Runnable check = schedule(bukkit);
            HologramGroup.setPrivateInventory(player, false);
            check.run();
            verify(top, never()).getItem(3);
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        } finally {
            HologramGroup.setPrivateInventory(player, false);
        }
    }

    @ParameterizedTest
    @EnumSource(value = InventoryAction.class, names = {"PLACE_ALL", "PLACE_ONE", "PLACE_SOME", "PLACE_FROM_BUNDLE"})
    void anEmptySlotCanRejectTheCursorEvenWhenPaperReportsAPlacement(InventoryAction action) {
        when(event.getAction()).thenReturn(action);
        when(event.getCurrentItem()).thenReturn(null);
        var cursor = mock(ItemStack.class);
        when(event.getCursor()).thenReturn(cursor);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            task.run();
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
            when(top.getItem(3)).thenReturn(after);
            when(after.getAmount()).thenReturn(1);
            task.run();
            verify(labels).animateItem(player, base, hand, center, after, .26f, 6);
            verify(event, never()).getCursor();
            verifyNoInteractions(cursor);
        }
    }

    @ParameterizedTest
    @CsvSource({"PICKUP_HALF, 7, 3", "PICKUP_ONE, 65, 64", "PICKUP_SOME, 68, 64",
            "PICKUP_SOME_INTO_BUNDLE, 11, 7",
            "PLACE_ONE, 11, 12", "PLACE_SOME, 60, 64", "PLACE_ALL, 21, 35"})
    void partialClicksUseOnlyTheConfirmedChangeInTheTopSlot(InventoryAction action, int start, int end) {
        when(event.getAction()).thenReturn(action);
        when(before.getAmount()).thenReturn(start);
        when(after.getAmount()).thenReturn(end);
        when(before.isSimilar(after)).thenReturn(true);
        when(after.isSimilar(before)).thenReturn(true);
        ItemStack moved = mock(ItemStack.class);
        boolean incoming = end > start;
        when((incoming ? after : before).asQuantity(Math.abs(start - end))).thenReturn(moved);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(top.getItem(3)).thenReturn(after);
            task.run();
            verify(labels).animateItem(player, base, incoming ? hand : center, incoming ? center : hand, moved, .26f, 6);
            verify(labels).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
            verify(before, never()).setAmount(anyInt());
            verify(after, never()).setAmount(anyInt());
            verify(event, never()).getCursor();
        }
    }

    @ParameterizedTest
    @EnumSource(value = InventoryAction.class, names = {"PICKUP_SOME_INTO_BUNDLE", "PLACE_FROM_BUNDLE"})
    void bundleClicksIgnoreUnexpectedWholeRemovalsOrOccupiedDestinations(InventoryAction action) {
        when(event.getAction()).thenReturn(action);
        when(before.getAmount()).thenReturn(5);
        when(after.getAmount()).thenReturn(7);
        when(after.isSimilar(before)).thenReturn(true);
        when(after.asQuantity(2)).thenReturn(after);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(top.getItem(3)).thenReturn(null, after);
            task.run();
            task.run();
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
            verify(event, never()).getCursor();
        }
    }

    @ParameterizedTest
    @EnumSource(value = InventoryAction.class, names = {"PICKUP_ALL_INTO_BUNDLE", "PICKUP_SOME_INTO_BUNDLE", "PLACE_FROM_BUNDLE"})
    void bundleTransfersRequirePublicStorageAtClickAndOnConfirmation(InventoryAction action) {
        when(event.getAction()).thenReturn(action);
        when(top.getHolder(false)).thenReturn(null, barrel);
        try (var bukkit = mockStatic(Bukkit.class)) {
            labels.onInventoryClick(event);
            verify(event, never()).getCurrentItem();
            clearInvocations(top);
            Runnable task = schedule(bukkit);
            when(barrel.isLocked()).thenReturn(true);
            task.run();
            verify(top, never()).getItem(3);
            verify(event, never()).getCursor();
        }
    }

    @ParameterizedTest
    @EnumSource(value = InventoryAction.class, names = {"PLACE_ALL_INTO_BUNDLE", "PLACE_SOME_INTO_BUNDLE", "PICKUP_FROM_BUNDLE"})
    void neverLookInsideABundleInStorage(InventoryAction action) {
        when(event.getAction()).thenReturn(action);
        labels.onInventoryClick(event);
        verify(event, never()).getCurrentItem();
        verify(event, never()).getCursor();
        verify(top, never()).getItem(anyInt());
    }

    @Test
    void aPlacementCannotAnimateARemovalOrAnUnrelatedReplacement() {
        when(event.getAction()).thenReturn(InventoryAction.PLACE_ONE);
        when(before.getAmount()).thenReturn(5);
        when(after.getAmount()).thenReturn(6);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(top.getItem(3)).thenReturn(null, after);
            task.run();
            task.run();
            when(after.isSimilar(before)).thenReturn(true);
            when(after.getAmount()).thenReturn(3, 5, 9);
            task.run();
            task.run();
            task.run();
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        }
    }

    @Test
    void cursorSwapsUseTheTwoPublicStacksAndRecheckProtection() {
        when(event.getAction()).thenReturn(InventoryAction.SWAP_WITH_CURSOR);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(top.getItem(3)).thenReturn(after);
            when(barrel.isLocked()).thenReturn(true, false);
            task.run();
            verify(top, never()).getItem(anyInt());
            task.run();
            verify(labels).animateItem(player, base, center, hand, before, .26f, 6);
            verify(labels).animateItem(player, base, hand, center, after, .26f, 6);
            verify(event, never()).getCursor();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shiftClicksAnimateOnlyThePartThatCrossedTheInventoryBoundary(boolean fromTop) {
        Inventory source = fromTop ? top : bottom;
        when(event.getClickedInventory()).thenReturn(source);
        when(event.getAction()).thenReturn(InventoryAction.MOVE_TO_OTHER_INVENTORY);
        ItemStack offered = mock(ItemStack.class);
        when(offered.clone()).thenReturn(before);
        when(event.getCurrentItem()).thenReturn(offered);
        when(before.getAmount()).thenReturn(8);
        when(before.isSimilar(offered)).thenReturn(true);
        when(before.isSimilar(after)).thenReturn(true);
        when(offered.getAmount()).thenReturn(8);
        when(top.getStorageContents()).thenReturn(new ItemStack[]{offered});
        when(bottom.getStorageContents()).thenReturn(new ItemStack[]{offered});
        ItemStack publicCopy = mock(ItemStack.class);
        when(after.clone()).thenReturn(publicCopy);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(source.getItem(3)).thenReturn(offered);
            task.run(); // The other inventory was full.
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());

            when(offered.getAmount()).thenReturn(5);
            when(after.getAmount()).thenReturn(11);
            when(top.getStorageContents()).thenReturn(new ItemStack[]{fromTop ? offered : after});
            when(bottom.getStorageContents()).thenReturn(new ItemStack[]{fromTop ? after : offered});
            task.run();
            var moved = fromTop ? before : publicCopy;
            verify(moved).setAmount(3);
            verify(labels).animateItem(player, base, fromTop ? center : hand, fromTop ? hand : center, moved, .26f, 6);
            verify(offered, never()).setAmount(anyInt());
            verify(after, never()).setAmount(anyInt());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aShiftClickMustAlsoChangeThePlayersMatchingCount(boolean fromTop) {
        var sender = mock(PacketHolograms.Sender.class);
        labels = spy(new ActivityLabels(plugin, sender));
        var observer = mock(Player.class);
        when(world.getPlayersSeeingChunk(0, 0)).thenReturn(List.of(observer));
        when(observer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(observer.getEyeLocation()).thenReturn(base);
        when(observer.isChunkSent(0L)).thenReturn(true);
        when(observer.canSee(player)).thenReturn(true);
        Inventory source = fromTop ? top : bottom;
        when(event.getClickedInventory()).thenReturn(source);
        when(event.getAction()).thenReturn(InventoryAction.MOVE_TO_OTHER_INVENTORY);
        when(before.getAmount()).thenReturn(1);
        when(before.isSimilar(before)).thenReturn(true);
        when(before.isSimilar(after)).thenReturn(true);
        when(after.getAmount()).thenReturn(1);
        when(after.clone()).thenReturn(after);
        when(top.getStorageContents()).thenReturn(fromTop ? new ItemStack[]{before} : new ItemStack[0]);
        ItemStack[] carried = new ItemStack[36];
        if (!fromTop) carried[3] = before;
        when(bottom.getStorageContents()).thenReturn(carried);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            // A hopper took the last item, or another viewer deposited one while ours left the hotbar.
            when(top.getStorageContents()).thenReturn(fromTop ? new ItemStack[0] : new ItemStack[]{after});
            when(source.getItem(3)).thenReturn(null);
            if (!fromTop) {
                carried[3] = null;
                carried[9] = before;
            }
            task.run();
            verify(sender, never()).animateItem(same(observer), anyInt(), any(), any(), any(), any(), anyFloat(), anyInt());

            // The same slot changes with a genuine transfer should animate only the public stack.
            carried[9] = fromTop ? after : null;
            task.run();
            verify(sender).animateItem(same(observer), anyInt(), any(), eq(fromTop ? center : hand),
                    eq(fromTop ? hand : center), same(fromTop ? before : after), anyFloat(), anyInt());
        }
    }

    @Test
    void aRejectedShiftClickDoesNotRevealAStackWhenAnotherPlayerDepositsTheSameItem() {
        when(event.getClickedInventory()).thenReturn(bottom);
        when(event.getAction()).thenReturn(InventoryAction.MOVE_TO_OTHER_INVENTORY);
        when(before.getAmount()).thenReturn(4);
        when(before.isSimilar(before)).thenReturn(true);
        when(before.isSimilar(after)).thenReturn(true);
        when(bottom.getStorageContents()).thenReturn(new ItemStack[]{before});
        when(bottom.getItem(3)).thenReturn(before);
        when(after.getAmount()).thenReturn(3);
        when(top.getStorageContents()).thenReturn(new ItemStack[0]);
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule(bukkit);
            when(top.getStorageContents()).thenReturn(new ItemStack[]{after});
            task.run();
            // Moving all four items within the bottom inventory also leaves the slot empty.
            when(bottom.getItem(3)).thenReturn(null);
            task.run();
            when(bottom.getStorageContents()).thenReturn(new ItemStack[0]);
            task.run(); // Four left the player, but only three reached storage.
            when(after.getAmount()).thenReturn(4);
            when(barrel.isLocked()).thenReturn(true);
            task.run();
            when(barrel.isLocked()).thenReturn(false);
            when(player.getOpenInventory().getTopInventory()).thenReturn(mock(Inventory.class));
            task.run();
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        }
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
            verify(labels, times(outgoing ? 1 : 0)).animateItem(player, base, center, hand, before, .26f, 6);
            verify(labels, times(incoming ? 1 : 0)).animateItem(player, base, hand, center, after, .26f, 6);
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
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
            when(after.getAmount()).thenReturn(9);
            task.run();
            verify(labels).animateItem(player, base, hand, center, after, .26f, 6);
            verify(labels, never()).animateItem(player, base, center, hand, before, .26f, 6);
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
            verify(labels, never()).animateItem(any(), any(), any(), any(), any(), anyFloat(), anyInt());
        }
    }
}
