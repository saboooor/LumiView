package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Read the pot's four public decorations without touching its storage or loot. */
record PotRecipe(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.BRUSH) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlock().getType() != Material.DECORATED_POT
                || !(hit.getHitBlock().getState(false) instanceof DecoratedPot pot)) return;
        var point = Sightline.label(hit.getHitPosition().toLocation(eye.getWorld()), hit.getHitBlockFace());
        labels.showPrivateText(player, point, recipe(pot), 100);
    }

    static Component recipe(DecoratedPot pot) {
        // Crafting slots are independent of the pot's direction in the world.
        return Component.text("Pot recipe", NamedTextColor.GOLD)
                .append(slot("Top", pot.getSherd(Side.BACK)))
                .append(slot("Left", pot.getSherd(Side.LEFT)))
                .append(slot("Right", pot.getSherd(Side.RIGHT)))
                .append(slot("Bottom", pot.getSherd(Side.FRONT)));
    }

    private static Component slot(String name, Material ingredient) {
        return Component.newline().append(Component.text(name + " · ", NamedTextColor.AQUA))
                .append(Component.translatable(ingredient, NamedTextColor.WHITE));
    }
}
