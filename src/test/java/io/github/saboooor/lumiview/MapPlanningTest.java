package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MapPlanningTest extends ItemComponentFixture {
    @ParameterizedTest
    @CsvSource({"0,0,0,0,0,65,64,64,65", "63,-64,0,0,0,1,1,128,128", "-65,64,0,-128,128,1,1,128,128",
            "0,-1,1,64,64,64,192,193,65", "-65,448,2,-320,704,1,1,512,512",
            "-64,959,3,448,448,1024,1024,1,1", "1983,-2112,4,960,-1088,1,1,2048,2048"})
    void countsToTheFirstBlockOfEachNeighbor(int x, int z, int scale, int centerX, int centerZ,
                                            int north, int east, int south, int west) {
        int size = 128 << scale;
        var text = PlainTextComponentSerializer.plainText().serialize(MapPlanning.reading(x, z, scale));
        assertEquals("Map " + scale + "/4 · " + size + " × " + size + "\nCenter X " + centerX + " · Z " + centerZ
                + "\nBlocks to next map\nN " + north + " · E " + east + " · S " + south + " · W " + west, text);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void allZoomLevelsAlignAcrossZeroAndNegativeCoordinates(int level) {
        int size = 128 << level;
        var plain = PlainTextComponentSerializer.plainText();
        for (int tile = -3; tile <= 3; tile++) {
            int west = tile * size - 64;
            String center = "\nCenter X " + (west + size / 2) + " · Z ";
            assertTrue(plain.serialize(MapPlanning.reading(west, 0, level)).contains(center));
            assertTrue(plain.serialize(MapPlanning.reading(west + size - 1, 0, level)).contains(center));
            assertFalse(plain.serialize(MapPlanning.reading(west - 1, 0, level)).contains(center));
            assertFalse(plain.serialize(MapPlanning.reading(west + size, 0, level)).contains(center));
        }
    }

    @Test
    void filledMapsConcealedItemsUnrelatedModifiersAndUnsentSurfacesGiveNoReading() {
        var labels = mock(ActivityLabels.class);
        var tool = new MapPlanning(labels);
        var inventory = mock(PlayerInventory.class);
        var player = mock(Player.class);
        var map = mock(ItemStack.class);
        when(map.getType()).thenReturn(Material.FILLED_MAP, Material.MAP);
        components.when(() -> ItemComponents.hidesName(map)).thenReturn(true, false);
        tool.inspect(player, map);
        tool.inspect(player, map);
        verifyNoInteractions(player);
        var offhand = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.getType()).thenReturn(Material.GLASS_PANE, Material.PAPER);
        tool.inspect(player, map);
        verify(player, never()).getEyeLocation();
        var world = mock(World.class);
        when(player.getEyeLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        tool.inspect(player, map);
        verify(player).isChunkSent(0L);
        verifyNoInteractions(labels);
        verify(map, never()).setAmount(anyInt());
        verify(offhand, never()).setAmount(anyInt());
    }
}
