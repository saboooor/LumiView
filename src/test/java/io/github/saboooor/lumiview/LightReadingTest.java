package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class LightReadingTest {
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final ItemStack held = mock(ItemStack.class);
    private final Block surface = mock(Block.class), cell = mock(Block.class);
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final LightReading tool = new LightReading(labels);
    private final Location eye = new Location(world, 1, 65, 3);

    @BeforeEach
    void setup() {
        when(held.getType()).thenReturn(Material.TORCH);
        when(player.getEyeLocation()).thenReturn(eye);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.getBlockAt(any(Location.class))).thenReturn(cell);
    }

    private void aim(BlockFace face, double x, double y) {
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(x, y, 3), surface, face));
    }

    @ParameterizedTest
    @CsvSource({"TORCH,UP,64,64", "SOUL_TORCH,DOWN,66,65", "COPPER_TORCH,UP,64.5,64", "TORCH,DOWN,66.5,66"})
    void samplesJustOutsideFullBlocksAndSlabs(Material torch, BlockFace face, double y, int expectedY) {
        when(held.getType()).thenReturn(torch);
        aim(face, 1, y);
        when(cell.getLightLevel()).thenReturn((byte) 9);
        when(cell.getLightFromBlocks()).thenReturn((byte) 7);
        when(cell.getLightFromSky()).thenReturn((byte) 15);
        tool.inspect(player, held);
        var sampled = ArgumentCaptor.forClass(Location.class);
        verify(world).getBlockAt(sampled.capture());
        assertEquals(expectedY, sampled.getValue().getBlockY());
        verify(surface, never()).getLightLevel();
        verify(labels).showInspection(player, Sightline.label(new Location(world, 1, y, 3), face),
                Component.text("Light now · 9/15", NamedTextColor.GOLD).append(Component.newline())
                        .append(Component.text("Block 7 · Sky 15", NamedTextColor.WHITE)));
        verify(held, never()).setAmount(anyInt());
    }

    @Test
    void respectsChunkBoundariesOnTheNearSideOfAWall() {
        aim(BlockFace.WEST, 0, 65);
        tool.inspect(player, held);
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        tool.inspect(player, held);
        verify(world, never()).getBlockAt(any(Location.class));
        verifyNoInteractions(labels);
        when(player.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        tool.inspect(player, held);
        verify(world).getBlockAt(argThat((Location point) -> point.getBlockX() == -1));
        verify(cell).getLightLevel();
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void ignoresRedstoneTorchesMissesAndTheHeightLimits() {
        when(held.getType()).thenReturn(Material.REDSTONE_TORCH, Material.TORCH);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        tool.inspect(player, held);
        eye.setY(319);
        aim(BlockFace.UP, 1, 320);
        tool.inspect(player, held);
        eye.setY(-63);
        aim(BlockFace.DOWN, 1, -64);
        tool.inspect(player, held);
        verify(world, never()).getBlockAt(any(Location.class));
        verifyNoInteractions(labels);
    }
}
