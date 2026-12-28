package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sniffer;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SnifferTrailTest {
    private final Player viewer = mock(Player.class);
    private final World world = mock(World.class);
    private final Sniffer sniffer = mock(Sniffer.class);

    @BeforeEach
    void setup() {
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(viewer.isChunkSent(0)).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 8.5, 64.6, 8.5));
        when(sniffer.getState()).thenReturn(Sniffer.State.SEARCHING);
    }

    private String text() {
        return PlainTextComponentSerializer.plainText().serialize(SnifferTrail.show(viewer, sniffer));
    }

    @Test
    void drawsOnePrivateMarkerPerVisibleGroundBlock() {
        var site = new Location(world, 6, 63, 8);
        var other = mock(World.class);
        var sites = List.of(site, site.clone(), new Location(world, 6, 63, 9), new Location(other, 8, 63, 6),
                new Location(world, 50, 63, 8), new Location(world, 1, -65, 1), new Location(world, 4, 319, 6));
        when(sniffer.getExploredLocations()).thenReturn(sites);
        var wall = new RayTraceResult(new Vector(7.5, 64, 9));
        when(world.rayTraceBlocks(any(), any(), anyDouble(), eq(FluidCollisionMode.NEVER), eq(true)))
                .thenReturn(null, wall);
        assertEquals("Sniffer · Searching · 1 dig site", text());
        var points = ArgumentCaptor.forClass(Location.class);
        verify(viewer).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d), eq(0d),
                eq(0d), any(Particle.DustOptions.class));
        assertEquals(new Location(world, 6.5, 64.1, 8.5), points.getValue());
        assertEquals(new Location(world, 6, 63, 8), site);
        verify(world, times(2)).rayTraceBlocks(any(), any(), anyDouble(), eq(FluidCollisionMode.NEVER), eq(true));
        verifyNoInteractions(other);
        java.lang.ref.Reference.reachabilityFence(other);
    }

    @Test
    void neverTracesIntoUnloadedOrUnsentChunks() {
        when(world.isChunkLoaded(1, 0)).thenReturn(true);
        when(sniffer.getExploredLocations()).thenReturn(List.of(new Location(world, 16, 63, 8),
                new Location(world, -1, 63, 8)));
        assertEquals("Sniffer · Searching · No visible dig sites", text());
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void oneReadingCannotExceedTheServersNormalHistorySize() {
        var sites = new ArrayList<Location>();
        for (int x = 2; x < 12; x++) for (int z = 2; z < 12; z++) sites.add(new Location(world, x, 63, z));
        when(sniffer.getExploredLocations()).thenReturn(sites);
        assertEquals("Sniffer · Searching · 21 dig sites", text());
        verify(viewer, times(21)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    @Test
    void anUnloadedRememberedDimensionStillLeavesAStateReading() {
        when(sniffer.getExploredLocations()).thenThrow(new NullPointerException("missing level"));
        when(sniffer.getState()).thenReturn(Sniffer.State.FEELING_HAPPY);
        assertEquals("Sniffer · Happy · Dig history unavailable", text());
        verifyNoInteractions(viewer);
    }
}
