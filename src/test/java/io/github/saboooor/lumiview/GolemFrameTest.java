package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GolemFrameTest extends ItemComponentFixture {
    private record Offset(int x, int y, int z) {}

    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final Block neck = mock(Block.class);
    private final Location eye = new Location(world, .5, 65, -3);
    private final Location origin = new Location(world, 0, 64, 0);
    private final Map<Offset, Material> blocks = new HashMap<>();
    private final Set<Offset> visited = new HashSet<>();
    private final Map<Location, Color> dots = new HashMap<>();

    @BeforeEach
    void setup() {
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(eye);
        when(neck.getWorld()).thenReturn(world);
        when(neck.getY()).thenReturn(64);
        when(neck.getLocation()).thenAnswer(call -> origin.clone());
        when(neck.getRelative(anyInt(), anyInt(), anyInt())).thenAnswer(call -> {
            var offset = new Offset(call.getArgument(0), call.getArgument(1), call.getArgument(2));
            assertTrue(visited.add(offset), "Duplicate frame read " + offset);
            var block = mock(Block.class);
            var type = blocks.getOrDefault(offset, Material.AIR);
            when(block.getType()).thenReturn(type);
            when(block.isEmpty()).thenReturn(type == Material.AIR);
            when(block.getLocation()).thenAnswer(c -> origin.clone().add(offset.x, offset.y, offset.z));
            return block;
        });
        doAnswer(call -> {
            Location point = call.getArgument(1);
            Particle.DustOptions dust = call.getArgument(7);
            assertNull(dots.put(point, dust.getColor()));
            return null;
        }).when(player).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    private String check(Material material) {
        return PlainTextComponentSerializer.plainText().serialize(GolemFrame.check(player, eye, neck, material));
    }

    @Test
    void anEmptyFrameFacesTheBuilderAndMarksBothArmsTheBaseAndTheHead() {
        assertEquals("Iron golem E–W · Add 3 iron", check(Material.IRON_BLOCK));
        assertEquals(14, visited.size());
        assertEquals(Map.of(origin.clone().add(-.5, .5, .5), Color.AQUA,
                origin.clone().add(1.5, .5, .5), Color.AQUA,
                origin.clone().add(.5, -.5, .5), Color.AQUA,
                origin.clone().add(.5, 1.5, .5), Color.ORANGE), dots);
    }

    @Test
    void completeArmsWinEvenWhenSeenFromTheSide() {
        for (int z : List.of(-1, 1)) blocks.put(new Offset(0, 0, z), Material.IRON_BLOCK);
        blocks.put(new Offset(0, -1, 0), Material.IRON_BLOCK);
        blocks.put(new Offset(-1, 1, 0), Material.STONE);
        assertEquals("Iron golem N–S · Frame ready · Place head on top", check(Material.IRON_BLOCK));
        assertEquals(Map.of(origin.clone().add(.5, 1.5, .5), Color.ORANGE), dots);
    }

    @Test
    void replacingABlockNeedsBothRemovalAndMaterialAndCornersMustBeAir() {
        for (int x : List.of(-1, 1)) blocks.put(new Offset(x, 0, 0), Material.IRON_BLOCK);
        blocks.put(new Offset(-1, 1, 0), Material.SHORT_GRASS);
        blocks.put(new Offset(0, -1, 0), Material.STONE);
        blocks.put(new Offset(0, 1, 0), Material.GLASS);
        assertEquals("Iron golem E–W · Add 1 iron · Clear 3", check(Material.IRON_BLOCK));
        assertEquals(3, dots.size());
        assertTrue(dots.values().stream().allMatch(Color.RED::equals));
        assertTrue(dots.keySet().stream().allMatch(point -> point.getZ() < 0));
    }

    @Test
    void snowChecksOnlyTheCenterColumn() {
        blocks.put(new Offset(0, -1, 0), Material.SNOW);
        assertEquals("Snow golem · Add 1 snow · Clear 1", check(Material.SNOW_BLOCK));
        assertEquals(Set.of(new Offset(0, 1, 0), new Offset(0, -1, 0)), visited);
        assertEquals(Set.of(Color.RED, Color.ORANGE), new HashSet<>(dots.values()));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"CARVED_PUMPKIN", "JACK_O_LANTERN"})
    void bothHeadsCheckCopperWithoutPlacingItOrInspectingBelow(Material type) {
        var held = mock(ItemStack.class);
        when(held.getType()).thenReturn(type);
        when(neck.getType()).thenReturn(Material.WAXED_OXIDIZED_COPPER);
        components.when(() -> ItemComponents.copperBlock(Material.WAXED_OXIDIZED_COPPER)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(origin.toVector(), neck, BlockFace.NORTH));
        var labels = new MobLabels(mock(PacketHolograms.Sender.class), true, false);
        labels.inspect(player, held);
        verify(player).sendActionBar(Component.text("Copper golem · Frame ready · Place head on top", NamedTextColor.GREEN));
        assertEquals(Set.of(new Offset(0, 1, 0)), visited);
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
        labels.inspect(player, held);
        verify(player).getEyeLocation();
        verify(neck, never()).setType(any());
        verify(held, never()).setAmount(anyInt());
    }

    @Test
    void missingChunksAndWorldHeightLimitsStopBeforeReadingAnyNeighbors() {
        when(player.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(false);
        assertTrue(check(Material.IRON_BLOCK).contains("Move closer"));
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(0, -1)).thenReturn(false);
        assertTrue(check(Material.IRON_BLOCK).contains("Move closer"));
        when(neck.getY()).thenReturn(319, -64);
        assertTrue(check(Material.COPPER_BLOCK).contains("height"));
        assertTrue(check(Material.SNOW_BLOCK).contains("height"));
        assertTrue(visited.isEmpty() && dots.isEmpty());
    }
}
