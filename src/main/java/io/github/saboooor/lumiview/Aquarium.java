package io.github.saboooor.lumiview;

import java.util.Locale;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Salmon;
import org.bukkit.entity.TropicalFish;
import org.bukkit.inventory.ItemStack;

/** Identify visible aquarium inhabitants without reading their names or catching them. */
final class Aquarium {
    private Aquarium() {}

    static boolean tool(Material type) {
        return type == Material.NAME_TAG || type == Material.TROPICAL_FISH_BUCKET
                || type == Material.AXOLOTL_BUCKET || type == Material.SALMON_BUCKET;
    }

    static void inspect(Player viewer, ItemStack held) {
        var hit = Sightline.matchingEntity(viewer, 6, entity -> entity instanceof TropicalFish
                || entity instanceof Axolotl || entity instanceof Salmon);
        if (!(hit instanceof LivingEntity animal) || MobLabels.visiblePoint(viewer, animal) == null) return;
        boolean tag = held.getType() == Material.NAME_TAG;
        var reading = switch (animal) {
            case TropicalFish fish when tag || held.getType() == Material.TROPICAL_FISH_BUCKET ->
                    tropical(fish, tag ? null : held);
            case Axolotl axolotl when tag || held.getType() == Material.AXOLOTL_BUCKET ->
                    variant("Axolotl", axolotl.getVariant(), tag ? null : held);
            case Salmon salmon when tag || held.getType() == Material.SALMON_BUCKET ->
                    variant("Salmon", salmon.getVariant(), tag ? null : held);
            default -> null;
        };
        if (reading != null) viewer.sendActionBar(reading);
    }

    private static Component variant(String species, Enum<?> variant, ItemStack bucket) {
        String name = variant.name().toLowerCase(Locale.ROOT);
        if (bucket == null) return Component.text(species + " · " + name, NamedTextColor.AQUA);
        var sample = ItemComponents.bucketVariant(bucket);
        if (sample == null) return null;
        if (sample == variant) return Component.text(species + " · Both " + name, NamedTextColor.GREEN);
        return Component.text("Bucket · " + sample.name().toLowerCase(Locale.ROOT) + " / " + species + " · " + name,
                NamedTextColor.YELLOW);
    }

    record Fish(TropicalFish.Pattern pattern, DyeColor body, DyeColor markings) {
        Component compare(Fish caught) {
            if (caught == null) return null;
            var differences = new StringJoiner(", ");
            if (pattern != caught.pattern()) differences.add("pattern");
            if (body != caught.body()) differences.add("body color");
            if (markings != caught.markings()) differences.add("marking color");
            return differences.length() == 0 ? Component.text("Same pattern and colors", NamedTextColor.GREEN)
                    : Component.text("Different · " + differences, NamedTextColor.YELLOW);
        }
    }

    static Component tropical(TropicalFish fish, ItemStack bucket) {
        var pattern = fish.getPattern();
        var body = fish.getBodyColor();
        var markings = fish.getPatternColor();
        if (pattern == null || body == null || markings == null) return null;
        if (bucket != null) return new Fish(pattern, body, markings).compare(ItemComponents.fishBucket(bucket));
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
