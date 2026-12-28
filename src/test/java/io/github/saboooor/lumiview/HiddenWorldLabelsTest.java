package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

class HiddenWorldLabelsTest {
    private static ItemStack hiddenItem() {
        ItemStack hidden = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        when(hidden.hasItemMeta()).thenReturn(true);
        when(hidden.getItemMeta()).thenReturn(meta);
        when(meta.isHideTooltip()).thenReturn(true);
        when(hidden.clone()).thenReturn(hidden);
        when(hidden.isSimilar(hidden)).thenReturn(true);
        return hidden;
    }

    @Test
    void hiddenDiscsAndBooksDoNotExposeNamesOrPageNumbers() {
        Location base = new Location(null, 0, 64, 0);
        ItemStack hidden = hiddenItem();
        Jukebox jukebox = mock(Jukebox.class);
        when(jukebox.isPlaying()).thenReturn(true);
        when(jukebox.getRecord()).thenReturn(hidden);
        assertNull(TileDisplayLabels.snapshot(jukebox, base));

        Lectern lectern = mock(Lectern.class);
        Inventory inventory = mock(Inventory.class);
        when(lectern.getInventory()).thenReturn(inventory);
        when(inventory.getItem(0)).thenReturn(hidden);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
            assertNull(TileDisplayLabels.snapshot(lectern, base));
            components.verify(() -> ItemComponents.writtenBook(hidden), never());
            components.verify(() -> ItemComponents.draft(hidden), never());
        }
        verify(lectern, never()).getPage();
        verify(hidden, never()).effectiveName();
    }

    @Test
    void hiddenDropsStayUnlabelledAndVisibilityCanChangeInBothDirections() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(10, 11, 12, 13);
        DroppedItemLabels labels = new DroppedItemLabels(sender);
        World world = mock(World.class);
        Location location = new Location(world, 2, 65, 2);
        Item drop = mock(Item.class);
        when(drop.getEntityId()).thenReturn(5);
        when(drop.isEmpty()).thenReturn(true);
        when(drop.willAge()).thenReturn(true);
        ItemStack visible = mock(ItemStack.class);
        when(visible.clone()).thenReturn(visible);
        when(visible.isSimilar(visible)).thenReturn(true);
        when(visible.effectiveName()).thenReturn(Component.text("Apple"));
        ItemStack hidden = hiddenItem();
        when(drop.getItemStack()).thenReturn(hidden, hidden, visible, hidden, hidden, visible);
        Player viewer = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.getLocation()).thenReturn(location);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        when(viewer.canSee(drop)).thenReturn(true);
        when(world.getPlayers()).thenReturn(List.of(viewer));
        when(drop.getTrackedBy()).thenReturn(Set.of(viewer));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(drop.isValid()).thenReturn(true);
        when(drop.getLocation()).thenReturn(location);
        when(drop.getUniqueId()).thenReturn(UUID.randomUUID());
        labels.track(drop);
        try (var bukkit = mockStatic(Bukkit.class); var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            labels.refresh();
            labels.refresh();
            verifyNoInteractions(sender);
            components.verify(() -> ItemComponents.hidesName(hidden));
            labels.refresh();
            verify(sender).mount(viewer, 5, 10, 11);
            labels.refresh();
            labels.refresh();
            verify(sender).destroy(viewer, 10, 11);
            components.verify(() -> ItemComponents.hidesName(hidden), times(2));
            verify(hidden, never()).getItemMeta();
            verify(hidden, never()).effectiveName();
            labels.refresh();
            verify(sender).mount(viewer, 5, 12, 13);
        }
    }
}
