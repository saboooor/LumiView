package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class DropReplacementTest {
    @Test
    void reloadingADropBeforeCleanupReplacesItsVehicleAndIgnoresLateUnload() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(40, 41);
        var labels = new DroppedItemLabels(sender);
        var world = mock(World.class);
        var location = new Location(world, 7, 66, 9);
        var viewer = mock(Player.class);
        UUID viewerId = UUID.randomUUID(), itemId = UUID.randomUUID();
        when(viewer.getUniqueId()).thenReturn(viewerId);
        when(viewer.getLocation()).thenReturn(location);
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getPlayers()).thenReturn(List.of(viewer));

        Item old = mock(Item.class), replacement = mock(Item.class);
        when(old.getEntityId()).thenReturn(12);
        when(replacement.getEntityId()).thenReturn(13);
        for (Item drop : List.of(old, replacement)) {
            var stack = mock(ItemStack.class);
            when(stack.clone()).thenReturn(stack);
            when(stack.isSimilar(stack)).thenReturn(true);
            when(stack.effectiveName()).thenReturn(Component.text("Apple"));
            when(drop.getUniqueId()).thenReturn(itemId);
            when(drop.getItemStack()).thenReturn(stack);
            when(drop.getLocation()).thenReturn(location);
            when(drop.isValid()).thenReturn(true);
            when(drop.isEmpty()).thenReturn(true);
            when(drop.getTrackedBy()).thenReturn(Set.of(viewer));
            when(viewer.canSee(drop)).thenReturn(true);
        }
        var load = mock(EntitiesLoadEvent.class);
        var unload = mock(EntitiesUnloadEvent.class);
        when(load.getEntities()).thenReturn(List.of(replacement));
        when(unload.getEntities()).thenReturn(List.of(old)).thenReturn(List.of(replacement));
        try (var bukkit = mockStatic(Bukkit.class); var components = mockStatic(ItemComponents.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            labels.track(old);
            labels.refresh();
            verify(sender).mount(viewer, 12, 40);
            components.verify(() -> ItemComponents.hidesName(any(ItemStack.class)));
            when(old.isValid()).thenReturn(false);
            labels.load(load);
            labels.refresh();
            verify(sender).destroy(viewer, 40);
            verify(sender).mount(viewer, 13, 41);

            clearInvocations(sender);
            labels.load(load);
            labels.unload(unload);
            labels.refresh();
            verifyNoInteractions(sender);
            labels.unload(unload);
            verify(sender).destroy(viewer, 41);
        }
    }
}
