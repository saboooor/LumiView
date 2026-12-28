package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.junit.jupiter.api.Test;

class LambColorTest extends ItemComponentFixture {
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @Test
    void onlyWoolBlocksRepresentTheOtherParent() {
        for (var color : DyeColor.values()) {
            assertEquals(color, LambColor.sample(Material.valueOf(color.name() + "_WOOL")));
            assertNull(LambColor.sample(Material.valueOf(color.name() + "_DYE")));
            assertNull(LambColor.sample(Material.valueOf(color.name() + "_CARPET")));
        }
        assertNull(LambColor.sample(Material.AIR));
    }

    @Test
    void noRecipeMeansEitherParentUnlessTheirColorsAlreadyMatch() {
        assertEquals("Lamb · ■ block.minecraft.brown_wool or ■ block.minecraft.cyan_wool · 50/50",
                plain.serialize(LambColor.outcome(DyeColor.BROWN, DyeColor.CYAN, null, null)));
        assertEquals("Lamb · ■ block.minecraft.light_blue_wool",
                plain.serialize(LambColor.outcome(DyeColor.LIGHT_BLUE, DyeColor.LIGHT_BLUE, null, null)));
    }

    @Test
    void onlyMatchingPublicDyeResultsInBothOrdersGiveADefiniteColor() {
        var left = mock(ShapedRecipe.class);
        var right = mock(ShapelessRecipe.class);
        var first = mock(ItemStack.class);
        var second = mock(ItemStack.class);
        when(left.getResult()).thenReturn(first);
        when(right.getResult()).thenReturn(second);
        assertEquals("Lamb color unknown", mix(left, right));
        components.when(() -> ItemComponents.dyePigment(first)).thenReturn(DyeColor.PURPLE.getColor());
        assertEquals("Lamb color unknown", mix(left, right));
        assertEquals("Lamb color unknown", mix(left, null));
        assertEquals("Lamb color unknown", mix(null, right));
        assertEquals("Lamb color unknown", mix(left, mock(Recipe.class)));
        components.when(() -> ItemComponents.dyePigment(second))
                .thenReturn(DyeColor.BLUE.getColor(), DyeColor.PURPLE.getColor());
        assertEquals("Lamb color unknown", mix(left, right));
        assertEquals("Lamb · ■ block.minecraft.purple_wool", mix(left, right));
    }

    private String mix(Recipe forward, Recipe reverse) {
        return plain.serialize(LambColor.outcome(DyeColor.RED, DyeColor.BLUE, forward, reverse));
    }
}
