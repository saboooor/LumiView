package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.inventory.tooltip.TooltipContext;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.block.banner.Pattern;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

/** Read visible decorations without touching block contents, loot or custom names. */
record BrushInspection(ActivityLabels labels, boolean pots, boolean banners) implements SneakInspections.Tool {
    private static final int LOOM_LIMIT = 6;

    @Override
    public void inspect(Player player, ItemStack held) {
        Material main = held.getType();
        if (main != Material.BRUSH && (!banners || !hasDesign(main)
                || player.getInventory().getItemInOffHand().getType() != Material.BRUSH)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        Component text = main == Material.BRUSH ? reading(hit.getHitBlock(), player) : design(held, player);
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    private Component reading(Block block, Player player) {
        Material type = block.getType();
        if (pots && type == Material.DECORATED_POT && block.getState(false) instanceof DecoratedPot pot) {
            return recipe(pot);
        }
        return banners && type.name().endsWith("_BANNER") && block.getState(false) instanceof Banner banner
                ? layers(banner, player) : null;
    }

    static boolean hasDesign(Material type) {
        return type == Material.SHIELD || type.name().endsWith("_BANNER") && !type.name().endsWith("_WALL_BANNER");
    }

    static Component design(ItemStack held, Player player) {
        var display = held.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (display != null && (display.hideTooltip() || display.hiddenComponents().contains(DataComponentTypes.BANNER_PATTERNS)
                || display.hiddenComponents().contains(DataComponentTypes.BASE_COLOR))) return null;
        Material base = held.getType();
        if (base == Material.SHIELD) {
            var color = held.getData(DataComponentTypes.BASE_COLOR);
            if (color == null) return null;
            base = Material.valueOf(color.name() + "_BANNER");
        }
        var patterns = held.getData(DataComponentTypes.BANNER_PATTERNS);
        return layers(base, patterns == null ? List.of() : patterns.patterns(), player);
    }

    static Component layers(Banner banner, Player player) {
        return layers(Material.valueOf(banner.getBaseColor().name() + "_BANNER"), banner.getPatterns(), player);
    }

    private static Component layers(Material base, List<Pattern> patterns, Player player) {
        // Let Paper supply localized dye and pattern descriptions, including custom patterns.
        var item = ItemStack.of(base);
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
