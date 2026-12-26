package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DropTimerWindowTest {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final World world = mock(World.class);
    private final Location location = new Location(world, 3, 64, 5);
    private final Item item = mock(Item.class);
    private final Player viewer = mock(Player.class);
    private final DroppedItemLabels.Tracked tracked = new DroppedItemLabels.Tracked(item);

    @BeforeEach
    void setUp() {
        when(sender.nextEntityId()).thenReturn(41, 42);
        when(item.getEntityId()).thenReturn(7);
        when(item.willAge()).thenReturn(true);
        ItemStack stack = mock(ItemStack.class);
        when(item.getItemStack()).thenReturn(stack);
        when(stack.clone()).thenReturn(stack);
        when(stack.isSimilar(stack)).thenReturn(true);
        when(stack.effectiveName()).thenReturn(Component.text("Apple"));
        when(stack.getAmount()).thenReturn(3);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.getLocation()).thenReturn(location);
        when(viewer.canSee(item)).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        when(world.getPlayers()).thenReturn(List.of(viewer));
        when(item.getTrackedBy()).thenReturn(Set.of(viewer));
    }

    @Test
    void zeroKeepsNamesAndCountsWithoutAllocatingOrReadingTimers() {
        var labels = new DroppedItemLabels(sender, 0);
        labels.update(tracked, location);
        verify(sender).spawnText(same(viewer), eq(41), any(), eq(location),
                eq(Component.text("Apple").append(Component.text(" × 3", NamedTextColor.GRAY))),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).mount(viewer, 7, 41);
        verify(sender).nextEntityId();
        verify(item, never()).getTicksLived();
    }

    @Test
    void mountsAtTheExactThresholdAndRemovesOnlyTheTimerAfterAnAgeReset() {
        var labels = new DroppedItemLabels(sender, 30);
        when(item.getTicksLived()).thenReturn(5399);
        labels.update(tracked, location);
        verify(sender).mount(viewer, 7, 41);
        when(item.getTicksLived()).thenReturn(5400);
        labels.update(tracked, location);
        verify(sender).spawnText(same(viewer), eq(42), any(), eq(location),
                eq(Component.text("0:30", NamedTextColor.GRAY)), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).mount(viewer, 7, 41, 42);
        when(item.getTicksLived()).thenReturn(0);
        labels.update(tracked, location);
        verify(sender).destroy(viewer, 42);
        verify(sender, times(2)).mount(viewer, 7, 41);
        verify(sender, times(2)).nextEntityId();
    }
}
