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

class StationTransitionTest {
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
