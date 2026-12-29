package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Rotation;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.map.MapView;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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

    @ParameterizedTest
    @CsvSource({
        "EAST,0,0,Move 64 east", "WEST,0,0,Move 65 west", "NORTH,0,0,Move 65 north", "SOUTH,0,0,Move 64 south",
        "NORTH,64,-64,Move 1 west · 1 north", "EAST,192,-66,Move 1 west · 2 south",
        "WEST,-192,-64,Open the empty map here", "SOUTH,63,191,Open the empty map here"
    })
    void guidesToTheNearestBlockInTheSelectedPanel(BlockFace face, int x, int z, String expected) {
        var world = mock(World.class);
        var border = mock(WorldBorder.class);
        when(world.getWorldBorder()).thenReturn(border);
        when(border.isInside(any())).thenReturn(true);
        var player = mock(Player.class);
        when(player.getFacing()).thenReturn(face);
        var map = mock(MapView.class);
        when(map.getScale()).thenReturn(MapView.Scale.CLOSEST);
        var feet = new Location(world, x + .5, 64, z + .5);
        var text = PlainTextComponentSerializer.plainText().serialize(MapPlanning.adjacent(map, player, feet));
        assertEquals("Next panel " + face.name().toLowerCase(Locale.ROOT) + " · Map 0/4\n" + expected
                + "\nKeep the original scale", text);
        assertEquals(new Location(world, x + .5, 64, z + .5), feet);
        verify(world, never()).getChunkAt(anyInt(), anyInt());
        verify(player, never()).getServer();
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void turnsTheHeldMapOffsetWithTheReferenceAndReportsTheNumberOfClicks(Rotation rotation) {
        var reference = mock(MapView.class);
        var held = mock(MapView.class);
        when(reference.getScale()).thenReturn(MapView.Scale.CLOSEST);
        when(held.getScale()).thenReturn(MapView.Scale.CLOSEST);
        when(held.getCenterX()).thenReturn(256);
        when(held.getCenterZ()).thenReturn(-128);
        var panel = MapPlanning.compare(reference, held, rotation);
        int clicks = rotation.ordinal() % 4;
        assertEquals(new int[]{2, 1, -2, -1}[clicks], panel.right());
        assertEquals(new int[]{-1, 2, 1, -2}[clicks], panel.down());
        var text = PlainTextComponentSerializer.plainText().serialize(panel.text());
        assertTrue(text.contains("Held map · "));
        if (clicks == 0) assertTrue(text.contains("North up"));
        else assertTrue(text.endsWith("Rotate new map ×" + clicks));
    }

    @ParameterizedTest
    @CsvSource({"NORTH,3,4.8", "EAST,5.2,3", "SOUTH,7,5.2", "WEST,4.8,7"})
    void projectsTheMarkerToTheViewersRightWithoutRotatingTheReference(BlockFace face, double x, double z) {
        var world = mock(World.class);
        var player = mock(Player.class);
        var frame = mock(ItemFrame.class);
        when(frame.getFacing()).thenReturn(face);
        when(frame.getLocation()).thenAnswer(call -> new Location(world, 5, 65, 5));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        var panel = new MapPlanning.Panel(Component.empty(), 2, 1);
        var eye = new Location(world, 5, 65, 5).add(face.getDirection().multiply(3));
        panel.mark(player, eye, frame);
        verify(player).spawnParticle(eq(Particle.DUST), eq(new Location(world, x, 64, z)), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(frame, never()).setRotation(any());
        verify(frame, never()).setItem(any());
    }

    @Test
    void duplicateMismatchedObstructedAndDistantPanelsNeverProduceAMarker() {
        var world = mock(World.class);
        var player = mock(Player.class);
        var frame = mock(ItemFrame.class);
        var main = mock(MapView.class);
        var off = mock(MapView.class);
        var eye = new Location(world, 5, 66, 9);
        when(main.getScale()).thenReturn(MapView.Scale.CLOSEST);
        when(off.getScale()).thenReturn(MapView.Scale.CLOSE, MapView.Scale.CLOSEST);
        MapPlanning.compare(main, off, Rotation.NONE).mark(player, eye, frame);
        when(off.getCenterX()).thenReturn(0, 120, 1280, 128);
        for (int i = 0; i < 2; i++) MapPlanning.compare(main, off, Rotation.NONE).mark(player, eye, frame);
        verifyNoInteractions(frame);
        when(frame.getFacing()).thenReturn(BlockFace.SOUTH);
        when(frame.getLocation()).thenAnswer(call -> new Location(world, 5, 65, 5));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                .thenReturn(mock(RayTraceResult.class));
        for (int i = 0; i < 2; i++) MapPlanning.compare(main, off, Rotation.NONE).mark(player, eye, frame);
        verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false));
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void reportsTheRequiredZoomAndChecksEachBorderBeforeSuggestingOpeningAMap() {
        var world = mock(World.class);
        var border = mock(WorldBorder.class);
        var personal = mock(WorldBorder.class);
        when(world.getWorldBorder()).thenReturn(border);
        var player = mock(Player.class);
        when(player.getWorldBorder()).thenReturn(personal);
        when(player.getFacing()).thenReturn(BlockFace.EAST);
        var map = mock(MapView.class);
        when(map.getScale()).thenReturn(MapView.Scale.NORMAL);
        when(map.getCenterX()).thenReturn(-320);
        when(map.getCenterZ()).thenReturn(192);
        var feet = new Location(world, -65.2, 68, 450);
        var target = new Location(world, -64, 68, 447);
        var plain = PlainTextComponentSerializer.plainText();
        when(border.isInside(target)).thenReturn(false, true);
        when(personal.isInside(target)).thenReturn(false, true);
        for (int i = 0; i < 2; i++) assertEquals("Next panel is beyond the border",
                plain.serialize(MapPlanning.adjacent(map, player, feet)));
        assertEquals("Next panel east · Map 2/4\nMove 2 east · 3 north\nThen zoom out ×2 · 2 paper",
                plain.serialize(MapPlanning.adjacent(map, player, feet)));
        when(map.getCenterZ()).thenReturn(193);
        assertEquals("Map edges don’t match the standard grid", plain.serialize(MapPlanning.adjacent(map, player, feet)));
        verify(border, times(3)).isInside(any());
        verify(personal, times(2)).isInside(any());
    }

    @Test
    void mapCenterHonorsTheSavedPositionAndBothBordersWithoutInspectingTerrain() {
        var world = mock(World.class);
        var player = mock(Player.class);
        var map = mock(MapView.class);
        var border = mock(WorldBorder.class);
        var personal = mock(WorldBorder.class);
        when(world.getWorldBorder()).thenReturn(border);
        when(player.getWorld()).thenReturn(world);
        when(player.getWorldBorder()).thenReturn(personal);
        when(map.getWorld()).thenReturn(world);
        when(map.getCenterX()).thenReturn(315);
        when(map.getCenterZ()).thenReturn(-642);
        var point = new Location(world, 315, 0, -642);
        when(border.isInside(point)).thenReturn(false, true);
        when(personal.isInside(point)).thenReturn(false, true);
        assertNull(MapPlanning.center(player, map));
        assertNull(MapPlanning.center(player, map));
        assertEquals(point, MapPlanning.center(player, map).target());
        when(map.isVirtual()).thenReturn(true, false);
        assertNull(MapPlanning.center(player, map));
        when(map.getWorld()).thenReturn(mock(World.class));
        assertNull(MapPlanning.center(player, map));
        verify(world, never()).getBlockAt(any(Location.class));
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void mapsWithHiddenOrUnavailableIdsCannotStartGuidance() {
        var viewer = mock(Player.class);
        var map = mock(ItemStack.class);
        var feather = mock(ItemStack.class);
        var inventory = mock(PlayerInventory.class);
        var labels = mock(ActivityLabels.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(feather);
        when(map.getType()).thenReturn(Material.FILLED_MAP);
        when(feather.getType()).thenReturn(Material.FEATHER);
        components.when(() -> ItemComponents.visibleMapId(map)).thenReturn(null);
        var planning = new MapPlanning(labels);
        planning.inspect(viewer, map);
        components.verify(() -> ItemComponents.visibleMapId(map));
        components.when(() -> ItemComponents.hidesName(feather)).thenReturn(true);
        planning.inspect(viewer, map);
        components.verify(() -> ItemComponents.visibleMapId(map));
        verify(viewer, never()).getServer();
        verify(viewer, never()).getEyeLocation();
        verifyNoInteractions(labels);
    }

    @Test
    void hiddenPaperAndEmptyMapsNeverStartAnAdjacentMapOrZoomCheck() {
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var other = mock(ItemStack.class);
        var held = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(other);
        var tool = new MapPlanning(mock(ActivityLabels.class));
        components.when(() -> ItemComponents.hidesName(other)).thenReturn(true);
        when(held.getType()).thenReturn(Material.FILLED_MAP);
        when(other.getType()).thenReturn(Material.MAP);
        tool.inspect(player, held);
        when(held.getType()).thenReturn(Material.MAP);
        when(other.getType()).thenReturn(Material.PAPER);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        verify(other, never()).getAmount();
    }

    @Test
    void measuresFromTheActualSavedCenterAndIndicatesALockedMap() {
        var map = mock(MapView.class);
        when(map.getScale()).thenReturn(MapView.Scale.CLOSE);
        when(map.isLocked()).thenReturn(true);
        when(map.getCenterX()).thenReturn(151);
        when(map.getCenterZ()).thenReturn(-400);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Map 1/4 · 256 × 256 · Locked\nInside · Blocks to leave map\nN 1 · E 256 · S 256 · W 1",
                plain.serialize(MapPlanning.coverage(map, 23, -528)));
        assertTrue(plain.serialize(MapPlanning.coverage(map, 278, -273)).endsWith("N 256 · E 1 · S 1 · W 256"));
        assertTrue(plain.serialize(MapPlanning.coverage(map, 279, -272)).endsWith("1 west · 1 north"));
        assertTrue(plain.serialize(MapPlanning.coverage(map, 22, -529)).endsWith("1 east · 1 south"));
    }

    @ParameterizedTest
    @CsvSource({"-65,0,1 east", "64,63,1 west", "0,-65,1 south", "0,64,1 north",
            "101,-95,38 west · 31 south", "-110,258,46 east · 195 north",
            "-2147483648,2147483647,2147483584 east · 2147483584 north"})
    void givesShortestOffsetsToReturnToCoverage(int x, int z, String expected) {
        var map = mock(MapView.class);
        when(map.getScale()).thenReturn(MapView.Scale.CLOSEST);
        assertEquals("Map 0/4 · 128 × 128\nBlocks to rejoin map\n" + expected,
                PlainTextComponentSerializer.plainText().serialize(MapPlanning.coverage(map, x, z)));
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
        when(offhand.getType()).thenReturn(Material.COMPASS);
        tool.inspect(player, map);
        when(map.getType()).thenReturn(Material.MAP);
        when(offhand.getType()).thenReturn(Material.GLASS_PANE, Material.PAPER);
        tool.inspect(player, map);
        verify(player, never()).getEyeLocation();
        var world = mock(World.class);
        when(player.getEyeLocation()).thenReturn(new Location(world, .5, 64, .5));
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
