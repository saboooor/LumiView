package io.github.saboooor.lumiview;

import java.util.EnumMap;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

/** Sheep mix two dyes through the world's crafting recipes, falling back to either parent. */
final class LambColor {
    private static final EnumMap<Material, DyeColor> WOOL = new EnumMap<>(Material.class);

    static {
        for (var color : DyeColor.values()) WOOL.put(Material.valueOf(color.name() + "_WOOL"), color);
    }

    private LambColor() {}

    static DyeColor sample(Material wool) { return WOOL.get(wool); }

    static Component preview(Player player, DyeColor first, DyeColor second) {
        var input = new ItemStack[9];
        var dye = ItemStack.of(Material.valueOf(first.name() + "_DYE"));
        input[0] = dye;
        input[1] = ItemStack.of(Material.valueOf(second.name() + "_DYE"));
        var forward = player.getServer().getCraftingRecipe(input, player.getWorld());
        // Check both possible parent orders in case a custom recipe is shaped.
        input[0] = input[1];
        input[1] = dye;
        var reverse = first == second ? forward : player.getServer().getCraftingRecipe(input, player.getWorld());
        return outcome(first, second, forward, reverse);
    }

    static Component outcome(DyeColor first, DyeColor second, Recipe forward, Recipe reverse) {
        var result = Component.text("Lamb · ", NamedTextColor.GOLD);
        if (forward == null && reverse == null) {
            if (first == second) return result.append(wool(first));
            return result.append(wool(first)).append(Component.text(" or ")).append(wool(second))
                    .append(Component.text(" · 50/50", NamedTextColor.GRAY));
        }
        var mixed = color(forward);
        if (mixed == null || mixed != color(reverse)) return Component.text("Lamb color unknown", NamedTextColor.GRAY);
        return result.append(wool(mixed));
    }

    private static DyeColor color(Recipe recipe) {
        if (!(recipe instanceof ShapelessRecipe || recipe instanceof ShapedRecipe)) return null;
        var tint = ItemComponents.dyePigment(recipe.getResult());
        return tint == null ? null : DyeColor.getByColor(tint);
    }

    static Component wool(DyeColor color) {
        var key = "block.minecraft." + color.name().toLowerCase(Locale.ROOT) + "_wool";
        return Component.text("■ ", TextColor.color(color.getColor().asRGB()))
                .append(Component.translatable(key, NamedTextColor.WHITE));
    }
}
