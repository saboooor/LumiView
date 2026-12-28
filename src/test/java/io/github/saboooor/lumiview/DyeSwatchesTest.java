package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.DyeColor;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DyeSwatchesTest {
    @ParameterizedTest
    @EnumSource(DyeColor.class)
    void reuseEachLocalizedLabelWithoutCarryingOverAnyAppendedText(DyeColor color) {
        String id = color.name().toLowerCase(Locale.ROOT);
        var square = Component.text("■ ", TextColor.color(color.getColor().asRGB()));
        for (var kind : DyeSwatches.values()) {
            String key = switch (kind) {
                case COLOR -> "color.minecraft." + id;
                case DYE -> "item.minecraft." + id + "_dye";
                case WOOL -> "block.minecraft." + id + "_wool";
            };
            var cached = kind.of(color);
            var expected = square.append(Component.translatable(key, NamedTextColor.WHITE));
            assertEquals(expected, cached);
            assertNotEquals(expected, cached.append(Component.text(" marked")));
            assertSame(cached, kind.of(color));
        }
    }
}
