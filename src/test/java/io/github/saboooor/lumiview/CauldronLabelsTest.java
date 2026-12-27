package io.github.saboooor.lumiview;

import static org.mockito.Mockito.*;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CauldronLabelsTest {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final CauldronLevelChangeEvent event = mock(CauldronLevelChangeEvent.class);
    private final BlockState result = mock(BlockState.class);
    private final Block block = mock(Block.class);
    private final Location key = new Location(mock(World.class), 2, 64, -5);

    @BeforeEach
    void setup() {
        doCallRealMethod().when(labels).onCauldronChange(any());
        when(event.getBlock()).thenReturn(block);
        when(block.getLocation()).thenReturn(key);
        when(event.getNewState()).thenReturn(result);
        when(event.getEntity()).thenReturn(mock(Player.class));
    }

    private void expect(Material material, String text, NamedTextColor color) {
        when(result.getType()).thenReturn(material);
        labels.onCauldronChange(event);
        verify(labels).showText(key, key.clone().add(.5, 1.15, .5), Component.text(text, color), 30);
    }

    @Test
    void readsTheResultingLevelInsteadOfTheOldBlock() {
        Levelled data = mock(Levelled.class);
        when(result.getBlockData()).thenReturn(data);
        when(data.getMaximumLevel()).thenReturn(3);
        when(data.getLevel()).thenReturn(2);
        expect(Material.WATER_CAULDRON, "Water 2/3", NamedTextColor.AQUA);
        when(data.getLevel()).thenReturn(1);
        expect(Material.POWDER_SNOW_CAULDRON, "Powder snow 1/3", NamedTextColor.WHITE);
        verify(block, never()).getBlockData();
        verify(block, never()).getState();
    }

    @Test
    void handlesFullLavaAndDrainingTheLastBottleWithoutLevelData() {
        expect(Material.LAVA_CAULDRON, "Lava · Full", NamedTextColor.GOLD);
        expect(Material.CAULDRON, "Empty", NamedTextColor.GRAY);
        verify(result, never()).getBlockData();
    }

    @Test
    void ignoresNaturalChangesAndUnexpectedResults() {
        when(result.getType()).thenReturn(Material.WATER_CAULDRON, Material.STONE);
        labels.onCauldronChange(event);
        labels.onCauldronChange(event);
        when(event.getEntity()).thenReturn(null);
        when(result.getType()).thenReturn(Material.LAVA_CAULDRON);
        labels.onCauldronChange(event);
        verify(labels, never()).showText(any(), any(), any(), anyInt());
        verify(event, never()).setCancelled(anyBoolean());
    }
}
