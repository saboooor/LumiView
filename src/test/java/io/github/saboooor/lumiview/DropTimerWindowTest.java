package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class DropTimerWindowTest {
    private final MockedStatic<ItemComponents> components = mockStatic(ItemComponents.class);

    @AfterEach
    void closeRegistry() { components.close(); }

    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final World world = mock(World.class);
    private final Location location = new Location(world, 3, 64, 5);
    private final Item item = mock(Item.class);
    private final Player viewer = mock(Player.class);

    @BeforeEach
    void setUp() {
        when(sender.nextEntityId()).thenReturn(41, 42);
        when(item.getEntityId()).thenReturn(7);
        when(item.isEmpty()).thenReturn(true);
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
        track(labels);
        labels.refresh();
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
        track(labels);
        when(item.getTicksLived()).thenReturn(5399);
        labels.refresh();
        verify(sender).mount(viewer, 7, 41);
        when(item.getTicksLived()).thenReturn(5400);
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(42), any(), eq(location),
                eq(Component.text("0:30", NamedTextColor.GRAY)), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).mount(viewer, 7, 41, 42);
        when(item.getTicksLived()).thenReturn(0);
        labels.refresh();
        verify(sender).destroy(viewer, 42);
        verify(sender, times(2)).mount(viewer, 7, 41);
        verify(sender, times(2)).nextEntityId();
    }

    private void track(DroppedItemLabels labels) {
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(item.getUniqueId()).thenReturn(UUID.randomUUID());
        when(item.isValid()).thenReturn(true);
        when(item.getLocation()).thenReturn(location);
        labels.track(item);
    }

    @Test
    void hidesAnExistingDropAndRestoresItWithNewPassengerIds() {
        var labels = new DroppedItemLabels(sender);
        track(labels);
        when(sender.nextEntityId()).thenReturn(41, 42, 43, 44);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewer.getUniqueId())).thenReturn(viewer);
            labels.refresh();
            verify(sender).mount(viewer, 7, 41, 42);
            HologramGroup.DROPS.setHidden(viewer, true);
            labels.refresh();
            labels.refresh();
            verify(sender).destroy(viewer, 41, 42);
            verify(item).getItemStack();
            HologramGroup.DROPS.setHidden(viewer, false);
            labels.refresh();
            verify(sender).mount(viewer, 7, 43, 44);
        } finally {
            HologramGroup.clear();
        }
    }

    @Test
    void anEmptyStackClearsBothDisplaysAndStopsPollingTheDrop() {
        var labels = new DroppedItemLabels(sender);
        track(labels);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewer.getUniqueId())).thenReturn(viewer);
            labels.refresh();
            var empty = mock(ItemStack.class);
            when(empty.isEmpty()).thenReturn(true);
            when(item.getItemStack()).thenReturn(empty);
            labels.refresh();
            verify(sender).destroy(viewer, 41, 42);
            clearInvocations(item);
            labels.refresh();
            verifyNoInteractions(item);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void pausesForRealPassengersOrInvisibleDropsAndResumesWhenClear(boolean passenger) {
        var labels = new DroppedItemLabels(sender);
        track(labels);
        when(sender.nextEntityId()).thenReturn(41, 42, 43, 44);
        if (passenger) when(item.isEmpty()).thenReturn(false, true, false, false, true);
        else when(item.isInvisible()).thenReturn(true, false, true, true, false);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewer.getUniqueId())).thenReturn(viewer);
            labels.refresh();
            verifyNoInteractions(sender);
            verify(item, never()).getItemStack();
            labels.refresh();
            verify(sender).mount(viewer, 7, 41, 42);
            labels.refresh();
            labels.refresh();
            verify(sender).destroy(viewer, 41, 42);
            verify(sender).mount(any(), anyInt(), any(int[].class));
            verify(item).getItemStack();
            labels.refresh();
            verify(sender).mount(viewer, 7, 43, 44);
        }
    }

    @Test
    void aYoungerMergeResetsTheWindowAndAnOlderMergeCannotShortenIt() {
        var labels = new DroppedItemLabels(sender, 30);
        track(labels);
        when(sender.nextEntityId()).thenReturn(41, 42, 43);
        when(item.getTicksLived()).thenReturn(5980);
        labels.refresh();
        verify(sender).mount(viewer, 7, 41, 42);

        Item incoming = mock(Item.class);
        when(incoming.getUniqueId()).thenReturn(UUID.randomUUID());
        when(incoming.getTicksLived()).thenReturn(20);
        labels.merge(new ItemMergeEvent(incoming, item));
        labels.refresh();
        verify(sender).destroy(viewer, 42);
        verify(sender).mount(viewer, 7, 41);

        when(incoming.getTicksLived()).thenReturn(5900);
        labels.merge(new ItemMergeEvent(incoming, item));
        when(item.getTicksLived()).thenReturn(11359);
        labels.refresh();
        verify(sender, times(2)).nextEntityId();
        when(item.getTicksLived()).thenReturn(11360);
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(43), any(), eq(location),
                eq(Component.text("0:30", NamedTextColor.GRAY)), anyInt(), anyFloat(), anyFloat(), any());
        verify(item, never()).setTicksLived(anyInt());
    }

    @Test
    void cancelledDespawnRestartsTheTimerAndTheAdjustedAgeSurvivesAnotherMerge() {
        var labels = new DroppedItemLabels(sender);
        track(labels);
        Item source = mock(Item.class);
        when(source.getUniqueId()).thenReturn(UUID.randomUUID());
        when(source.getLocation()).thenReturn(location);
        when(source.getTicksLived()).thenReturn(6000);
        labels.track(source);
        var despawn = new ItemDespawnEvent(source, location);
        despawn.setCancelled(true);
        labels.despawn(despawn);
        when(source.getTicksLived()).thenReturn(6020);
        when(item.getTicksLived()).thenReturn(3000);
        labels.merge(new ItemMergeEvent(source, item));
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(42), any(), eq(location),
                eq(Component.text("4:59", NamedTextColor.GRAY)), anyInt(), anyFloat(), anyFloat(), any());

        when(item.getTicksLived()).thenReturn(8980);
        var retry = new ItemDespawnEvent(item, location);
        retry.setCancelled(true);
        labels.despawn(retry);
        labels.refresh();
        verify(sender).updateText(viewer, 42, Component.text("5:00", NamedTextColor.GRAY));
    }
}
