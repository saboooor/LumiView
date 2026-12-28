package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Container;
import org.bukkit.block.Crafter;
import org.bukkit.block.Dispenser;
import org.bukkit.block.Dropper;
import org.bukkit.block.Hopper;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class StationTransitionTest {
    private final World otherWorld = mock(World.class);

    enum VisibilityLoss { TOO_FAR, DIFFERENT_WORLD, UNSENT_CHUNK, HIDDEN, PRIVATE }

    @AfterEach
    void reset() { HologramGroup.clear(); }

    @Test
    void concurrentGridsShowEachOwnerTheirOwnItemsAndShareAgainWhenOnlyOneRemains() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(20, 21, 22, 23, 24);
        var labels = spy(new WorkstationLabels(sender));
        var world = mock(World.class);
        var table = new Location(world, 4, 64, 6);
        var players = List.of(mock(Player.class), mock(Player.class), mock(Player.class), mock(Player.class));
        when(world.getPlayers()).thenReturn(players);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(players);
            for (Player viewer : players) {
                UUID id = UUID.randomUUID();
                when(viewer.getUniqueId()).thenReturn(id);
                when(viewer.getEyeLocation()).thenReturn(table);
                when(viewer.isChunkSent(anyLong())).thenReturn(true);
                when(viewer.canSee(any(Player.class))).thenReturn(true);
                bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            }
            ItemStack one = grid(labels, players.get(0), table);
            labels.refresh();
            verify(sender).spawnItem(same(players.get(3)), eq(20), any(), any(), same(one), anyFloat(), any());
            clearInvocations(sender);
            ItemStack two = grid(labels, players.get(1), table.clone().add(.5, 0, .5));
            ItemStack three = grid(labels, players.get(2), table.clone().setDirection(new Vector(1, 0, 0)));
            labels.refresh();
            for (Player viewer : players) verify(sender).destroy(viewer, 20);
            var items = List.of(one, two, three);
            for (int i = 0; i < items.size(); i++) {
                verify(sender).spawnItem(same(players.get(i)), anyInt(), any(), any(), same(items.get(i)), anyFloat(), any());
            }
            verify(sender, times(3)).spawnItem(any(), anyInt(), any(), any(), any(), anyFloat(), any());
            clearInvocations(sender);
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(players.reversed());
            labels.refresh();
            verifyNoInteractions(sender);
            when(players.get(0).getOpenInventory()).thenReturn(null);
            when(players.get(2).getOpenInventory()).thenReturn(null);
            labels.refresh();
            for (Player viewer : players) {
                verify(sender).spawnItem(same(viewer), eq(24), any(), any(), same(two), anyFloat(), any());
            }
        }
    }

    private static ItemStack grid(WorkstationLabels labels, Player player, Location location) {
        var view = mock(InventoryView.class);
        var inventory = mock(Inventory.class);
        var item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(inventory);
        when(inventory.getLocation()).thenReturn(location);
        doReturn("WORKBENCH").when(labels).menuType(inventory);
        when(inventory.getSize()).thenReturn(10);
        when(inventory.getItem(1)).thenReturn(item);
        return item;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void storageVehicleMustBeVisibleToEachViewerEvenWhenTheOpenerIsPublic(boolean boat) {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(15);
        var labels = spy(new WorkstationLabels(sender));
        var world = mock(World.class);
        var point = new Location(world, 3, 64, 6);
        var opener = mock(Player.class);
        var neighbor = mock(Player.class);
        var players = List.of(opener, neighbor);
        when(world.getPlayers()).thenReturn(players);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var item = grid(labels, opener, point);
        var top = opener.getOpenInventory().getTopInventory();
        var carrier = boat ? mock(ChestBoat.class) : mock(StorageMinecart.class);
        doReturn("CHEST").when(labels).menuType(top);
        when(top.getHolder(false)).thenReturn(carrier);
        when(carrier.getInventory()).thenReturn(top);
        when(carrier.isValid()).thenReturn(true);
        when(neighbor.canSee(opener)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(players);
            for (var viewer : players) {
                UUID id = UUID.randomUUID();
                when(viewer.getUniqueId()).thenReturn(id);
                when(viewer.getEyeLocation()).thenReturn(point);
                when(viewer.isChunkSent(anyLong())).thenReturn(true);
                when(viewer.canSee(carrier)).thenReturn(true);
                when(carrier.isTrackedBy(viewer)).thenReturn(true);
                bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            }
            labels.refresh();
            verify(sender, times(2)).spawnItem(any(), eq(15), any(), any(), same(item), anyFloat(), any());
            when(neighbor.canSee(carrier)).thenReturn(false);
            labels.refresh();
            verify(sender).destroy(neighbor, 15);
            verify(sender, never()).destroy(opener, 15);
            clearInvocations(top);
            when(carrier.isTrackedBy(opener)).thenReturn(false);
            labels.refresh();
            verify(sender).destroy(opener, 15);
            verify(top, never()).getItem(anyInt());
            when(carrier.isTrackedBy(opener)).thenReturn(true);
            when(carrier.isInvisible()).thenReturn(true, false);
            labels.refresh();
            when(carrier.getInventory()).thenReturn(mock(Inventory.class));
            labels.refresh();
            verify(top, never()).getItem(anyInt());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"HOPPER", "DROPPER", "DISPENSER", "CRAFTER"})
    void sharedStorageChecksOneLiveHolderPerRefreshAndStopsBeforeReadingALockedSlot(String type) {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(21, 22);
        var labels = spy(new WorkstationLabels(sender));
        var world = mock(World.class);
        var base = new Location(world, 4, 64, 6);
        var first = mock(Player.class);
        var second = mock(Player.class);
        var players = List.of(first, second);
        when(world.getPlayers()).thenReturn(players);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var item = grid(labels, first, base);
        var top = first.getOpenInventory().getTopInventory();
        var view = mock(InventoryView.class);
        when(second.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(top);
        doReturn(type).when(labels).menuType(top);
        Container block = switch (type) {
            case "CRAFTER" -> mock(Crafter.class);
            case "HOPPER" -> mock(Hopper.class);
            case "DISPENSER" -> mock(Dispenser.class);
            default -> mock(Dropper.class);
        };
        when(block.isPlaced()).thenReturn(true);
        when(block.getInventory()).thenReturn(top);
        when(top.getHolder(false)).thenReturn(block);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(players);
            for (Player player : players) {
                UUID id = UUID.randomUUID();
                when(player.getUniqueId()).thenReturn(id);
                when(player.getEyeLocation()).thenReturn(base);
                when(player.isChunkSent(anyLong())).thenReturn(true);
                bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            }
            labels.refresh();
            verify(top).getHolder(false);
            verify(block).getInventory();
            verify(top).getItem(1);
            verify(sender, times(2)).spawnItem(any(), eq(21), any(), any(), same(item), anyFloat(), any());
            clearInvocations(top, block, sender);
            when(block.isLocked()).thenReturn(true);
            labels.refresh();
            verify(top).getHolder(false);
            verify(top, never()).getItem(anyInt());
            verify(block, never()).getInventory();
            for (Player player : players) verify(sender).destroy(player, 21);
        }
    }

    @ParameterizedTest
    @EnumSource(VisibilityLoss.class)
    void remoteOrHiddenOpenersCannotExposeTheirContentsToNearbyPlayers(VisibilityLoss reason) {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(23);
        var labels = spy(new WorkstationLabels(sender));
        var world = mock(World.class);
        var base = new Location(world, 4, 64, 6);
        var opener = mock(Player.class);
        when(opener.getUniqueId()).thenReturn(UUID.randomUUID());
        var nearby = mock(Player.class);
        var viewerId = UUID.randomUUID();
        when(nearby.getUniqueId()).thenReturn(viewerId);
        when(nearby.getEyeLocation()).thenReturn(base);
        when(nearby.isChunkSent(anyLong())).thenReturn(true);
        when(nearby.canSee(opener)).thenReturn(true);
        when(world.getPlayers()).thenReturn(List.of(nearby));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(opener.getEyeLocation()).thenReturn(base);
        when(opener.isChunkSent(anyLong())).thenReturn(true);
        var menu = mock(InventoryView.class);
        var inventory = mock(Inventory.class);
        var item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(opener.getOpenInventory()).thenReturn(menu);
        when(menu.getTopInventory()).thenReturn(inventory);
        when(inventory.getLocation()).thenReturn(base);
        doReturn("WORKBENCH").when(labels).menuType(inventory);
        when(inventory.getSize()).thenReturn(10);
        when(inventory.getItem(1)).thenReturn(item);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(opener, nearby));
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(nearby);
            labels.refresh();
            verify(sender).spawnItem(same(nearby), eq(23), any(), any(), same(item), anyFloat(), any());
            clearInvocations(inventory);
            switch (reason) {
                case TOO_FAR -> when(opener.getEyeLocation()).thenReturn(base.clone().add(30, 0, 0));
                case DIFFERENT_WORLD -> when(opener.getEyeLocation()).thenReturn(new Location(otherWorld, 4, 64, 6));
                case UNSENT_CHUNK -> when(opener.isChunkSent(anyLong())).thenReturn(false);
                case HIDDEN -> when(nearby.canSee(opener)).thenReturn(false);
                case PRIVATE -> HologramGroup.setPrivateInventory(opener, true);
            }
            labels.refresh();
            labels.refresh();
            verify(sender).destroy(nearby, 23);
            verify(inventory, never()).getItem(anyInt());
            if (reason == VisibilityLoss.HIDDEN || reason == VisibilityLoss.PRIVATE) {
                // A second private grid at the same table must not authorize the hidden grid.
                var otherView = mock(InventoryView.class);
                var otherGrid = mock(Inventory.class);
                when(otherGrid.getLocation()).thenReturn(base);
                doReturn("WORKBENCH").when(labels).menuType(otherGrid);
                when(otherView.getTopInventory()).thenReturn(otherGrid);
                when(nearby.getOpenInventory()).thenReturn(otherView);
                labels.refresh();
                verify(inventory, never()).getItem(anyInt());

                // A genuinely shared inventory remains visible while another local player uses it.
                when(nearby.getOpenInventory()).thenReturn(menu);
                labels.refresh();
                verify(sender, times(2)).spawnItem(same(nearby), anyInt(), any(), any(), same(item), anyFloat(), any());
            }
        }
    }

    @Test
    void replacingAMenuBetweenRefreshesRemovesOldSlotsAndResetsTheTransform() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(40, 41, 42);
        var labels = spy(new WorkstationLabels(sender));
        var world = mock(World.class);
        var player = mock(Player.class);
        var location = new Location(world, 4, 64, 6);
        var id = UUID.randomUUID();
        when(world.getPlayers()).thenReturn(List.of(player));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getEyeLocation()).thenReturn(location);
        when(player.isChunkSent(anyLong())).thenReturn(true);

        var view = mock(InventoryView.class);
        var inventory = mock(Inventory.class);
        var item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(item)).thenReturn(true);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(inventory);
        when(inventory.getLocation()).thenReturn(location);
        // Paper initializes InventoryType through the live server's menu registry.
        doReturn("WORKBENCH", "BEACON").when(labels).menuType(inventory);
        when(inventory.getSize()).thenReturn(10);
        when(inventory.getItem(9)).thenReturn(item);
        when(inventory.getItem(0)).thenReturn(item);

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(player));
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            labels.refresh();
            labels.refresh();

            verify(sender).destroy(player, 40, 41);
            verify(sender).spawnItem(same(player), eq(42), any(), eq(location.clone().add(.5, 1.12, .5)),
                    same(item), eq(.22f), eq(Display.Billboard.CENTER));
            clearInvocations(sender);
            labels.refresh();
            verifyNoInteractions(sender);
            labels.disable();
            verify(sender).destroy(player, 42);
        }
    }
}
