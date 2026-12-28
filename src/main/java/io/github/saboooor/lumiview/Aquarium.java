package io.github.saboooor.lumiview;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.DyeColor;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Salmon;
import org.bukkit.entity.TropicalFish;

/** Identify visible aquarium inhabitants without reading their names or catching them. */
final class Aquarium {
    private Aquarium() {}

    static void identify(Player viewer) {
        var hit = Sightline.matchingEntity(viewer, 6, entity -> entity instanceof TropicalFish
                || entity instanceof Axolotl || entity instanceof Salmon);
        if (!(hit instanceof LivingEntity animal) || MobLabels.visiblePoint(viewer, animal) == null) return;
        var reading = switch (animal) {
            case TropicalFish fish -> tropical(fish);
            case Axolotl axolotl -> variant("Axolotl", axolotl.getVariant());
            case Salmon salmon -> variant("Salmon", salmon.getVariant());
            default -> null;
        };
        if (reading != null) viewer.sendActionBar(reading);
    }

    private static Component variant(String species, Enum<?> variant) {
        String name = variant.name().toLowerCase(Locale.ROOT);
        return Component.text(species + " · " + name, NamedTextColor.AQUA);
    }

    static Component tropical(TropicalFish fish) {
        var pattern = fish.getPattern();
        var body = fish.getBodyColor();
        var markings = fish.getPatternColor();
        if (pattern == null || body == null || markings == null) return null;
        var title = ItemComponents.fishName(pattern, body, markings);
        if (title == null) return null;
        return Component.empty().append(title).append(Component.text(" · Body ", NamedTextColor.GOLD)).append(swatch(body))
                .append(Component.text(" · Markings ", NamedTextColor.GOLD)).append(swatch(markings));
    }

    private static Component swatch(DyeColor color) {
        String key = "color.minecraft." + color.name().toLowerCase(Locale.ROOT);
        return Component.text("■ ", TextColor.color(color.getColor().asRGB()))
                .append(Component.translatable(key, NamedTextColor.WHITE));
    }
}
