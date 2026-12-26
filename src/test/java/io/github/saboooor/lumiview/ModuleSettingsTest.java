package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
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
import org.mockito.ArgumentCaptor;

class ModuleSettingsTest {
    @Test
    void hoverWorksWithoutPlacementAndDisabledShelvesOnlyExposeRealContents() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        FileConfiguration config = mock(FileConfiguration.class);
        when(config.getBoolean("hover-labels", true)).thenReturn(true);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).onInteract(any());
        doCallRealMethod().when(plugin).onPlace(any());
        doCallRealMethod().when(plugin).shelfItems(any());

        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        PluginManager manager = mock(PluginManager.class);
        Player viewer = mock(Player.class);
        World world = mock(World.class);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 4, 70, 4));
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
        when(inventory.isEmpty()).thenReturn(true, false);
        ItemStack[] real = {mock(ItemStack.class)};
        when(inventory.getContents()).thenReturn(real);
        assertEquals(0, plugin.shelfItems(shelf).length);
        assertSame(real, plugin.shelfItems(shelf));
        verify(shelf, never()).getBlockData();
    }
}
