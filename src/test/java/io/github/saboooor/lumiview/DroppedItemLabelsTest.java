package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.text.Filtered;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class DroppedItemLabelsTest extends ItemComponentFixture {
    @Test
    void newViewersReuseTheFilteredLabelAndNeverSeeTheRawBookTitle() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(53);
        var labels = new DroppedItemLabels(sender);
        World world = mock(World.class);
        var point = new Location(world, 0, 64, 1);
        var stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(stack.isSimilar(stack)).thenReturn(true);
        var book = mock(WrittenBookContent.class);
        when(book.title()).thenReturn(Filtered.of("Hidden", "Public"));
        components.when(() -> ItemComponents.writtenBook(stack)).thenReturn(book);
        var tracked = new DroppedItemLabels.Tracked(mock(Item.class));
        var first = mock(Player.class);
        var second = mock(Player.class);
        UUID one = UUID.randomUUID(), two = UUID.randomUUID();
        labels.update(tracked, point, stack, Map.of(one, first));
        labels.update(tracked, point, stack, Map.of(one, first, two, second));
        for (var viewer : List.of(first, second)) {
            verify(sender).spawnText(same(viewer), eq(53), any(), eq(point), eq(Component.text("Public")),
                    anyInt(), anyFloat(), anyFloat(), any());
        }
        verify(book).title();
        verifyNoMoreInteractions(book);
        verify(stack, never()).effectiveName();
        verify(stack, never()).getItemMeta();
    }

    @Test
    void formatsSingleAndStackedItemNames() {
        ItemStack single = mock(ItemStack.class);
        when(single.effectiveName()).thenReturn(Component.text("Diamond"));
        when(single.getAmount()).thenReturn(1);
        assertEquals(Component.text("Diamond"), DroppedItemLabels.text(single));

        ItemStack stack = mock(ItemStack.class);
        when(stack.effectiveName()).thenReturn(Component.text("Diamond"));
        when(stack.getAmount()).thenReturn(5);
        assertEquals(Component.text("Diamond").append(Component.text(" × 5", NamedTextColor.GRAY)),
                DroppedItemLabels.text(stack));
    }

    @Test
    void formatsDespawnTimerAndOmitsUnlimitedLifetimeItems() {
        Item item = mock(Item.class);
        when(item.willAge()).thenReturn(true);
        when(item.isUnlimitedLifetime()).thenReturn(false);
        when(item.getTicksLived()).thenReturn(0);
        assertEquals(Component.text("5:00", NamedTextColor.GRAY), DroppedItemLabels.timerText(item));

        when(item.getTicksLived()).thenReturn(20 * 65);
        assertEquals(Component.text("3:55", NamedTextColor.GRAY), DroppedItemLabels.timerText(item));

        when(item.isUnlimitedLifetime()).thenReturn(true);
        assertNull(DroppedItemLabels.timerText(item));
    }

    @Test
    void reusesCountdownTextUntilTheNextSecondAcrossDrops() {
        Item first = mock(Item.class), second = mock(Item.class);
        when(first.willAge()).thenReturn(true);
        when(second.willAge()).thenReturn(true);
        when(first.getTicksLived()).thenReturn(0, 19, 20, 5980, 5999, 6000, 7000);
        when(second.getTicksLived()).thenReturn(1);
        Component start = DroppedItemLabels.timerText(first);
        assertSame(start, DroppedItemLabels.timerText(first));
        assertSame(start, DroppedItemLabels.timerText(second));
        assertEquals(Component.text("4:59", NamedTextColor.GRAY), DroppedItemLabels.timerText(first));
        Component last = DroppedItemLabels.timerText(first);
        assertEquals(Component.text("0:01", NamedTextColor.GRAY), last);
        assertSame(last, DroppedItemLabels.timerText(first));
        Component zero = DroppedItemLabels.timerText(first);
        assertEquals(Component.text("0:00", NamedTextColor.GRAY), zero);
        assertSame(zero, DroppedItemLabels.timerText(first));
    }

    @Test
    void handlesExtendedLifetimesWithoutGrowingTheStandardCountdownCache() {
        Item item = mock(Item.class);
        when(item.willAge()).thenReturn(true);
        when(item.getTicksLived()).thenReturn(-1, -1200, Integer.MIN_VALUE);
        assertEquals(Component.text("5:01", NamedTextColor.GRAY), DroppedItemLabels.timerText(item));
        assertEquals(Component.text("6:00", NamedTextColor.GRAY), DroppedItemLabels.timerText(item));
        assertEquals(Component.text("1789574:43", NamedTextColor.GRAY), DroppedItemLabels.timerText(item));
    }

    @Test
    void adjustsPassengersWhenAgingChangesWithoutRespawningName() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(41, 42, 43);
        var labels = new DroppedItemLabels(sender);
        World world = mock(World.class);
        Location location = new Location(world, 3, 64, 5);
        Item item = mock(Item.class);
        when(item.getEntityId()).thenReturn(7);
        ItemStack stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(stack.isSimilar(stack)).thenReturn(true);
        when(stack.effectiveName()).thenReturn(Component.text("Apple"));
        Player viewer = mock(Player.class);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        var tracked = new DroppedItemLabels.Tracked(item);
        var viewers = Map.of(viewer.getUniqueId(), viewer);

        labels.update(tracked, location, stack, viewers);
        verify(sender).mount(viewer, 7, 41);
        var stable = spy(tracked);
        for (int i = 0; i < 10; i++) labels.update(stable, location, stack, viewers);
        verify(stable, never()).entityIds();
        when(item.willAge()).thenReturn(true);
        labels.update(tracked, location, stack, viewers);
        verify(sender).mount(viewer, 7, 41, 42);
        when(item.isUnlimitedLifetime()).thenReturn(true);
        labels.update(tracked, location, stack, viewers);
        verify(sender).destroy(viewer, 42);
        verify(sender, times(2)).mount(viewer, 7, 41);
        when(item.isUnlimitedLifetime()).thenReturn(false);
        labels.update(tracked, location, stack, viewers);
        labels.update(tracked, location, stack, viewers);
        verify(sender).mount(viewer, 7, 41, 43);
        for (int id : new int[]{41, 42, 43}) {
            verify(sender).spawnText(same(viewer), eq(id), any(), eq(location), any(),
                    anyInt(), anyFloat(), anyFloat(), any());
        }
        verify(sender, never()).updateText(any(), anyInt(), any());
    }

    @Test
    void waitsForTheItemToBeTrackedAndCleansUpBeforeRemounting() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(31, 32);
        var labels = new DroppedItemLabels(sender);
        World world = mock(World.class);
        Location location = new Location(world, 3, 64, 5);
        Item item = mock(Item.class);
        when(item.getEntityId()).thenReturn(77);
        when(item.isEmpty()).thenReturn(true);
        when(item.willAge()).thenReturn(true);
        ItemStack stack = mock(ItemStack.class);
        when(stack.effectiveName()).thenReturn(Component.text("Apple"));
        when(stack.clone()).thenReturn(stack);
        when(stack.isSimilar(stack)).thenReturn(true);
        when(item.getItemStack()).thenReturn(stack);
        Player first = mock(Player.class), second = mock(Player.class);
        for (Player viewer : List.of(first, second)) {
            when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
            when(viewer.getLocation()).thenReturn(location);
            when(viewer.canSee(item)).thenReturn(true);
            when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        }
        when(world.getPlayers()).thenReturn(List.of(first, second));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(item.isValid()).thenReturn(true);
        when(item.getLocation()).thenReturn(location);
        when(item.getUniqueId()).thenReturn(UUID.randomUUID());
        labels.track(item);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(first.getUniqueId())).thenReturn(first);
            bukkit.when(() -> Bukkit.getPlayer(second.getUniqueId())).thenReturn(second);
            labels.refresh();
            verifyNoInteractions(sender);

            when(item.getTrackedBy()).thenReturn(Set.of(first, second));
            labels.refresh();
            verify(sender).mount(first, 77, 31, 32);
            verify(sender).mount(second, 77, 31, 32);

            when(item.getTrackedBy()).thenReturn(Set.of(second));
            labels.refresh();
            verify(sender).destroy(first, 31, 32);
            verify(sender, never()).destroy(same(second), any(int[].class));

            when(item.getTrackedBy()).thenReturn(Set.of(first, second));
            labels.refresh();
            verify(sender, times(2)).mount(first, 77, 31, 32);
            verify(sender).mount(second, 77, 31, 32);
            when(first.canSee(item)).thenReturn(false);
            World other = mock(World.class);
            when(second.getWorld()).thenReturn(other);
            when(second.getLocation()).thenReturn(new Location(other, 3, 64, 5));
            labels.refresh();
            verify(sender, times(2)).destroy(first, 31, 32);
            verify(sender).destroy(second, 31, 32);
            verify(world, never()).getPlayers();
        }
    }

    @Test
    void samplesEachPlayerOnceAndReadsOnlyStacksWithAnEligibleViewer() {
        var sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(10, 11);
        var labels = new DroppedItemLabels(sender, 0);
        World world = mock(World.class);
        Location location = new Location(world, 2, 64, 2);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        Player viewer = mock(Player.class);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.getLocation()).thenReturn(location);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        ItemStack stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        when(stack.isSimilar(stack)).thenReturn(true);
        when(stack.effectiveName()).thenReturn(Component.text("Apple"));
        Item first = mock(Item.class), other = mock(Item.class), hidden = mock(Item.class), distant = mock(Item.class);
        for (var item : List.of(first, other, hidden, distant)) {
            when(item.getUniqueId()).thenReturn(UUID.randomUUID());
            when(item.isValid()).thenReturn(true);
            when(item.isEmpty()).thenReturn(true);
            when(item.getLocation()).thenReturn(location);
            when(item.getItemStack()).thenReturn(stack);
            when(item.getTrackedBy()).thenReturn(Set.of(viewer));
            when(viewer.canSee(item)).thenReturn(item != hidden);
            labels.track(item);
        }
        when(distant.getTrackedBy()).thenReturn(Set.of());
        labels.refresh();
        verify(viewer).getLocation();
        verify(first).getItemStack();
        verify(other).getItemStack();
        verify(hidden, never()).getItemStack();
        verify(distant, never()).getItemStack();
        verify(sender, times(2)).nextEntityId();

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewer.getUniqueId())).thenReturn(viewer);
            when(viewer.getLocation()).thenReturn(location.clone().add(32, 0, 0));
            labels.refresh();
            verify(viewer, times(2)).getLocation();
            verify(first).getItemStack();
            verify(other).getItemStack();
            verify(sender, times(2)).destroy(same(viewer), anyInt());
        }
    }

    @Test
    void indexesBusyDropsOncePerWorldButChecksEachVehicleAndResamplesNextRefresh() {
        var sender = mock(PacketHolograms.Sender.class);
        var ids = new AtomicInteger();
        when(sender.nextEntityId()).thenAnswer(ignored -> ids.incrementAndGet());
        var labels = new DroppedItemLabels(sender, 0);
        var world = mock(World.class);
        var point = new Location(world, -.5, 64, -1);
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        Player edge = mock(Player.class), other = mock(Player.class), far = mock(Player.class);
        Player hidden = mock(Player.class), unsent = mock(Player.class), optedOut = mock(Player.class);
        var players = List.of(edge, other, far, hidden, unsent, optedOut);
        when(world.getPlayers()).thenReturn(players);
        when(world.getPlayerCount()).thenReturn(players.size());
        for (Player player : players) {
            int id = players.indexOf(player);
            when(player.getUniqueId()).thenAnswer(ignored -> new UUID(0, id));
            when(player.getWorld()).thenReturn(world);
            when(player.getLocation()).thenReturn(point);
            when(player.canSee(any(Item.class))).thenReturn(player != hidden);
            when(player.isChunkSent(Chunk.getChunkKey(-1, -1))).thenReturn(player != unsent);
        }
        when(edge.getLocation()).thenReturn(point.clone().add(16, 0, 0));
        when(far.getLocation()).thenReturn(point.clone().add(0, 16.01, 0));
        var stack = mock(ItemStack.class);
        when(stack.effectiveName()).thenReturn(Component.text("Apple"));
        when(stack.clone()).thenReturn(stack);
        when(stack.isSimilar(stack)).thenReturn(true);
        var copies = new AtomicInteger();
        for (int i = 0; i < 32; i++) {
            Item item = mock(Item.class);
            when(item.getUniqueId()).thenReturn(UUID.randomUUID());
            when(item.getEntityId()).thenReturn(100 + i);
            when(item.isValid()).thenReturn(true);
            when(item.isEmpty()).thenReturn(true);
            when(item.getLocation()).thenReturn(point);
            when(item.getItemStack()).thenReturn(stack);
            var tracked = i % 2 == 0 ? Set.copyOf(players) : Set.of(edge, far, hidden, unsent, optedOut);
            when(item.getTrackedBy()).thenAnswer(ignored -> {
                copies.incrementAndGet();
                return tracked;
            });
            when(item.isTrackedBy(any())).thenAnswer(call -> tracked.contains(call.getArgument(0)));
            labels.track(item);
        }
        HologramGroup.DROPS.setHidden(optedOut, true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(edge.getUniqueId())).thenReturn(edge);
            labels.refresh();
            labels.refresh();
            assertEquals(2, copies.get());
            verify(world, times(2)).getPlayers();
            verify(edge, times(2)).getLocation();
            verify(edge, never()).getEyeLocation();
            verify(sender, times(32)).mount(same(edge), anyInt(), anyInt());
            verify(sender, times(16)).mount(same(other), anyInt(), anyInt());
            verify(sender, times(48)).mount(any(), anyInt(), any(int[].class));
            verify(sender, never()).destroy(any(), any(int[].class));

            // Location holds a weak reference. Keep the destination loaded through the player, as on Paper.
            var destination = mock(World.class);
            when(edge.getWorld()).thenReturn(destination);
            when(edge.getLocation()).thenReturn(new Location(destination, -.5, 64, -1));
            HologramGroup.DROPS.setHidden(optedOut, false);
            labels.refresh();
            verify(sender, times(32)).destroy(same(edge), anyInt());
            verify(sender, times(32)).mount(same(optedOut), anyInt(), anyInt());
        } finally {
            HologramGroup.DROPS.setHidden(optedOut, false);
        }
    }

    @Test
    void spawnsMountsUpdatesAndDestroysMainAndTimerHolograms() {
        PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
        when(sender.nextEntityId()).thenReturn(99, 100);
        DroppedItemLabels labels = new DroppedItemLabels(sender);

        World world = mock(World.class);
        Location itemLocation = new Location(world, 8.5, 64.0, 8.5);
        long chunkKey = Chunk.getChunkKey(0, 0);

        Item item = mock(Item.class);
        UUID itemId = UUID.randomUUID();
        when(item.getUniqueId()).thenReturn(itemId);
        when(item.getEntityId()).thenReturn(777);
        when(item.isEmpty()).thenReturn(true);
        when(item.isValid()).thenReturn(true);
        when(item.willAge()).thenReturn(true);
        when(item.isUnlimitedLifetime()).thenReturn(false);
        when(item.getTicksLived()).thenReturn(20);
        when(item.getLocation()).thenReturn(itemLocation);

        ItemStack stack1 = mock(ItemStack.class), snapshot1 = mock(ItemStack.class);
        when(stack1.effectiveName()).thenReturn(Component.text("Apple"));
        when(stack1.getAmount()).thenReturn(1);
        when(stack1.clone()).thenReturn(snapshot1);
        when(snapshot1.getAmount()).thenReturn(1);
        when(snapshot1.isSimilar(stack1)).thenReturn(true);
        when(item.getItemStack()).thenReturn(stack1);

        Player near = mock(Player.class), far = mock(Player.class);
        UUID nearId = UUID.randomUUID(), farId = UUID.randomUUID();
        when(near.getUniqueId()).thenReturn(nearId);
        when(far.getUniqueId()).thenReturn(farId);
        when(near.canSee(item)).thenReturn(true);
        when(far.canSee(item)).thenReturn(true);
        when(near.isChunkSent(chunkKey)).thenReturn(true);
        when(far.isChunkSent(chunkKey)).thenReturn(true);
        when(near.getLocation()).thenReturn(new Location(world, 10.0, 64.0, 8.5));
        when(far.getLocation()).thenReturn(new Location(world, 40.0, 64.0, 8.5));
        when(item.getTrackedBy()).thenReturn(Set.of(near, far));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);

        labels.track(item);
        labels.refresh();

        verify(sender).spawnText(same(near), eq(99), any(UUID.class), eq(itemLocation),
                eq(Component.text("Apple")), eq(DroppedItemLabels.BACKGROUND_ARGB),
                eq(DroppedItemLabels.MAIN_Y_OFFSET), eq(DroppedItemLabels.MAIN_SCALE), eq(Display.Billboard.CENTER));
        verify(sender).spawnText(same(near), eq(100), any(UUID.class), eq(itemLocation),
                eq(Component.text("4:59", NamedTextColor.GRAY)), eq(DroppedItemLabels.BACKGROUND_ARGB),
                eq(DroppedItemLabels.TIMER_Y_OFFSET), eq(DroppedItemLabels.TIMER_SCALE), eq(Display.Billboard.CENTER));
        verify(sender).mount(same(near), eq(777), eq(99), eq(100));
        verify(sender, never()).spawnText(same(far), anyInt(), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());

        // Advance timer and stack amount.
        when(item.getTicksLived()).thenReturn(40);
        ItemStack stack2 = mock(ItemStack.class), snapshot2 = mock(ItemStack.class);
        when(stack2.effectiveName()).thenReturn(Component.text("Apple"));
        when(stack2.getAmount()).thenReturn(3);
        when(stack2.clone()).thenReturn(snapshot2);
        when(snapshot1.isSimilar(stack2)).thenReturn(true);
        when(item.getItemStack()).thenReturn(stack2);

        labels.refresh();
        verify(sender, never()).teleport(any(), anyInt(), any());
        verify(sender).updateText(same(near), eq(99),
                eq(Component.text("Apple").append(Component.text(" × 3", NamedTextColor.GRAY))));
        verify(sender).updateText(same(near), eq(100),
                eq(Component.text("4:58", NamedTextColor.GRAY)));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(nearId)).thenReturn(near);
            labels.disable();
        }
        verify(sender).destroy(same(near), eq(99), eq(100));
    }
}
