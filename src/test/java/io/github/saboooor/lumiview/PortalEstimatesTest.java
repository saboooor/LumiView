package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PortalEstimatesTest {
    private final World world = mock(World.class);

    @ParameterizedTest
    @CsvSource({"0,7,0,0", "8,15,1,1", "-1,8,-1,1", "-8,-9,-1,-2", "-29999984,29999983,-3749998,3749997"})
    void roundsDownIntoTheCorrespondingNetherBlock(int x, int z, int expectedX, int expectedZ) {
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(world.getCoordinateScale()).thenReturn(1.0);
        assertEquals("Nether estimate\nX " + expectedX + " · Z " + expectedZ, reading(x, z));
    }

    @Test
    void multipliesFromTheNetherAndWarnsBeyondTheDefaultOverworldBorder() {
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
        when(world.getCoordinateScale()).thenReturn(8.0);
        assertEquals("Overworld estimate\nX -8 · Z 16", reading(-1, 2));
        assertEquals("Overworld estimate\nX -29999984 · Z 29999976", reading(-3749998, 3749997));
        assertTrue(reading(3749998, 0).contains("outside"));
        assertTrue(reading(0, -3749999).contains("outside"));
        verify(world, never()).getWorldBorder();
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    private String reading(int x, int z) {
        return PlainTextComponentSerializer.plainText().serialize(PortalEstimates.reading(world, x, z));
    }

    @ParameterizedTest
    @CsvSource({"NORMAL,2", "NETHER,1", "THE_END,1", "CUSTOM,8"})
    void ignoresOtherDimensionsAndCustomScales(World.Environment environment, double scale) {
        when(world.getEnvironment()).thenReturn(environment);
        when(world.getCoordinateScale()).thenReturn(scale);
        assertNull(PortalEstimates.reading(world, 10, 10));
    }

    @ParameterizedTest
    @CsvSource({"-1,∞", "0,none shown", "-50,none shown", "1,<1s", "19,<1s", "20,1s", "39,1s", "1212,1m 0s"})
    void portalGearShowsVisibleFireResistanceWithoutRoundingUp(int ticks, String time) {
        var text = PortalEstimates.gear(new ItemStack[4], ticks);
        assertEquals("Piglins · No matching armor\nFire Resistance · " + time,
                PlainTextComponentSerializer.plainText().serialize(text));
    }

    @Test
    void aVisibleTaggedPieceCountsEvenWithOtherArmorHidden() {
        var boots = mock(ItemStack.class);
        var helmet = mock(ItemStack.class);
        var empty = mock(ItemStack.class);
        when(empty.isEmpty()).thenReturn(true);
        when(helmet.getType()).thenReturn(Material.GOLDEN_HELMET);
        when(boots.getType()).thenReturn(Material.LEATHER_BOOTS);
        var armor = new ItemStack[]{boots, null, empty, helmet};
        var plain = PlainTextComponentSerializer.plainText();
        try (var items = mockStatic(ItemComponents.class)) {
            items.when(() -> ItemComponents.piglinArmor(Material.GOLDEN_HELMET)).thenReturn(true);
            items.when(() -> ItemComponents.hidesName(boots)).thenReturn(true);
            assertTrue(plain.serialize(PortalEstimates.gear(armor, 0)).startsWith("Piglins · Armor recognized\n"));
            items.when(() -> ItemComponents.hidesName(helmet)).thenReturn(true);
            assertTrue(plain.serialize(PortalEstimates.gear(armor, 0)).startsWith("Piglins · Hidden armor\n"));
            items.verify(() -> ItemComponents.piglinArmor(Material.GOLDEN_HELMET));
            items.verify(() -> ItemComponents.piglinArmor(Material.LEATHER_BOOTS), never());
            verify(empty, never()).getType();
        }
    }

    @Test
    void onlyTracesForFlintAndSteelAndLeavesOtherBlocksAlone() {
        var player = mock(Player.class);
        var held = mock(ItemStack.class);
        var labels = mock(ActivityLabels.class);
        var tool = new PortalEstimates(labels);
        when(held.getType()).thenReturn(Material.FLINT, Material.FLINT_AND_STEEL);
        tool.inspect(player, held);
        verifyNoInteractions(player);
        when(player.getEyeLocation()).thenReturn(new Location(world, 3, 62, 3));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.CRYING_OBSIDIAN);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(null, new RayTraceResult(new Vector(3, 62, 7), block, BlockFace.NORTH));
        try (var items = mockStatic(ItemComponents.class)) {
            tool.inspect(player, held);
            tool.inspect(player, held);
            items.verify(() -> ItemComponents.portalFrame(Material.CRYING_OBSIDIAN));
        }
        verify(block).getType();
        verify(block, never()).setType(any());
        verify(world, never()).getEnvironment();
        verifyNoInteractions(labels);
    }
}
