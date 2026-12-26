package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Comparator;
import org.bukkit.block.data.type.DaylightDetector;
import org.bukkit.block.data.type.Repeater;
import org.bukkit.block.data.type.Switch;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RedstoneLabelsTest {
    private final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final RedstoneLabels listener = new RedstoneLabels(plugin, labels);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final World world = mock(World.class);
    private final UUID id = UUID.randomUUID();
    private final Location key = new Location(world, 16, 64, -1);
    private final Block block = mock(Block.class);
    private final Repeater repeater = mock(Repeater.class);
    private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);

    @BeforeEach
    void setUp() {
        when(click.getHand()).thenReturn(EquipmentSlot.HAND);
        when(click.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(click.getClickedBlock()).thenReturn(block);
        when(block.getLocation()).thenReturn(key);
        when(block.getType()).thenReturn(Material.REPEATER);
        when(block.getBlockData()).thenReturn(repeater);
        when(repeater.getDelay()).thenReturn(1);
        when(world.getUID()).thenReturn(id);
    }

    private Runnable schedule() {
        when(Bukkit.getScheduler()).thenReturn(scheduler);
        listener.onAdjust(click);
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTask(same(plugin), task.capture());
        return task.getValue();
    }

    @Test
    void displaysTheResultOnlyAfterTheSettingChanges() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            when(world.isChunkLoaded(1, -1)).thenReturn(true);
            Runnable task = schedule();
            task.run();
            verifyNoInteractions(labels);
            when(repeater.getDelay()).thenReturn(4);
            task.run();
            verify(labels).showText(key, key.clone().add(.5, .55, .5),
                    Component.text("Delay · 4 redstone ticks", NamedTextColor.RED), 30);
        }
    }

    @Test
    void skipsUnloadsAndReplacementsBeforeReadingNewData() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            Runnable task = schedule();
            task.run();
            verify(world, never()).isChunkLoaded(anyInt(), anyInt());
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            task.run();
            when(world.isChunkLoaded(1, -1)).thenReturn(true);
            when(block.getType()).thenReturn(Material.LEVER);
            task.run();
            verify(block).getBlockData();
            verifyNoInteractions(labels);
        }
    }

    @Test
    void ignoresOffhandDuplicatesDeniedClicksAndUnrelatedBlocks() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            when(click.getHand()).thenReturn(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
            when(click.useInteractedBlock()).thenReturn(Event.Result.DENY, Event.Result.DEFAULT);
            listener.onAdjust(click);
            listener.onAdjust(click);
            when(block.getType()).thenReturn(Material.STONE_BUTTON);
            listener.onAdjust(click);
            verify(block, never()).getBlockData();
            verifyNoInteractions(scheduler, labels);
        }
    }

    @Test
    void formatsManualSettingsIndependentlyOfSignalStrength() {
        assertEquals("Delay · 1 redstone tick", RedstoneLabels.setting(repeater));
        var lever = mock(Switch.class);
        when(lever.isPowered()).thenReturn(true, false);
        assertEquals("Lever · On", RedstoneLabels.setting(lever));
        assertEquals("Lever · Off", RedstoneLabels.setting(lever));
        var comparator = mock(Comparator.class);
        when(comparator.getMode()).thenReturn(Comparator.Mode.COMPARE, Comparator.Mode.SUBTRACT);
        assertEquals("Comparator · Compare", RedstoneLabels.setting(comparator));
        assertEquals("Comparator · Subtract", RedstoneLabels.setting(comparator));
        var sensor = mock(DaylightDetector.class);
        when(sensor.isInverted()).thenReturn(true, false);
        assertEquals("Sensor · Inverted", RedstoneLabels.setting(sensor));
        assertEquals("Sensor · Normal", RedstoneLabels.setting(sensor));
    }
}
