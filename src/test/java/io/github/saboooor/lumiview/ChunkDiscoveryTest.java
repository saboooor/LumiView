package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Furnace;
import org.bukkit.block.Shelf;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;

class ChunkDiscoveryTest {
    @Test
    void sharesOneScanAcrossModulesEvenWhenShelvesAreDisabled() {
        LumiViewPlugin plugin = mock(LumiViewPlugin.class);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).onLoad(any());
        FileConfiguration config = mock(FileConfiguration.class);
        when(plugin.getConfig()).thenReturn(config);
        when(config.getBoolean("furnaces", true)).thenReturn(true);
        when(config.getBoolean("brewing-stands", true)).thenReturn(true);
        when(config.getBoolean("world-displays", true)).thenReturn(true);

        World world = mock(World.class);
        Chunk chunk = mock(Chunk.class);
        when(world.getLoadedChunks()).thenReturn(new Chunk[]{chunk});
        BlockState[] states = {mock(Furnace.class), mock(BrewingStand.class), mock(Beacon.class)};
        for (BlockState state : states) when(state.getLocation()).thenReturn(new Location(world, 1, 64, 1));
        Shelf shelf = mock(Shelf.class);
        when(chunk.getTileEntities(false)).thenReturn(new BlockState[]{states[0], states[1], states[2], shelf});
        ChunkLoadEvent load = mock(ChunkLoadEvent.class);
        when(load.getChunk()).thenReturn(chunk);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            bukkit.when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));
            bukkit.when(Bukkit::getWorlds).thenReturn(List.of(world));
            plugin.onEnable();
            verify(chunk).getTileEntities(false);
            plugin.onLoad(load);
            verify(chunk, times(2)).getTileEntities(false);
            verify(chunk, never()).getTileEntities();
            for (BlockState state : states) verify(state, times(2)).getLocation();
            verify(shelf, never()).getLocation();
        }
    }
}
