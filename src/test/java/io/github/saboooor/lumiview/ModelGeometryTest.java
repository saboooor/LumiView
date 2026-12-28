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
    void treasurePickupTargetsAreSeparateAndWithinTheSupport() {
        for (int count = 1; count <= PlacedStack.MAX_TREASURES; count++) {
            for (int i = 0; i < count; i++) {
                var position = TreasureModel.offset(count, i);
                assertTrue(Math.abs(position.x()) + TreasureModel.WIDTH / 2 <= .5);
                assertTrue(Math.abs(position.z()) + TreasureModel.WIDTH / 2 <= .5);
                for (int j = 0; j < i; j++) {
                    var other = TreasureModel.offset(count, j);
                    assertTrue(Math.abs(position.x() - other.x()) > TreasureModel.WIDTH
                            || Math.abs(position.z() - other.z()) > TreasureModel.WIDTH);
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
