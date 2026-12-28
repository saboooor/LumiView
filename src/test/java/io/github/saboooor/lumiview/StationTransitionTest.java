package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class StationTransitionTest {
    private final World otherWorld = mock(World.class);

    enum VisibilityLoss { TOO_FAR, DIFFERENT_WORLD, UNSENT_CHUNK, HIDDEN }

    @ParameterizedTest
    @EnumSource(VisibilityLoss.class)
    void remoteOrHiddenOpenersCannotExposeTheirContentsToNearbyPlayers(VisibilityLoss reason) {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(23);
        var labels = spy(new WorkstationLabels(sender));
        var world = mock(World.class);
        var base = new Location(world, 4, 64, 6);
        var opener = mock(Player.class);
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
            }
            labels.refresh();
            labels.refresh();
            verify(sender).destroy(nearby, 23);
            verify(inventory, never()).getItem(anyInt());
            if (reason == VisibilityLoss.HIDDEN) {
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
