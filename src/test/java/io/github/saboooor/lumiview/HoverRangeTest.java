package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class HoverRangeTest {
    private static double loadedRange(Location eye, Vector direction) {
        var viewer = mock(Player.class);
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        return Sightline.loadedRange(eye, direction, HoverLabels.RANGE, viewer);
    }

    @Test
    void checksOneChunkAndSkipsAirStatesAlongAnUnobstructedRay() {
        var world = mock(World.class);
        var viewer = mock(Player.class);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 4.5, 64, 5.5));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var air = mock(Block.class);
        when(air.isEmpty()).thenReturn(true);
        when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(any(Location.class))).thenReturn(air);
        var labels = new HoverLabels(mock(LumiViewPlugin.class), null);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            labels.refresh();
        }
        verify(world).isChunkLoaded(anyInt(), anyInt());
        verify(world, times(6)).getBlockAt(any(Location.class));
        verify(air, never()).getState(false);
    }

    @Test
    void handlesNegativeCoordinatesAndVerticalRaysAboveBuildHeight() {
        var world = mock(World.class);
        var eye = new Location(world, -15, 360, -1);
        assertEquals(0, loadedRange(eye, new Vector(0, 0, 1)));
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        assertEquals(.999, loadedRange(eye, new Vector(-1, 0, 0)), 1e-9);
        assertEquals(.999, loadedRange(eye, new Vector(0, 0, 1)), 1e-9);
        assertEquals(5, loadedRange(eye, new Vector(0, -1, 0)));
        assertEquals(0, loadedRange(new Location(world, -16, 64, -4), new Vector(-1, 0, 0)));
    }

    @Test
    void stopsBeforeTheFirstUnloadedColumnWhenTheRayCrossesTwoBoundaries() {
        var world = mock(World.class);
        var eye = new Location(world, 15, 64, 14);
        var diagonal = new Vector(1, 0, 1).normalize();
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        assertEquals(Math.sqrt(2) - .001, loadedRange(eye, diagonal), 1e-9);
        verify(world, never()).isChunkLoaded(1, 1);
        when(world.isChunkLoaded(1, 0)).thenReturn(true);
        assertEquals(2 * Math.sqrt(2) - .001, loadedRange(eye, diagonal), 1e-9);
        when(world.isChunkLoaded(1, 1)).thenReturn(true);
        assertEquals(5, loadedRange(eye, diagonal));
        verify(world, never()).isChunkLoaded(0, 1);
        eye.setZ(15);
        assertEquals(Math.sqrt(2) - .001, loadedRange(eye, diagonal), 1e-9);
        when(world.isChunkLoaded(0, 1)).thenReturn(true);
        assertEquals(5, loadedRange(eye, diagonal));
    }
}
