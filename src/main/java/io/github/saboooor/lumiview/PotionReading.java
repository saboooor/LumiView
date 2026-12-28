package io.github.saboooor.lumiview;

import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/** Compare the listed effects of a group without drinking or throwing a potion. */
final class PotionReading {
    private PotionReading() {}

    static String form(Material type) {
        return switch (type) {
            case POTION -> "Drink";
            case SPLASH_POTION -> "Splash";
            case LINGERING_POTION -> "Lingering";
            default -> null;
        };
    }

    static Component list(List<ItemStack> items) {
        Component result = null;
        for (ItemStack item : items) {
            String kind = form(item.getType());
            if (kind == null) continue;
            var brew = ItemComponents.brew(item);
            if (brew == null) continue;
            if (result == null) result = Component.text("Potion · Listed effects", NamedTextColor.GOLD);
            result = result.appendNewline().append(Component.text(kind + " · ", NamedTextColor.AQUA));
            result = effects(result, brew);
        }
        return result;
    }

    static Component arrows(List<ItemStack> items) {
        Component result = null;
        for (int slot = 0; slot < items.size(); slot++) {
            var item = items.get(slot);
            if (!NoteItems.visible(item)) continue;
            var prefix = Component.text((slot + 1) + " · ", NamedTextColor.AQUA);
            Component line = switch (item.getType()) {
                case ARROW -> prefix.append(Component.text("Plain arrow", NamedTextColor.WHITE));
                case SPECTRAL_ARROW -> prefix.append(effectName("effect.minecraft.glowing", 0)).append(duration(200, 1));
                case TIPPED_ARROW -> {
                    var brew = ItemComponents.brew(item);
                    yield brew == null ? null : effects(prefix, brew);
                }
                default -> null;
            };
            if (line == null) continue;
            if (result == null) result = Component.text("Arrows · Listed effects", NamedTextColor.GOLD);
            result = result.appendNewline().append(line);
        }
        return result;
    }

    private static Component effects(Component result, ItemComponents.Brew brew) {
        var effects = brew.effects();
        if (effects.isEmpty()) return result.append(Component.translatable("effect.none", NamedTextColor.GRAY));
        // Include both effects of Turtle Master, but keep custom brews bounded.
        for (int i = 0; i < Math.min(2, effects.size()); i++) {
            if (i > 0) result = result.appendNewline().append(Component.text("  + ", NamedTextColor.GRAY));
            var effect = effects.get(i);
            result = result.append(effectName(effect.getType().translationKey(), effect.getAmplifier()))
                    .append(duration(effect.getDuration(), brew.scale()));
        }
        if (effects.size() > 2) result = result.append(Component.text(" +" + (effects.size() - 2), NamedTextColor.GRAY));
        return result;
    }

    static Component effectName(String key, int amplifier) {
        Component name = Component.translatable(key, NamedTextColor.WHITE);
        if (amplifier <= 0) return name;
        Component level = Component.translatable("potion.potency." + amplifier, Long.toString(1L + amplifier));
        return Component.translatable("potion.withAmplifier", NamedTextColor.WHITE, name, level);
    }

    static Component duration(int ticks, float scale) {
        if (ticks == PotionEffect.INFINITE_DURATION) return Component.text(" · ∞", NamedTextColor.AQUA);
        // The native tooltip omits brief effects and truncates the scaled time to whole seconds.
        if (ticks <= 20) return Component.empty();
        int seconds = (int) (ticks * scale) / 20;
        String time = seconds >= 3600
                ? String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
        return Component.text(" · " + time, NamedTextColor.AQUA);
    }
}
