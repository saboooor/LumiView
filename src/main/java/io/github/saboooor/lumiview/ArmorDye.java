package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Preview one dye per crafting slot without running crafting events or changing equipment. */
record ArmorDye(ActivityLabels labels, PlacedItems placed, boolean storage) implements SneakInspections.Tool {
    private static final int SLOTS = 8;

    static boolean pigment(Material type) { return type.name().endsWith("_DYE"); }

    static boolean dyeable(Material type) {
        return switch (type) {
            case LEATHER_HELMET, LEATHER_CHESTPLATE, LEATHER_LEGGINGS, LEATHER_BOOTS, LEATHER_HORSE_ARMOR, WOLF_ARMOR -> true;
            default -> false;
        };
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        var type = held.getType();
        if (dyeable(type)) {
            if (placed == null || !player.getInventory().getItemInOffHand().isEmpty()) return;
            var eye = player.getEyeLocation();
            if (!placed.hasNearbyHitboxes(eye, 6)) return;
            var hit = Sightline.trace(player, eye, 6, Interaction.class);
            if (hit == null || !(hit.getHitEntity() instanceof Interaction box)) return;
            var display = placed.displayAt(box);
            if (display == null || !display.dyes()) return;
            var preview = palette(held, display.items());
            if (preview != null) labels.showPrivateText(player, box.getLocation().add(0, 1, 0), preview, 100);
            return;
        }
        boolean packed = storage && CarriedStorage.bundle(type);
        if (!packed && !pigment(type)) return;
        var armor = player.getInventory().getItemInOffHand();
        if (!dyeable(armor.getType())) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        Component preview;
        if (packed) {
            preview = bundle(armor, held);
        } else {
            if (hit.getHitBlock().getType() != Material.CRAFTING_TABLE) return;
            var mix = ItemComponents.dyeMix(armor, held);
            if (mix == null) return;
            preview = reading(mix, held.getAmount());
        }
        if (preview != null) labels.showPrivateText(player, Sightline.label(eye, hit), preview, 100);
    }

    static Component bundle(ItemStack armor, ItemStack bundle) {
        var dyes = CarriedStorage.bundlePieces(bundle, SLOTS);
        if (dyes == null) return null;
        for (var dye : dyes) if (!pigment(dye.getType())) return null;
        return palette(armor, dyes);
    }

    private static TextComponent.Builder current(Color color) {
        var result = Component.text().color(NamedTextColor.WHITE);
        if (color == null) result.append(Component.text("Undyed", NamedTextColor.GRAY));
        else {
            result.append(Component.text("Current · "));
            ArmorStyle.swatch(result, color);
        }
        return result;
    }

    static Component palette(ItemStack armor, List<ItemStack> dyes) {
        if (dyes.isEmpty() || dyes.size() > SLOTS) return null;
        var first = ItemComponents.dyeMix(armor, dyes.getFirst());
        if (first == null) return null;
        var pigments = new ArrayList<Color>(dyes.size());
        pigments.add(first.pigment());
        for (int i = 1; i < dyes.size(); i++) {
            var tint = ItemComponents.dyePigment(dyes.get(i));
            if (tint == null) return null;
            pigments.add(tint);
        }
        var result = current(first.current()).appendNewline()
                .append(Component.text(pigments.size() == 1 ? "1 dye" : pigments.size() + " dyes"));
        for (var tint : pigments) result.append(Component.text(" ■", TextColor.color(tint.asRGB())));
        result.appendNewline().append(Component.text("Mix · "));
        ArmorStyle.swatch(result, mix(first.current(), pigments));
        return result.build();
    }

    static Component reading(ItemComponents.DyeMix mix, int amount) {
        var result = current(mix.current());
        result.appendNewline().append(Component.text("1 dye · "));
        ArmorStyle.swatch(result, mix(mix, 1));
        if (amount > 1 && mix.current() != null) {
            int slots = Math.min(SLOTS, amount);
            result.appendNewline().append(Component.text(slots + " dyes · "));
            ArmorStyle.swatch(result, mix(mix, slots));
        }
        return result.build();
    }

    static Color mix(ItemComponents.DyeMix mix, int slots) {
        return mix(mix.current(), Collections.nCopies(slots, mix.pigment()));
    }

    static Color mix(Color base, List<Color> dyes) {
        int red = 0, green = 0, blue = 0, light = 0;
        if (base != null) {
            red = base.getRed();
            green = base.getGreen();
            blue = base.getBlue();
            light = peak(base);
        }
        for (var dye : dyes) {
            red += dye.getRed();
            green += dye.getGreen();
            blue += dye.getBlue();
            light += peak(dye);
        }
        // Vanilla truncates RGB averages but retains fractional brightness until the last step.
        int n = dyes.size() + (base == null ? 0 : 1);
        red /= n;
        green /= n;
        blue /= n;
        float brightness = light / (float) n;
        int max = Math.max(red, Math.max(green, blue));
        if (max == 0) return Color.BLACK;
        return Color.fromRGB((int) (red * brightness / max), (int) (green * brightness / max),
                (int) (blue * brightness / max));
    }

    private static int peak(Color color) {
        return Math.max(color.getRed(), Math.max(color.getGreen(), color.getBlue()));
    }
}
