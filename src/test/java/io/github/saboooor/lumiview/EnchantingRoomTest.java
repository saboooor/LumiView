package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EnchantingRoomTest {
    private record Offset(int x, int y, int z) {}

    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block table = mock(Block.class);
    private final Map<Offset, Material> blocks = new HashMap<>();
    private final Set<Offset> visited = new HashSet<>();
    private final Map<Color, Integer> particles = new HashMap<>();

    @BeforeEach
    void setup() {
        when(table.getWorld()).thenReturn(world);
        when(table.getY()).thenReturn(64);
        when(table.getLocation()).thenAnswer(call -> new Location(world, 0, 64, 0));
        when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(table.getRelative(anyInt(), anyInt(), anyInt())).thenAnswer(call -> {
            var offset = new Offset(call.getArgument(0), call.getArgument(1), call.getArgument(2));
            assertTrue(visited.add(offset), "Duplicate block read " + offset);
            var type = blocks.getOrDefault(offset, Material.AIR);
            var block = mock(Block.class);
            when(block.getType()).thenReturn(type);
            when(block.isEmpty()).thenReturn(type == Material.AIR);
            return block;
        });
        doAnswer(call -> {
            Particle.DustOptions dust = call.getArgument(7);
            particles.merge(dust.getColor(), 1, Integer::sum);
            return null;
        }).when(player).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    private String reading() {
        var text = EnchantingRoom.survey(player, table, type -> type == Material.BOOKSHELF,
                type -> type == Material.AIR || type == Material.WATER);
        return text == null ? null : PlainTextComponentSerializer.plainText().serialize(text);
    }

    private void addRing(int height) {
        for (int i = -2; i <= 2; i++) {
            blocks.put(new Offset(i, height, -2), Material.BOOKSHELF);
            blocks.put(new Offset(i, height, 2), Material.BOOKSHELF);
            blocks.put(new Offset(-2, height, i), Material.BOOKSHELF);
            blocks.put(new Offset(2, height, i), Material.BOOKSHELF);
        }
    }

    @Test
    void countsBothLevelsAndUsesTheServersGapRules() {
        addRing(1);
        blocks.put(new Offset(0, 1, -1), Material.WATER);
        blocks.put(new Offset(2, 1, 0), Material.CHISELED_BOOKSHELF);
        assertEquals("Active bookshelves · 15\nFull power · Level 30", reading());
        assertEquals(Map.of(Color.LIME, 15, Color.AQUA, 16), particles);
        assertEquals(48, visited.size());
        verify(table, never()).getState(anyBoolean());
    }

    @Test
    void sideAndDiagonalBlockersStopBeforeTheOuterRing() {
        addRing(0);
        blocks.put(new Offset(-1, 0, 0), Material.TORCH);
        blocks.put(new Offset(-1, 0, -1), Material.STONE);
        assertEquals("Active bookshelves · 12\n3 more for level 30", reading());
        assertEquals(Map.of(Color.LIME, 12, Color.ORANGE, 2, Color.AQUA, 16), particles);
        for (int z = -2; z <= 1; z++) assertFalse(visited.contains(new Offset(-2, 0, z)));
        assertTrue(visited.contains(new Offset(-2, 0, 2)));
    }

    @Test
    void noPartialReadingsOrParticleHintsAtUnloadedOrUnsentEdges() {
        when(world.isChunkLoaded(-1, -1)).thenReturn(false);
        assertNull(reading());
        when(world.isChunkLoaded(-1, -1)).thenReturn(true);
        when(player.isChunkSent(Chunk.getChunkKey(0, -1))).thenReturn(false);
        assertNull(reading());
        assertTrue(visited.isEmpty());
        assertTrue(particles.isEmpty());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void respectsTheWorldCeilingAndReportsOvercapacity() {
        when(world.getMaxHeight()).thenReturn(65);
        addRing(0);
        addRing(1);
        assertEquals("Active bookshelves · 16\nFull power · Level 30", reading());
        assertTrue(visited.stream().allMatch(offset -> offset.y() == 0));
    }
}
