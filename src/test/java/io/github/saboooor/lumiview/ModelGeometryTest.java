package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.bukkit.DyeColor;
import org.bukkit.Material;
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
