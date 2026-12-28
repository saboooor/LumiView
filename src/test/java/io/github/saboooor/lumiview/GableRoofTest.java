package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.LinkedHashMap;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class GableRoofTest {
    private final World world = mock(World.class);
    private final Player viewer = mock(Player.class);
    private final Location min = new Location(world, -3, 72, -7);
    private final LinkedHashMap<Material, Long> parts = new LinkedHashMap<>();

    @BeforeEach
    void setup() {
        when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -1, 74, -2));
    }

    private String plan(long x, long y, long z) {
        var text = GableRoof.preview(viewer, min, new BlockMeasurements.Size(x, y, z), Material.OAK_STAIRS, parts);
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    @ParameterizedTest
    @CsvSource({"7,11,37", "11,7,37", "6,8,34", "8,6,34", "3,3,9", "2,5,10"})
    void theGableRisesFromEitherSideWithSlabsOnlyAtAnOddCenter(int x, int z, int dots) {
        int width = Math.min(x, z), length = Math.max(x, z);
        String heading = x >= z ? "E–W" : "N–S";
        String height = (width / 2) + (width % 2 == 0 ? "" : ".5");
        assertTrue(plan(x, 1, z).startsWith("Gable · Ridge " + heading + " · " + height + " high"));
        assertEquals((width / 2L) * 2 * length, parts.get(Material.OAK_STAIRS));
        assertEquals(width % 2L * length, parts.getOrDefault(Material.OAK_SLAB, 0L));
        var points = ArgumentCaptor.forClass(Location.class);
        var colors = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(viewer, times(dots)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), colors.capture());
        assertEquals(dots, points.getAllValues().stream().distinct().count());
        for (int i = 0; i < dots; i++) {
            var point = points.getAllValues().get(i);
            int dx = point.getBlockX() - min.getBlockX(), dz = point.getBlockZ() - min.getBlockZ();
            assertTrue(dx >= 0 && dx < x && dz >= 0 && dz < z);
            int row = x >= z ? dz : dx;
            boolean cap = row * 2 + 1 == width;
            assertEquals(cap ? Color.AQUA : Color.ORANGE, colors.getAllValues().get(i).getColor());
            assertEquals(73 + Math.min(row, width - row - 1) + (cap ? .25 : .5), point.getY());
        }
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void slabRoofsRiseHalfABlockAtATimeAndFollowTheActualBuildLimit() {
        when(world.getMaxHeight()).thenReturn(75);
        var roof = GableRoof.preview(viewer, min, new BlockMeasurements.Size(7, 1, 11), Material.OAK_SLAB, parts);
        assertEquals("Gable · Ridge N–S · 2 high\n77 slabs", PlainTextComponentSerializer.plainText().serialize(roof));
        assertEquals(java.util.Map.of(Material.OAK_SLAB, 77L), parts);
        var points = ArgumentCaptor.forClass(Location.class);
        var colors = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(viewer, times(37)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), colors.capture());
        double[] heights = {73.25, 73.75, 74.25, 74.75, 74.25, 73.75, 73.25};
        for (int i = 0; i < 37; i++) {
            var point = points.getAllValues().get(i);
            int row = point.getBlockX() - min.getBlockX();
            assertEquals(heights[row], point.getY());
            assertEquals(row % 2 == 0 ? Color.AQUA : Color.LIME, colors.getAllValues().get(i).getColor());
        }
        parts.clear();
        var above = GableRoof.preview(viewer, min, new BlockMeasurements.Size(11, 1, 9), Material.OAK_SLAB, parts);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(above).contains("height limit"));
        assertTrue(parts.isEmpty());
    }

    @Test
    void largeRoofsUseABoundedWindowAtTheViewerAndLongCounts() {
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 2_000_001, 78, 98));
        assertTrue(plan(60_000_001, 1, 200).endsWith("12000000200 stairs"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(viewer, times(92)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertTrue(points.getAllValues().stream().allMatch(point -> Math.abs(point.getBlockX() - 2_000_001) <= 8));
        assertEquals(12_000_000_200L, parts.get(Material.OAK_STAIRS));
        assertNull(RequestPlan.copyList(parts));
    }

    @Test
    void skipsUnsentColumnsAndRejectsImpossibleFootprintsBeforeDrawing() {
        assertTrue(plan(1, 1, 4).contains("level rectangle"));
        assertTrue(plan(3, 2, 4).contains("level rectangle"));
        when(world.getMaxHeight()).thenReturn(76);
        assertTrue(plan(7, 1, 8).contains("height limit"));
        assertTrue(parts.isEmpty());
        verify(viewer, never()).getEyeLocation();
        when(viewer.isChunkSent(anyLong())).thenReturn(false);
        assertTrue(plan(6, 1, 8).endsWith("48 stairs"));
        verify(viewer, never()).spawnParticle(eq(Particle.DUST), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }
}
