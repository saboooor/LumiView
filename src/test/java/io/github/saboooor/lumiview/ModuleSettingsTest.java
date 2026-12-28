package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Shelf;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShelfInventory;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

class ModuleSettingsTest {
    private static final class RunningPlugin {
        @Mock ActivityLabels activity;
        @Mock PlacedItems placed;
        @Mock ShelfUpdates shelves;
        @InjectMocks final LumiViewPlugin plugin = mock(LumiViewPlugin.class);
    }

    @Test
    void aFailedPacketCleanupCannotPreventModelRemovalOrLeaveStaleModules() throws Exception {
        var running = new RunningPlugin();
        try (var _ = MockitoAnnotations.openMocks(running)) {
            var logger = mock(Logger.class);
            when(running.plugin.getLogger()).thenReturn(logger);
            doCallRealMethod().when(running.plugin).onDisable();
            var unavailable = new IllegalStateException("connection closed");
            doThrow(unavailable).when(running.activity).disable();
            running.plugin.onDisable();
            running.plugin.onDisable();
            verify(logger).log(eq(Level.SEVERE), contains("ActivityLabels"), same(unavailable));
            verify(running.activity).disable();
            verify(running.placed).disable();
            verify(running.shelves).disable();
        }
    }

    @Test
    void reEnablingTheSamePluginWithDisplaysOffStopsBlockDiscovery() {
        var plugin = mock(LumiViewPlugin.class);
        var config = mock(FileConfiguration.class);
        when(config.getBoolean("furnaces", true)).thenReturn(true, false);
        when(config.getBoolean("brewing-stands", true)).thenReturn(true, false);
        when(config.getBoolean("world-displays", true)).thenReturn(true, false);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).onDisable();
        doCallRealMethod().when(plugin).onPlace(any());
        var manager = mock(PluginManager.class);
        var scheduler = mock(BukkitScheduler.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            plugin.onEnable();
            plugin.onDisable();
            bukkit.clearInvocations();
            plugin.onEnable();
            bukkit.verify(Bukkit::getWorlds, never());
            var place = mock(BlockPlaceEvent.class);
            plugin.onPlace(place);
            verifyNoInteractions(place);
        }
    }

    @ParameterizedTest
    @CsvSource({"true,true,false,false", "true,false,true,true", "false,true,true,true", "true,true,true,true"})
    void privateHintsHonorTheirOwnSettingsAndTheWorldDisplaySwitch(boolean displays, boolean anchors,
            boolean harvest, boolean pins) {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        FileConfiguration config = mock(FileConfiguration.class);
        when(config.getBoolean("world-displays", true)).thenReturn(displays);
        when(config.getBoolean("anchor-charge-hints", true)).thenReturn(anchors);
        when(config.getBoolean("harvest-hints", true)).thenReturn(harvest);
        when(config.getBoolean("spyglass-pins", true)).thenReturn(pins);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onEnable();
        var manager = mock(PluginManager.class);
        var scheduler = mock(BukkitScheduler.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            plugin.onEnable();
            verify(manager, times(displays && anchors ? 1 : 0)).registerEvents(isA(AnchorCharges.class), same(plugin));
            verify(manager, times(displays && harvest ? 1 : 0)).registerEvents(isA(HarvestHints.class), same(plugin));
            verify(manager, times(displays && pins ? 1 : 0)).registerEvents(isA(SpyglassPins.class), same(plugin));
        }
    }

    @Test
    void hoverWorksWithoutPlacementAndDisabledShelvesOnlyExposeRealContents() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        FileConfiguration config = mock(FileConfiguration.class);
        when(config.getBoolean("hover-labels", true)).thenReturn(true);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).onInteract(any());
        doCallRealMethod().when(plugin).onPlace(any());
        doCallRealMethod().when(plugin).shelfPreview(any());
        doCallRealMethod().when(plugin).shelfStock(any(), any(), anyInt());

        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        PluginManager manager = mock(PluginManager.class);
        Player viewer = mock(Player.class);
        World world = mock(World.class);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 4, 70, 4));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(mock(org.bukkit.block.Block.class));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            plugin.onEnable();
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            var refresh = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTaskTimer(same(plugin), refresh.capture(), eq(2L), eq(2L));
            refresh.getValue().run();
            verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
            verify(world, never()).rayTraceEntities(any(), any(), anyDouble(), anyDouble(), any());
        }

        PlayerInteractEvent click = mock(PlayerInteractEvent.class);
        BlockPlaceEvent place = mock(BlockPlaceEvent.class);
        plugin.onInteract(click);
        plugin.onPlace(place);
        verifyNoInteractions(click, place);

        Shelf shelf = mock(Shelf.class);
        ShelfInventory inventory = mock(ShelfInventory.class);
        when(shelf.getInventory()).thenReturn(inventory);
        when(inventory.isEmpty()).thenReturn(true);
        assertTrue(plugin.shelfPreview(shelf).isEmpty());
        when(inventory.isEmpty()).thenReturn(false);
        ItemStack real = mock(ItemStack.class);
        when(inventory.getItem(0)).thenReturn(real);
        assertTrue(plugin.shelfPreview(shelf).isEmpty());
        assertSame(real, plugin.shelfStock(viewer, shelf, 0).item());
        verify(inventory, never()).getContents();
        verify(shelf, never()).getBlockData();
    }
}
