package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Conduit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class ConduitPlanningTest extends ItemComponentFixture {
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final ItemStack held = mock(ItemStack.class);
    private final Block block = mock(Block.class);
    private final Conduit conduit = mock(Conduit.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final ConduitPlanning tool = new ConduitPlanning(labels);

    @BeforeEach
    void aim() {
        components.when(() -> ItemComponents.conduitFrame(held)).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, 14, 62, 5));
        when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(block.getType()).thenReturn(Material.CONDUIT);
        when(block.getState(false)).thenReturn(conduit);
        when(block.getLocation()).thenAnswer(call -> new Location(world, 15, 62, 8));
        when(world.rayTraceBlocks(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(15, 62, 8), block, BlockFace.NORTH));
    }

    @ParameterizedTest
    @CsvSource({"0,Check 3 × 3 × 3 water", "1,15 more to activate", "15,1 more to activate",
            "16,Range 32 · 5 to next range", "20,Range 32 · 1 to next range", "21,Range 48 · 7 to next range",
            "28,Range 64 · 7 to next range", "35,Range 80 · 7 to next range", "41,Range 80 · 1 to next range",
            "42,Range 96 · Hunting enabled"})
    void usesOnlyTheServerCountAndActiveRange(int count, String progress) {
        when(conduit.getFrameBlockCount()).thenReturn(count);
        when(conduit.isActive()).thenReturn(count >= 16);
        when(conduit.isHunting()).thenReturn(count == 42);
        when(conduit.getRange()).thenReturn(count / 7 * 16);
        tool.inspect(player, held);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels).showInspection(same(player), any(), text.capture());
        String plain = PlainTextComponentSerializer.plainText().serialize(text.getValue());
        assertTrue(plain.startsWith("Conduit · " + count + "/42\n" + progress), plain);
        if (count < 16) verify(conduit, never()).getRange();
        if (count == 42) verify(block, never()).getLocation();
        verify(conduit, never()).getFrameBlocks();
        verify(conduit, never()).getTarget();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void previewsThreeIntersectingRingsOnceWithAHorizontalStarterRing() {
        tool.inspect(player, held);
        var points = ArgumentCaptor.forClass(Location.class);
        var colors = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(42)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), colors.capture());
        assertEquals(42, points.getAllValues().stream().distinct().count());
        var center = new Vector(15.5, 62.5, 8.5);
        for (int i = 0; i < 42; i++) {
            var p = points.getAllValues().get(i).toVector().subtract(center);
            var color = colors.getAllValues().get(i).getColor();
            assertEquals(p.getY() == 0 ? Color.AQUA : Color.ORANGE, color);
            assertTrue(p.getX() == 0 || p.getY() == 0 || p.getZ() == 0);
            assertEquals(2, Math.max(Math.abs(p.getX()), Math.max(Math.abs(p.getY()), Math.abs(p.getZ()))));
        }
        assertEquals(16, colors.getAllValues().stream().filter(dust -> dust.getColor().equals(Color.AQUA)).count());
    }

    @Test
    void clipsThePlanAtBuildHeightAndUnsentChunks() {
        when(world.getMinHeight()).thenReturn(62);
        when(player.isChunkSent(anyLong())).thenAnswer(call -> (long) call.getArgument(0) == 0L);
        tool.inspect(player, held);
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, atLeastOnce()).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertTrue(points.getAllValues().stream().allMatch(p -> p.getX() < 16 && p.getY() > 62));
    }

    @Test
    void skipsUnrelatedItemsAndTargetsBeforeReadingState() {
        tool.inspect(player, mock(ItemStack.class));
        verify(player, never()).getEyeLocation();
        when(block.getType()).thenReturn(Material.PRISMARINE);
        tool.inspect(player, held);
        verify(block, never()).getState(false);
        verifyNoInteractions(conduit, labels);
    }
}
