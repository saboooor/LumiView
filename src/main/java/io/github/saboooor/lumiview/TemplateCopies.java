package io.github.saboooor.lumiview;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;

/** Read one active duplication recipe without opening a menu or firing a craft. */
record TemplateCopies(ActivityLabels labels, PlacedItems placed) implements SneakInspections.Tool {
    static boolean supports(Material type) {
        return type.name().endsWith("_SMITHING_TEMPLATE");
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        if (type == Material.CRAFTING_TABLE) {
            if (ItemComponents.hidesName(held)) return;
            var target = Sightline.entity(player, Entity.class, 6);
            if (target instanceof ItemFrame frame && frame.isVisible()) {
                inspectDisplay(player, frame.getItem(), Sightline.label(frame));
            } else if (target instanceof Interaction box && placed != null) {
                var artifact = placed.hoverTarget(box);
                if (artifact != null) inspectDisplay(player, artifact.item(), box.getLocation().add(0, 1, 0));
            }
        } else if (supports(type) && !ItemComponents.hidesName(held)) {
            var eye = player.getEyeLocation();
            var hit = Sightline.block(player, eye, 6);
            if (hit != null && hit.getHitBlock().getType() == Material.CRAFTING_TABLE) {
                quote(player, type, Sightline.label(eye, hit));
            }
        }
    }

    private void inspectDisplay(Player player, ItemStack item, Location point) {
        if (supports(item.getType()) && !ItemComponents.hidesName(item)) quote(player, item.getType(), point);
    }

    private void quote(Player player, Material template, Location point) {
        var options = availableCenters(player, template, point);
        if (!options.isEmpty()) labels.showPrivateText(player, point, reading(player.getInventory(), options), 100);
    }

    static List<Material> availableCenters(Player player, Material template, Location point) {
        var key = template.getKey();
        if (!player.hasDiscoveredRecipe(key)
                && !Boolean.FALSE.equals(point.getWorld().getGameRuleValue(GameRules.LIMITED_CRAFTING))) return List.of();
        return centers(player.getServer().getRecipe(key), template);
    }

    // Paper can assign a different symbol to every slot, including the seven diamonds.
    static List<Material> centers(Recipe recipe, Material template) {
        if (!(recipe instanceof ShapedRecipe shaped)) return List.of();
        var result = shaped.getResult();
        if (result.getType() != template || result.getAmount() != 2 || result.hasItemMeta()) return List.of();
        var rows = shaped.getShape();
        if (rows.length != 3) return List.of();
        var choices = shaped.getChoiceMap();
        List<Material> options = List.of();
        for (int y = 0; y < 3; y++) {
            if (rows[y].length() != 3) return List.of();
            for (int x = 0; x < 3; x++) {
                if (!(choices.get(rows[y].charAt(x)) instanceof RecipeChoice.MaterialChoice choice)) return List.of();
                var materials = choice.getChoices();
                if (x == 1 && y == 1) {
                    if (materials.size() > 2 || materials.contains(template) || materials.contains(Material.DIAMOND)) return List.of();
                    options = materials;
                } else {
                    Material required = x == 1 && y == 0 ? template : Material.DIAMOND;
                    if (materials.size() != 1 || materials.getFirst() != required) return List.of();
                }
            }
        }
        return options;
    }

    static Component reading(PlayerInventory inventory, List<Material> options) {
        var other = inventory.getItemInOffHand();
        int copies = other.getType() == Material.PAPER && !ItemComponents.hidesName(other) ? other.getAmount() : 1;
        var storage = inventory.getStorageContents();
        long diamonds = 0, centers = 0;
        for (int i = 0; i <= storage.length; i++) {
            var item = i == storage.length ? other : storage[i];
            if (item == null || item.isEmpty()) continue;
            var type = item.getType();
            if (type != Material.DIAMOND && !options.contains(type) || ItemComponents.hidesName(item)) continue;
            if (type == Material.DIAMOND) diamonds += item.getAmount();
            else centers += item.getAmount();
        }
        var text = Component.text().color(NamedTextColor.WHITE)
                .append(Component.text(copies + (copies == 1 ? " extra copy" : " extra copies"), NamedTextColor.AQUA))
                .appendNewline().append(Component.text("Top middle · 1 template"))
                .appendNewline().append(Component.text("Center · " + copies + " × "))
                .append(Component.translatable(options.getFirst()));
        if (options.size() == 2) text.append(Component.text(" or ")).append(Component.translatable(options.getLast()));
        return text.append(balance(copies, centers))
                .appendNewline().append(Component.text("Other slots · " + (copies * 7) + " diamonds"))
                .append(balance(copies * 7, diamonds)).build();
    }

    private static Component balance(int cost, long have) {
        return have >= cost ? Component.text(" · Ready", NamedTextColor.GREEN)
                : Component.text(" · Need " + (cost - have), NamedTextColor.GOLD);
    }
}
