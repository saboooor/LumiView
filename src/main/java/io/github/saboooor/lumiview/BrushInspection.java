package io.github.saboooor.lumiview;

import io.papermc.paper.inventory.tooltip.TooltipContext;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

/** Read visible decorations without touching block contents, loot or custom names. */
record BrushInspection(ActivityLabels labels, boolean pots, boolean banners) implements SneakInspections.Tool {
    private static final int LOOM_LIMIT = 6;

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.BRUSH) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var block = hit.getHitBlock();
        Material type = block.getType();
        Component text;
        if (pots && type == Material.DECORATED_POT && block.getState(false) instanceof DecoratedPot pot) {
            text = recipe(pot);
        } else if (banners && type.name().endsWith("_BANNER") && block.getState(false) instanceof Banner banner) {
            text = layers(banner, player);
            if (text == null) return;
        } else return;
        var point = Sightline.label(hit.getHitPosition().toLocation(eye.getWorld()), hit.getHitBlockFace());
        labels.showPrivateText(player, point, text, 100);
    }

    static Component layers(Banner banner, Player player) {
        // Let Paper supply localized dye and pattern descriptions, including custom patterns.
        var item = ItemStack.of(Material.valueOf(banner.getBaseColor().name() + "_BANNER"));
        var patterns = banner.getPatterns();
        int count = Math.min(patterns.size(), LOOM_LIMIT);
        if (count > 0 && !item.editMeta(BannerMeta.class, meta -> meta.setPatterns(patterns.subList(0, count)))) return null;
        return layerText(item.computeTooltipLines(TooltipContext.create(), player), patterns.size());
    }

    static Component layerText(List<Component> lines, int total) {
        if (lines.isEmpty()) return null;
        Component text = lines.getFirst();
        int shown = Math.min(Math.min(total, LOOM_LIMIT), lines.size() - 1);
        for (int index = 1; index <= shown; index++) {
            text = text.append(Component.newline()).append(Component.text(index + " · ", NamedTextColor.AQUA))
                    .append(lines.get(index));
        }
        if (total > shown) {
            text = text.append(Component.newline()).append(Component.text("+" + (total - shown) + " more", NamedTextColor.GRAY));
        }
        return text;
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
