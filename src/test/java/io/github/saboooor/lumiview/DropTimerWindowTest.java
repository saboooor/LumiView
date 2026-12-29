package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DropTimerWindowTest extends ItemComponentFixture {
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
    void lifetimeRulesInheritItemOverridesAndIgnoreMalformedValues() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString("""
                default: 4000
                items:
                  apple: 1200
                  stone: 2400
                  unknown_tool: 800
                worlds:
                  "minecraft:the_nether":
                    default: 2000
                    items:
                      apple: 0
                      stone: -20
                      dirt: 1.25
                  "bad world":
                    default: 20
                  "my:sky": 80
                """);
        DropLifetimes rules;
        try (var ids = mockStatic(ItemIds.class)) {
            ids.when(() -> ItemIds.parse("apple")).thenReturn(Material.APPLE);
            ids.when(() -> ItemIds.parse("stone")).thenReturn(Material.STONE);
            ids.when(() -> ItemIds.parse("dirt")).thenReturn(Material.DIRT);
            rules = DropLifetimes.read(config);
        }
        var sample = item.getItemStack();
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(sample.getType()).thenReturn(Material.APPLE, Material.STONE, Material.DIRT);
        assertEquals(1200, rules.ticks(world, sample));
        assertEquals(2400, rules.ticks(world, sample));
        assertEquals(4000, rules.ticks(world, sample));
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("the_nether"));
        when(sample.getType()).thenReturn(Material.APPLE, Material.STONE, Material.DIRT);
        assertEquals(0, rules.ticks(world, sample));
        assertEquals(2400, rules.ticks(world, sample));
        assertEquals(2000, rules.ticks(world, sample));
        assertEquals(1, rules.worlds().size());
        assertSame(DropLifetimes.STANDARD, DropLifetimes.read(null));
        for (Object value : List.of("600", -1, false, 0.25, Long.MAX_VALUE)) {
            var invalid = new YamlConfiguration();
            invalid.set("default", value);
            assertEquals(6000, DropLifetimes.read(invalid).ticks(world, sample));
        }
    }

    @Test
    void aCustomLifetimeRespectsWindowMergeAndCancelledDespawn() {
        var config = new YamlConfiguration();
        config.set("default", 1201);
        var labels = new DroppedItemLabels(sender, 30, true, DropLifetimes.read(config));
        track(labels);
        when(item.getTicksLived()).thenReturn(600);
        labels.refresh();
        verify(sender).mount(viewer, 7, 41);
        when(item.getTicksLived()).thenReturn(601);
        labels.refresh();
        verify(sender).mount(viewer, 7, 41, 42);
        var incoming = mock(Item.class);
        when(incoming.getUniqueId()).thenReturn(UUID.randomUUID());
        when(incoming.getTicksLived()).thenReturn(200);
        labels.merge(new ItemMergeEvent(incoming, item));
        labels.refresh();
        verify(sender).destroy(viewer, 42);
        when(item.getTicksLived()).thenReturn(1202);
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(42), any(), eq(location),
                eq(Component.text("0:20", NamedTextColor.GRAY)), anyInt(), anyFloat(), anyFloat(), any());
        var retry = new ItemDespawnEvent(item, location);
        retry.setCancelled(true);
        labels.despawn(retry);
        labels.refresh();
        verify(sender, times(2)).destroy(viewer, 42);
        verify(item, never()).setTicksLived(anyInt());
    }

    @Test
    void changingStackTypeReplacesTheTimerWhileUnchangedLabelsReuseTheRate() {
        var config = new YamlConfiguration();
        config.set("worlds.minecraft:overworld.items.apple", 0);
        config.set("worlds.minecraft:overworld.default", 12000);
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        DroppedItemLabels labels;
        try (var ids = mockStatic(ItemIds.class)) {
            ids.when(() -> ItemIds.parse("apple")).thenReturn(Material.APPLE);
            labels = new DroppedItemLabels(sender, -1, true, DropLifetimes.read(config));
        }
        track(labels);
        var sample = item.getItemStack();
        when(sample.getType()).thenReturn(Material.APPLE);
        labels.refresh();
        labels.refresh();
        verify(sender).mount(viewer, 7, 41);
        verify(item, never()).getTicksLived();
        verify(world).getKey();
        var next = mock(ItemStack.class);
        when(next.getType()).thenReturn(Material.PEARLESCENT_FROGLIGHT);
        when(next.effectiveName()).thenReturn(Component.text("Froglight"));
        when(next.getAmount()).thenReturn(1);
        when(next.clone()).thenReturn(next);
        when(item.getItemStack()).thenReturn(next);
        labels.refresh();
        verify(sender).spawnText(same(viewer), eq(42), any(), eq(location),
                eq(Component.text("10:00", NamedTextColor.GRAY)), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender).mount(viewer, 7, 41, 42);
        verify(world, times(2)).getKey();
    }

    @Test
    void reusesLongCountdownTextOnlyWhileTheSameSecondIsVisible() {
        var config = new YamlConfiguration();
        config.set("default", 12000);
        var labels = new DroppedItemLabels(sender, -1, true, DropLifetimes.read(config));
        var tracked = new DroppedItemLabels.Tracked(item);
        var viewers = Map.of(viewer.getUniqueId(), viewer);
        var stack = item.getItemStack();
        when(item.getTicksLived()).thenReturn(0, 19, 20, 20, 21);
        labels.update(tracked, location, stack, viewers);
        var first = tracked.timerText;
        assertEquals(Component.text("10:00", NamedTextColor.GRAY), first);
        labels.update(tracked, location, stack, viewers);
        assertSame(first, tracked.timerText);
        verify(sender, never()).updateText(any(), anyInt(), any());
        labels.update(tracked, location, stack, viewers);
        var second = Component.text("9:59", NamedTextColor.GRAY);
        verify(sender).updateText(viewer, 42, second);
        when(item.willAge()).thenReturn(false, true);
        labels.update(tracked, location, stack, viewers);
        assertNull(tracked.timerText);
        labels.update(tracked, location, stack, viewers);
        assertEquals(second, tracked.timerText);
        verify(sender, times(2)).mount(viewer, 7, 41, 42);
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
