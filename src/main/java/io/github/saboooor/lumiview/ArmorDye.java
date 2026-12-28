package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Preview one dye per crafting slot without running crafting events or changing equipment. */
record ArmorDye(ActivityLabels labels) implements SneakInspections.Tool {
    static boolean pigment(Material type) { return type.name().endsWith("_DYE"); }

    static boolean dyeable(Material type) {
        return switch (type) {
            case LEATHER_HELMET, LEATHER_CHESTPLATE, LEATHER_LEGGINGS, LEATHER_BOOTS, LEATHER_HORSE_ARMOR, WOLF_ARMOR -> true;
            default -> false;
        };
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (!pigment(held.getType())) return;
        var armor = player.getInventory().getItemInOffHand();
        if (!dyeable(armor.getType())) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlock().getType() != Material.CRAFTING_TABLE) return;
        var mix = ItemComponents.dyeMix(armor, held);
        if (mix != null) labels.showPrivateText(player, Sightline.label(eye, hit), reading(mix, held.getAmount()), 100);
    }

    static Component reading(ItemComponents.DyeMix mix, int amount) {
        var result = Component.text().color(NamedTextColor.WHITE);
        if (mix.current() == null) result.append(Component.text("Undyed", NamedTextColor.GRAY));
        else {
            result.append(Component.text("Current · "));
            ArmorStyle.swatch(result, mix.current());
        }
        result.appendNewline().append(Component.text("1 dye · "));
        ArmorStyle.swatch(result, mix(mix, 1));
        if (amount > 1 && mix.current() != null) {
            int slots = Math.min(8, amount);
            result.appendNewline().append(Component.text(slots + " dyes · "));
            ArmorStyle.swatch(result, mix(mix, slots));
        }
        return result.build();
    }

    static Color mix(ItemComponents.DyeMix mix, int slots) {
        Color base = mix.current(), dye = mix.pigment();
        if (base == null) return dye;
        // Vanilla truncates RGB averages but retains fractional brightness until the last step.
        int n = slots + 1;
        int red = (base.getRed() + slots * dye.getRed()) / n;
        int green = (base.getGreen() + slots * dye.getGreen()) / n;
        int blue = (base.getBlue() + slots * dye.getBlue()) / n;
        float brightness = (peak(base) + slots * peak(dye)) / (float) n;
        int max = Math.max(red, Math.max(green, blue));
        if (max == 0) return Color.BLACK;
        return Color.fromRGB((int) (red * brightness / max), (int) (green * brightness / max),
                (int) (blue * brightness / max));
    }

    private static int peak(Color color) {
        return Math.max(color.getRed(), Math.max(color.getGreen(), color.getBlue()));
    }
}
