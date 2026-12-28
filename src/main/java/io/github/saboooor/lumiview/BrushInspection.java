package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.inventory.tooltip.TooltipContext;
import java.util.LinkedHashMap;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.translation.Translatable;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.data.Brushable;
import org.bukkit.entity.Armadillo;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

/** Inspect nearby brush targets without touching decorations, loot or animals. */
record BrushInspection(ActivityLabels labels, boolean pots, boolean banners, boolean armor,
                       boolean archaeology, boolean animals) implements SneakInspections.Tool {
    private static final int LOOM_LIMIT = 6;
    // Ten successful strokes finish a dig. The visible state changes after strokes 1, 3 and 6.
    private static final List<Component> PROGRESS = List.of(
            Component.text("Brushing · 10 strokes left", NamedTextColor.GRAY),
            Component.text("Brushing · 8–9 strokes left", NamedTextColor.AQUA),
            Component.text("Brushing · 5–7 strokes left", NamedTextColor.YELLOW),
            Component.text("Brushing · 1–4 strokes left", NamedTextColor.GREEN));

    @Override
    public void inspect(Player player, ItemStack held) {
        Material main = held.getType();
        if (main != Material.BRUSH) {
            boolean supported = main == Material.DECORATED_POT ? pots : banners && hasDesign(main)
                    || armor && ArmorStyle.supports(main);
            if (!supported || player.getInventory().getItemInOffHand().getType() != Material.BRUSH) return;
        }
        var eye = player.getEyeLocation();
        var hit = main == Material.BRUSH && (armor || animals)
                ? Sightline.trace(player, eye, 6, target -> armor && target instanceof ArmorStand
                        || animals && target instanceof Armadillo, FluidCollisionMode.NEVER)
                : Sightline.block(player, eye, 6);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof Armadillo armadillo) {
            GameMode mode = player.getGameMode();
            if (mode != GameMode.SPECTATOR && MobLabels.visiblePoint(player, armadillo, eye) != null) {
                player.sendActionBar(MobLabels.brushing(armadillo, held, mode == GameMode.CREATIVE));
            }
            return;
        }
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
        Block block = hit.getHitBlock();
        if (archaeology && main == Material.BRUSH && digSite(block.getType())) {
            Component progress = progress(block);
            if (progress != null) labels.showBrushing(player, Sightline.label(eye, hit), block, progress);
            return;
        }
        Component text = switch (main) {
            case BRUSH -> reading(block, player);
            case DECORATED_POT -> heldRecipe(held);
            default -> hasDesign(main) ? design(held, player) : ArmorStyle.reading(held);
        };
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    private static boolean digSite(Material type) {
        return type == Material.SUSPICIOUS_SAND || type == Material.SUSPICIOUS_GRAVEL;
    }

    static Component progress(Block block) {
        // Only read public block data. The block entity can contain undiscovered loot.
        if (!(block.getBlockData() instanceof Brushable data) || data.getMaximumDusted() != 3) return null;
        int stage = data.getDusted();
        return stage >= 0 && stage < PROGRESS.size() ? PROGRESS.get(stage) : null;
    }

    private Component reading(Block block, Player player) {
        Material type = block.getType();
        if (pots && type == Material.DECORATED_POT && block.getState(false) instanceof DecoratedPot pot) {
            return recipe(pot, player);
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
        var base = Material.valueOf(banner.getBaseColor().name() + "_BANNER");
        var patterns = banner.getPatterns();
        Component text = layers(base, patterns, player);
        if (text != null && player != null && NoteItems.recording(player)) {
            player.sendMessage(bannerNote(base, patterns, text));
        }
        return text;
    }

    static Component bannerNote(Material base, List<Pattern> layers, Component design) {
        var note = Component.text("Private banner ", NamedTextColor.GOLD)
                .append(Component.text("[Layers]", NamedTextColor.GREEN).hoverEvent(design));
        if (layers.size() > LOOM_LIMIT) {
            return note.append(Component.text(" · Beyond the six-layer loom limit", NamedTextColor.YELLOW));
        }
        var colors = new LinkedHashMap<Material, Long>();
        colors.put(base, 1L);
        var stencils = new LinkedHashMap<Material, Long>();
        for (var layer : layers) {
            var item = ItemComponents.loomSlot(layer);
            if (item == null) return note.append(Component.text(" · Unknown pattern requirement", NamedTextColor.YELLOW));
            if (item != Material.AIR) stencils.put(item, 1L);
            colors.merge(Material.valueOf(layer.getColor().name() + "_DYE"), 1L, Long::sum);
        }
        note = note.appendSpace().append(RequestPlan.copyList(colors, "Colors"));
        if (!stencils.isEmpty()) note = note.appendSpace().append(RequestPlan.copyList(stencils, "Patterns"));
        return note;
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

    static Component recipe(DecoratedPot pot, Player player) {
        // Crafting slots are independent of the pot's direction in the world.
        var top = pot.getSherd(Side.BACK);
        var left = pot.getSherd(Side.LEFT);
        var right = pot.getSherd(Side.RIGHT);
        var bottom = pot.getSherd(Side.FRONT);
        var grid = recipe(top, left, right, bottom);
        if (NoteItems.recording(player)) {
            var supplies = new LinkedHashMap<Material, Long>();
            for (var side : List.of(top, left, right, bottom)) supplies.merge(side, 1L, Long::sum);
            player.sendMessage(Component.text("Private pot recipe ", NamedTextColor.GOLD)
                    .append(Component.text("[Grid]", NamedTextColor.GREEN).hoverEvent(grid))
                    .appendSpace().append(RequestPlan.copyList(supplies)));
        }
        return grid;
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
