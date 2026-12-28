package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.inventory.tooltip.TooltipContext;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.translation.Translatable;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.block.banner.Pattern;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

/** Read visible decorations without touching block contents, loot or custom names. */
record BrushInspection(ActivityLabels labels, boolean pots, boolean banners, boolean armor) implements SneakInspections.Tool {
    private static final int LOOM_LIMIT = 6;

    @Override
    public void inspect(Player player, ItemStack held) {
        Material main = held.getType();
        if (main != Material.BRUSH) {
            boolean supported = main == Material.DECORATED_POT ? pots : banners && hasDesign(main)
                    || armor && ArmorStyle.supports(main);
            if (!supported || player.getInventory().getItemInOffHand().getType() != Material.BRUSH) return;
        }
        var eye = player.getEyeLocation();
        var hit = Sightline.trace(player, eye, 6, armor && main == Material.BRUSH ? ArmorStand.class : null);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof ArmorStand stand) {
            Component text = ArmorStyle.outfit(stand);
            if (text != null) {
                // Keep the outfit below the per-slot hover tooltip above the stand's head.
                var point = hit.getHitPosition().toLocation(eye.getWorld()).subtract(eye.getDirection().multiply(.2));
                point.setY(stand.getY() + stand.getHeight() * .35);
                labels.showPrivateText(player, point, text, 100);
            }
            return;
        }
        Component text = switch (main) {
            case BRUSH -> reading(hit.getHitBlock(), player);
            case DECORATED_POT -> heldRecipe(held);
            default -> hasDesign(main) ? design(held, player) : ArmorStyle.reading(held);
        };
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
        if (ItemComponents.hides(display, DataComponentTypes.BANNER_PATTERNS, DataComponentTypes.BASE_COLOR)) return null;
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
        return recipe(pot.getSherd(Side.BACK), pot.getSherd(Side.LEFT), pot.getSherd(Side.RIGHT), pot.getSherd(Side.FRONT));
    }

    static Component heldRecipe(ItemStack held) {
        var display = held.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (ItemComponents.hides(display, DataComponentTypes.POT_DECORATIONS)) return null;
        var sides = held.getData(DataComponentTypes.POT_DECORATIONS);
        return sides == null ? recipe(null, null, null, null) : recipe(sides.back(), sides.left(), sides.right(), sides.front());
    }

    private static Component recipe(Translatable top, Translatable left, Translatable right, Translatable bottom) {
        return Component.text("Pot recipe", NamedTextColor.GOLD)
                .append(slot("Top", top)).append(slot("Left", left))
                .append(slot("Right", right)).append(slot("Bottom", bottom));
    }

    private static Component slot(String name, Translatable ingredient) {
        return Component.newline().append(Component.text(name + " · ", NamedTextColor.AQUA))
                .append(Component.translatable(ingredient == null ? Material.BRICK : ingredient, NamedTextColor.WHITE));
    }
}
