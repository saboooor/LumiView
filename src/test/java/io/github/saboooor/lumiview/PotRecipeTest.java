package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PotRecipeTest {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final PotRecipe tool = new PotRecipe(labels);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final DecoratedPot pot = mock(DecoratedPot.class);
    private final ItemStack brush = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(brush.getType()).thenReturn(Material.BRUSH);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 2));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(1, 65, 5), block, BlockFace.NORTH));
        when(block.getType()).thenReturn(Material.DECORATED_POT);
        when(block.getState(false)).thenReturn(pot);
    }

    private void sherd(Side side, String key) {
        var item = mock(Material.class);
        when(item.translationKey()).thenReturn("item.minecraft." + key);
        when(pot.getSherd(side)).thenReturn(item);
    }

    @Test
    void reportsTheCraftingGridInOrderWithoutReadingContentsOrDisturbingLoot() {
        sherd(Side.LEFT, "brick");
        sherd(Side.RIGHT, "prize_pottery_sherd");
        sherd(Side.FRONT, "heart_pottery_sherd");
        sherd(Side.BACK, "archer_pottery_sherd");
        tool.inspect(player, brush);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(eq(player), eq(new Location(world, 1, 65, 4.9)), text.capture(), eq(100));
        assertEquals(List.of("item.minecraft.archer_pottery_sherd", "item.minecraft.brick",
                "item.minecraft.prize_pottery_sherd", "item.minecraft.heart_pottery_sherd"),
                text.getValue().children().stream().map(line -> (TranslatableComponent) line.children().getLast())
                        .map(TranslatableComponent::key).toList());
        verify(pot, never()).getInventory();
        verify(pot, never()).getSnapshotInventory();
        verify(pot, never()).getLootTable();
        verify(pot, never()).update();
        verify(brush, never()).setItemMeta(any());
    }

    @Test
    void ignoresOtherItemsUnsentBlocksAndNonPots() {
        when(brush.getType()).thenReturn(Material.FEATHER, Material.BRUSH);
        tool.inspect(player, brush);
        verify(player, never()).getEyeLocation();
        when(player.isChunkSent(0L)).thenReturn(false, true);
        tool.inspect(player, brush);
        when(block.getType()).thenReturn(Material.FLOWER_POT);
        tool.inspect(player, brush);
        verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verify(block, never()).getState(false);
        verifyNoInteractions(labels, pot);
    }
}
