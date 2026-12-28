package io.github.saboooor.lumiview;

import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.BrewingRecipe;
import org.bukkit.inventory.ItemStack;

/** Look up a standard brew by the bottle and ingredient in the player's hands. */
record BrewingPlan(ActivityLabels labels) implements SneakInspections.Tool {
    private static final Set<Material> INGREDIENTS = Set.of(
            Material.NETHER_WART, Material.REDSTONE, Material.GLOWSTONE_DUST, Material.FERMENTED_SPIDER_EYE,
            Material.GUNPOWDER, Material.DRAGON_BREATH, Material.BLAZE_POWDER, Material.BREEZE_ROD,
            Material.COBWEB, Material.GHAST_TEAR, Material.GLISTERING_MELON_SLICE, Material.GOLDEN_CARROT,
            Material.MAGMA_CREAM, Material.PHANTOM_MEMBRANE, Material.PUFFERFISH, Material.RABBIT_FOOT,
            Material.SLIME_BLOCK, Material.SPIDER_EYE, Material.STONE, Material.SUGAR, Material.TURTLE_HELMET);

    static boolean bottle(ItemStack item) {
        return PotionReading.form(item.getType()) != null;
    }

    static boolean ingredient(ItemStack item) {
        return INGREDIENTS.contains(item.getType());
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (!bottle(held)) return;
        var other = player.getInventory().getItemInOffHand();
        if (!ingredient(other)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlock().getType() != Material.BREWING_STAND) return;
        var text = preview(player.getServer(), held, other);
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    static Component preview(Server server, ItemStack bottle, ItemStack ingredient) {
        return ItemComponents.hidesName(ingredient) ? null : mix(server, bottle, ingredient, false);
    }

    static Component batch(Server server, BrewerInventory inventory) {
        var added = inventory.getIngredient();
        if (added == null || !ingredient(added) || ItemComponents.hidesName(added)) return null;
        Component lines = null;
        for (int slot = 0; slot < 3; slot++) {
            var sample = inventory.getItem(slot);
            if (sample == null || !bottle(sample)) continue;
            var result = mix(server, sample, added, true);
            if (result == null) continue;
            var row = Component.text((slot + 1) + " · ", NamedTextColor.AQUA).append(result);
            lines = lines == null ? row : lines.appendNewline().append(row);
        }
        return lines;
    }

    private static Component mix(Server server, ItemStack bottle, ItemStack ingredient, boolean compact) {
        String base = ItemComponents.brewBase(bottle);
        if (base == null) return null;
        // Bukkit's input choice omits the potion predicate. The standard ID includes the base.
        var key = NamespacedKey.minecraft("brewing/" + ItemIds.id(bottle.getType()) + "_"
                + base + "_" + ItemIds.id(ingredient.getType()));
        var match = server.getRecipe(key);
        if (match == null) return Component.text("No standard mix", NamedTextColor.YELLOW);
        if (!(match instanceof BrewingRecipe recipe) || !recipe.getInput().test(bottle.asOne())
                || !recipe.getIngredient().test(ingredient.asOne())) return null;
        var result = recipe.getResult();
        if (result.isEmpty() || !bottle(result)) return null;
        var brew = ItemComponents.brew(result);
        if (brew == null) return null;
        if (compact) {
            if (brew.effects().isEmpty()) return result.effectiveName();
            var form = Component.text(PotionReading.form(result.getType()) + " · ", NamedTextColor.WHITE);
            return PotionReading.effects(form, brew);
        }
        var heading = Component.text("Brew · ", NamedTextColor.GOLD).append(result.effectiveName());
        return brew.effects().isEmpty() ? heading : PotionReading.effects(heading.appendNewline(), brew);
    }
}
