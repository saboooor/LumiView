package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FroglightsTest {
    @ParameterizedTest
    @CsvSource({"temperate,OCHRE_FROGLIGHT,Temperate frog · Ochre froglight",
            "warm,PEARLESCENT_FROGLIGHT,Warm frog · Pearlescent froglight",
            "cold,VERDANT_FROGLIGHT,Cold frog · Verdant froglight"})
    void onlyTheMatchingFroglightConfirmsTheSample(String variant, Material match, String name) {
        var key = Key.key("minecraft", variant);
        assertEquals(Component.text(name, NamedTextColor.AQUA), Froglights.color(key, Material.MAGMA_CREAM));
        for (var sample : List.of(Material.OCHRE_FROGLIGHT, Material.VERDANT_FROGLIGHT, Material.PEARLESCENT_FROGLIGHT)) {
            assertTrue(Froglights.tool(sample));
            assertEquals(sample == match ? Component.text(name + " · Match", NamedTextColor.GREEN)
                    : Component.text(name + " · Different light", NamedTextColor.YELLOW), Froglights.color(key, sample));
        }
        assertEquals(Component.text("Custom frog · Unknown froglight", NamedTextColor.GRAY),
                Froglights.color(Key.key("custom", variant), match));
    }

    @Test
    void onlySizeOneIsSmallEnough() {
        assertEquals(Component.text("Magma cube · Size 1 · Small enough for frogs", NamedTextColor.GREEN), Froglights.size(1));
        for (int size : List.of(0, 2, 3, 4, 127)) {
            assertEquals(Component.text("Magma cube · Size " + size + " · Frogs need size 1", NamedTextColor.YELLOW),
                    Froglights.size(size));
        }
    }
}
