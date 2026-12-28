package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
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
    void checksOneChunkAndNeverResamplesAirAlongAnUnobstructedRay() {
        var world = mock(World.class);
        var viewer = mock(Player.class);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 4.5, 64, 5.5));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var labels = new HoverLabels(mock(LumiViewPlugin.class), null);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(viewer));
            labels.refresh();
        }
        verify(world).isChunkLoaded(anyInt(), anyInt());
        verify(world).rayTraceBlocks(any(), any(), eq(5.0), any(), eq(false), any());
        verify(world, never()).getBlockAt(any(Location.class));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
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
    void markerChecksReuseTheMeasuredDistanceAndPreserveBothLocations() {
        var world = mock(World.class);
        var viewer = mock(Player.class);
        var eye = new Location(world, 1, 64, 4);
        var point = new Location(world, 4, 68, 4);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(viewer.isChunkSent(0L)).thenReturn(true);
        assertFalse(Sightline.clear(viewer, eye, eye, 0, false));
        assertFalse(Sightline.clear(viewer, eye, point, Double.NaN, false));
        assertFalse(Sightline.clear(viewer, eye, new Location(mock(World.class), 4, 68, 4), 5, false));
        verifyNoInteractions(world);
        assertTrue(Sightline.clear(viewer, eye, point, 5, true));
        verify(world).rayTraceBlocks(eye, new Vector(.6, .8, 0), 5, FluidCollisionMode.NEVER, true);
        assertEquals(new Location(world, 1, 64, 4), eye);
        assertEquals(new Location(world, 4, 68, 4), point);
    }

    @Test
    void checksTheExtraBlocksVisitedAtBothEndsOfAPaperRay() {
        var world = mock(World.class);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var east = new Vector(1, 0, 0);
        assertEquals(0, loadedRange(new Location(world, 0, 64, 8), east));
        assertEquals(5, loadedRange(new Location(world, .000001, 64, 8), east));
        assertTrue(loadedRange(new Location(world, 10.9999999, 64, 8), east) < 5);
        assertEquals(5, loadedRange(new Location(world, 10.999999, 64, 8), east));
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        assertEquals(5, loadedRange(new Location(world, 0, 64, 8), east));
        assertTrue(loadedRange(new Location(world, -10.9999999, 64, 8), new Vector(-1, 0, 0)) < 5);
    }

    @Test
    void roundingAtACornerCannotSkipAnUnsentSide() {
        var world = mock(World.class);
        var viewer = mock(Player.class);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 1))).thenReturn(false);
        var eye = new Location(world, 15, 64, Math.nextDown(15.0));
        assertTrue(Sightline.loadedRange(eye, new Vector(1, 0, 1).normalize(), 5, viewer) < 2);
        assertEquals(5, Sightline.loadedRange(eye, new Vector(1, 0, .999).normalize(), 5, viewer));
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
