package io.github.saboooor.lumiview;

import java.util.EnumMap;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.DyeColor;

/** Immutable swatches keep the color name, dye item and wool block translations distinct. */
enum DyeSwatches {
    COLOR("color.minecraft.", ""),
    DYE("item.minecraft.", "_dye"),
    WOOL("block.minecraft.", "_wool");

    private final EnumMap<DyeColor, Component> labels = new EnumMap<>(DyeColor.class);

    DyeSwatches(String prefix, String suffix) {
        for (var color : DyeColor.values()) {
            String key = prefix + color.name().toLowerCase(Locale.ROOT) + suffix;
            labels.put(color, Component.text("■ ", TextColor.color(color.getColor().asRGB()))
                    .append(Component.translatable(key, NamedTextColor.WHITE)));
        }
    }

    Component of(DyeColor color) {
        return labels.get(color);
    }
}
