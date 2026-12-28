package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class HorseJumpTest {
    private final World world = mock(World.class);
    private final Player viewer = mock(Player.class);
    private final Location feet = new Location(world, 4, 64.5, 5);

    @BeforeEach
    void setup() {
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 1, 65, 5, -90, 0));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.getMaxHeight()).thenReturn(320);
    }

    @ParameterizedTest
    @CsvSource({"0.4,1.153108,5", "0.5,1.708834,6", "0.7,3.124267,9", "0.80551,4.021214,10",
            "1.0,5.919687,12", "0,0,0", "-1,0,0", "NaN,0,0", "Infinity,1170.186601,110"})
    void predictsMotionUpToTheApexEvenForCustomValues(double strength, double height, int ticks) {
        var jump = HorseJump.estimate(strength);
        assertEquals(height, jump.height(), 1e-6);
        assertEquals(ticks, jump.ticks());
    }

    @Test
    void marksTheActualRiseBesideTheHorseWithoutRoundingTheTopOfTheLine() {
        var jump = HorseJump.estimate(.80551);
        jump.show(viewer, feet);
        var points = ArgumentCaptor.forClass(Location.class);
        var colors = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(viewer, times(18)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), colors.capture());
        assertEquals(64.5, points.getAllValues().getFirst().getY());
        assertEquals(64.5 + jump.height(), points.getValue().getY(), 1e-10);
        assertEquals(3.9, points.getValue().getZ(), 1e-10);
        assertEquals(4, points.getValue().getX(), 1e-10);
        assertEquals(new Location(world, 4, 64.5, 5), feet);
        assertEquals(Color.ORANGE, colors.getValue().getColor());
        assertEquals(17, colors.getAllValues().stream().filter(p -> Color.AQUA.equals(p.getColor())).count());
    }

    @Test
    void clipsAtTheBuildLimitAndSkipsUnsentChunks() {
        var jump = HorseJump.estimate(1);
        jump.show(viewer, new Location(world, 4, 319.99, 5));
        jump.show(viewer, new Location(world, 4, 63, .5));
        verify(viewer, times(1)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }
}
