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
import org.bukkit.map.MapView;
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

    @ParameterizedTest
    @CsvSource({"CLOSEST,128,0,1 right", "CLOSE,-256,0,1 left", "NORMAL,0,1024,2 down",
            "FAR,0,-3072,3 up", "FARTHEST,4096,-6144,2 right · 3 up", "CLOSEST,-384,128,3 left · 1 down",
            "NORMAL,0,0,Both maps cover the same area", "NORMAL,511,0,Map edges don’t line up",
            "CLOSEST,0,-129,Map edges don’t line up"})
    void placesTheOffhandPanelRelativeToTheMainMap(MapView.Scale scale, int dx, int dz, String expected) {
        var main = mock(MapView.class);
        var off = mock(MapView.class);
        when(main.getScale()).thenReturn(scale);
        when(off.getScale()).thenReturn(scale);
        when(main.getCenterX()).thenReturn(-320);
        when(main.getCenterZ()).thenReturn(192);
        when(off.getCenterX()).thenReturn(-320 + dx);
        when(off.getCenterZ()).thenReturn(192 + dz);
        String detail = expected.startsWith("Map") || expected.startsWith("Both") ? expected : "Offhand map · " + expected;
        assertEquals("Map wall · North up\n" + detail,
                PlainTextComponentSerializer.plainText().serialize(MapPlanning.wall(main, off)));
    }

    @Test
    void comparesScaleBeforeCoordinatesAndKeepsLargeOffsets() {
        var main = mock(MapView.class);
        var off = mock(MapView.class);
        when(main.getScale()).thenReturn(MapView.Scale.CLOSEST);
        when(off.getScale()).thenReturn(MapView.Scale.FARTHEST, MapView.Scale.CLOSEST);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(MapPlanning.wall(main, off)).endsWith("Match scales · Main 0/4 · Offhand 4/4"));
        verify(main, never()).getCenterX();
        verify(off, never()).getCenterZ();
        when(main.getCenterX()).thenReturn(Integer.MIN_VALUE);
        when(off.getCenterX()).thenReturn(Integer.MAX_VALUE - 127);
        assertTrue(plain.serialize(MapPlanning.wall(main, off)).endsWith("33554431 right"));
        assertTrue(plain.serialize(MapPlanning.wall(off, main)).endsWith("33554431 left"));
    }

    @Test
    void concealedItemsUnrelatedModifiersAndUnsentSurfacesGiveNoReading() {
        var labels = mock(ActivityLabels.class);
        var tool = new MapPlanning(labels);
        var inventory = mock(PlayerInventory.class);
        var player = mock(Player.class);
        var map = mock(ItemStack.class);
        when(map.getType()).thenReturn(Material.MAP);
        components.when(() -> ItemComponents.hidesName(map)).thenReturn(true, false);
        tool.inspect(player, map);
        verifyNoInteractions(player);
        var offhand = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(map.getType()).thenReturn(Material.FILLED_MAP);
        when(offhand.getType()).thenReturn(Material.PAPER);
        tool.inspect(player, map);
        when(map.getType()).thenReturn(Material.MAP);
        when(offhand.getType()).thenReturn(Material.GLASS_PANE, Material.PAPER);
        tool.inspect(player, map);
        verify(player, never()).getEyeLocation();
        var world = mock(World.class);
        when(player.getEyeLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        tool.inspect(player, map);
        verify(player).isChunkSent(0L);
        when(map.getType()).thenReturn(Material.FILLED_MAP);
        when(offhand.getType()).thenReturn(Material.FILLED_MAP);
        tool.inspect(player, map);
        verify(player, never()).getServer();
        components.verify(() -> ItemComponents.visibleMapId(map), never());
        verifyNoInteractions(labels);
        verify(map, never()).setAmount(anyInt());
        verify(offhand, never()).setAmount(anyInt());
    }
}
