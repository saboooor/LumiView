package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ModelGeometryTest {
    @Test
    void bookGeometryIsSharedByCoverAndCannotBeMutated() {
        var book = BookModel.parts(Material.BOOK);
        assertSame(book, BookModel.parts(Material.BOOK));
        assertNotEquals(book, BookModel.parts(Material.WRITTEN_BOOK));
        assertNotEquals(book, BookModel.parts(Material.ENCHANTED_BOOK));
        assertThrows(UnsupportedOperationException.class, book::clear);
    }

    @Test
    void toolSpritesLieFlatWithinTheirTargetsAtEveryFacing() {
        for (int angle = 0; angle < 360; angle += 90) {
            var matrix = ToolModel.transform(angle);
            for (float x : new float[]{-.5f, .5f}) {
                for (float y : new float[]{-.5f, .5f}) {
                    for (float depth : new float[]{-.03125f, .03125f}) {
                        Vector3f corner = matrix.transformPosition(new Vector3f(x, y, depth));
                        assertTrue(corner.y > 0 && corner.y < ToolModel.HEIGHT);
                        assertTrue(Math.abs(corner.x) <= ToolModel.WIDTH / 2);
                        assertTrue(Math.abs(corner.z) <= ToolModel.WIDTH / 2);
                    }
                }
            }
        }
    }

    @Test
    void treasurePartsStayInsideTheirOwnHitboxAtAnyRotation() {
        for (Material type : List.of(Material.COPPER_INGOT, Material.IRON_INGOT, Material.GOLD_INGOT,
                Material.NETHERITE_INGOT, Material.DIAMOND, Material.EMERALD, Material.LAPIS_LAZULI,
                Material.QUARTZ, Material.AMETHYST_SHARD)) {
            var parts = TreasureModel.parts(type);
            assertSame(parts, TreasureModel.parts(type));
            assertTrue(parts.size() <= 5);
            assertEquals(0, parts.getFirst().y());
            assertTrue(TreasureModel.targetHeight(type) <= TreasureModel.HEIGHT + .00001);
            for (var part : parts) {
                assertTrue(part.y() >= 0 && part.y() + part.height() <= TreasureModel.targetHeight(type));
                // The furthest corner sweeps a circle when turning.
                float x = Math.max(Math.abs(part.x()), Math.abs(part.x() + part.width()));
                float z = Math.max(Math.abs(part.z()), Math.abs(part.z() + part.depth()));
                assertTrue(Math.hypot(x, z) <= TreasureModel.WIDTH / 2);
            }
        }
    }

    @Test
    void sampleCubesUseTheChosenMaterialAndStayWithinTheRotatingTarget() {
        for (Material type : List.of(Material.CHERRY_PLANKS, Material.LIGHT_BLUE_WOOL, Material.BROWN_GLAZED_TERRACOTTA,
                Material.GREEN_STAINED_GLASS, Material.LIME_CONCRETE_POWDER, Material.SULFUR_BRICKS, Material.QUARTZ_BRICKS,
                Material.DEEPSLATE_REDSTONE_ORE, Material.STRIPPED_OAK_LOG, Material.WARPED_STEM, Material.ANCIENT_DEBRIS,
                Material.STONE, Material.COBBLESTONE, Material.POLISHED_DIORITE, Material.DEEPSLATE_TILES,
                Material.CHISELED_TUFF, Material.CUT_RED_SANDSTONE, Material.CHISELED_CINNABAR, Material.SMOOTH_BASALT,
                Material.CHISELED_QUARTZ_BLOCK, Material.OBSIDIAN, Material.PRISMARINE, Material.PURPUR_PILLAR)) {
            var parts = SampleModel.parts(type);
            assertNotNull(parts, type.name());
            assertSame(parts, SampleModel.parts(type));
            assertEquals(1, parts.size());
            var cube = parts.getFirst();
            assertEquals(type, cube.material());
            assertEquals(0, cube.y());
            assertEquals(SampleModel.SIZE, cube.height());
            assertTrue(Math.hypot(cube.width(), cube.depth()) <= SampleModel.WIDTH + .00001);
        }
        for (Material type : List.of(Material.CHEST, Material.INFESTED_STONE_BRICKS, Material.CYAN_BED,
                Material.CYAN_STAINED_GLASS_PANE, Material.OAK_SLAB, Material.JUNGLE_STAIRS, Material.BRICK,
                Material.STONE_SLAB, Material.INFESTED_STONE, Material.POINTED_DRIPSTONE, Material.LODESTONE)) {
            assertNull(SampleModel.parts(type));
        }
    }

    @Test
    void tabletopPlantsUseCenteredPottedVariantsOfRealPlants() {
        int variants = 0;
        for (var pot : Material.values()) {
            if (!pot.name().startsWith("POTTED_")) continue;
            var plant = Material.valueOf(pot.name().substring("POTTED_".length()).replace("AZALEA_BUSH", "AZALEA"));
            var parts = PlantModel.parts(plant);
            assertEquals(1, parts.size());
            var model = parts.getFirst();
            assertEquals(pot, model.material());
            assertEquals(0, model.y());
            assertEquals(0, model.x() + model.width() / 2);
            assertEquals(0, model.z() + model.depth() / 2);
            assertEquals(PlantModel.SIZE, model.height());
            variants++;
        }
        assertTrue(variants >= 39);
        for (var type : List.of(Material.FLOWER_POT, Material.SUNFLOWER, Material.POTTED_POPPY, Material.WHEAT_SEEDS)) {
            assertNull(PlantModel.parts(type));
        }
    }

    @Test
    void allStandingLanternsUseOneCenteredBlockWithRoomForTheBaseAndHandle() {
        int count = 0;
        for (var type : Material.values()) {
            var parts = LanternModel.parts(type);
            boolean lantern = type == Material.LANTERN || type == Material.SOUL_LANTERN
                    || type.name().endsWith("COPPER_LANTERN");
            if (!lantern) {
                assertNull(parts, type.name());
                continue;
            }
            assertEquals(1, parts.size());
            var part = parts.getFirst();
            assertEquals(type, part.material());
            assertEquals(0, part.y());
            assertEquals(0, part.x() + part.width() / 2);
            assertEquals(0, part.z() + part.depth() / 2);
            assertTrue(Math.hypot(part.width(), part.depth()) * 6 / 16 <= LanternModel.WIDTH);
            assertTrue(part.height() * 10 / 16 <= LanternModel.HEIGHT);
            count++;
        }
        assertEquals(10, count);
    }

    @Test
    void miniatureAndTreasurePickupTargetsAreSeparateAndWithinTheSupport() {
        float width = Math.max(PlantModel.SIZE, Math.max(SampleModel.WIDTH, TreasureModel.WIDTH));
        for (int count = 1; count <= PlacedStack.MAX_ITEMS; count++) {
            for (int i = 0; i < count; i++) {
                var position = TreasureModel.offset(count, i);
                assertTrue(Math.abs(position.x()) + width / 2 <= .5);
                assertTrue(Math.abs(position.z()) + width / 2 <= .5);
                for (int j = 0; j < i; j++) {
                    var other = TreasureModel.offset(count, j);
                    assertTrue(Math.abs(position.x() - other.x()) > width
                            || Math.abs(position.z() - other.z()) > width);
                }
            }
        }
    }

    @Test
    void sharesBottleGeometryWithoutMixingShapesOrLiquidColors() {
        for (var type : List.of(Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION)) {
            for (DyeColor dye : DyeColor.values()) {
                var liquid = PotionModel.closestLiquid(dye.getColor());
                var parts = PotionModel.parts(type, liquid);
                assertSame(parts, PotionModel.parts(type, liquid));
                assertTrue(parts.stream().anyMatch(part -> part.material() == liquid));
            }
        }
        var potion = PotionModel.parts(Material.POTION, Material.RED_STAINED_GLASS);
        assertNotEquals(potion, PotionModel.parts(Material.SPLASH_POTION, Material.RED_STAINED_GLASS));
        assertNotEquals(potion, PotionModel.parts(Material.POTION, Material.GREEN_STAINED_GLASS));
        assertThrows(UnsupportedOperationException.class, potion::clear);
    }
}
