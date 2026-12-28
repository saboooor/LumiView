package io.github.saboooor.lumiview;

import java.util.Arrays;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ComplexRecipe;
import org.bukkit.inventory.ItemStack;

/** Check the server's recipe without opening a menu or performing a craft. */
record ArrowCrafting(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.LINGERING_POTION) return;
        var arrow = player.getInventory().getItemInOffHand();
        if (arrow.getType() != Material.ARROW || ItemComponents.hidesBrew(held) || ItemComponents.hidesName(arrow)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlock().getType() != Material.CRAFTING_TABLE) return;
        var text = preview(player, held, arrow);
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    static Component preview(Player player, ItemStack potion, ItemStack arrow) {
        var key = Material.TIPPED_ARROW.getKey();
        if (!player.hasDiscoveredRecipe(key)
                && !Boolean.FALSE.equals(player.getWorld().getGameRuleValue(GameRules.LIMITED_CRAFTING))) return null;
        var grid = new ItemStack[9];
        Arrays.fill(grid, arrow.asOne());
        grid[4] = potion.asOne();
        var match = player.getServer().getCraftingRecipe(grid, player.getWorld());
        if (!(match instanceof ComplexRecipe recipe) || !key.equals(recipe.getKey())) return null;
        var result = recipe.getResult();
        if (result.getType() != Material.TIPPED_ARROW || result.getAmount() <= 0) return null;
        var brew = ItemComponents.brew(potion, result);
        if (brew == null) return null;
        long carried = MatchingStacks.carried(player.getInventory().getStorageContents(), arrow, arrow);
        var heading = Component.text("Tipped arrows × " + result.getAmount(), NamedTextColor.GOLD);
        var line = PotionReading.effects(heading.appendNewline(), brew);
        return line.appendNewline().append(Component.text("Surround potion with 8 arrows", NamedTextColor.WHITE))
                .appendNewline().append(Component.text("Matching × " + carried, NamedTextColor.AQUA))
                .append(carried < 8 ? Component.text(" · Need " + (8 - carried), NamedTextColor.YELLOW)
                        : Component.text(" · Ready", NamedTextColor.GREEN));
    }
}
