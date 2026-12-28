package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.item.FoodProperties;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Preview the base effect of one serving, before status effects or server adjustments. */
record FoodReading(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (player.getInventory().getItemInOffHand().getType() != Material.PAPER) return;
        var food = serving(held);
        if (food == null) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var text = estimate(food, player.getFoodLevel(), player.getSaturation());
        labels.showPrivateText(player, Sightline.label(eye, hit), text, 80);
    }

    static FoodProperties serving(ItemStack item) {
        // Custom food can also be a tool. Keep the existing paper gestures unambiguous.
        Material type = item.getType();
        if (type == Material.WRITABLE_BOOK || type == Material.PAPER || type == Material.COMPASS
                || type == Material.RECOVERY_COMPASS || type == Material.SPYGLASS || CarriedStorage.supports(type)) return null;
        return ItemComponents.food(item);
    }

    static Component estimate(FoodProperties food, int level, float saturation) {
        if (level >= 20 && !food.canAlwaysEat()) {
            return Component.text("Full · 20/20 food", NamedTextColor.GOLD)
                    .appendNewline().append(Component.text("Saturation · " + points(saturation), NamedTextColor.AQUA));
        }
        int after = Math.clamp((long) level + food.nutrition(), 0, 20);
        float stored = Math.clamp(saturation + food.saturation(), 0, after);
        return Component.text("Food · " + level + " → " + after + "/20", NamedTextColor.GREEN)
                .appendNewline().append(Component.text("Saturation · " + points(saturation) + " → " + points(stored),
                        NamedTextColor.AQUA));
    }

    static double points(float saturation) {
        return Math.round(saturation * 10.0) / 10.0;
    }
}
