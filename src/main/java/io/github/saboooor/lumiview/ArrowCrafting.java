package io.github.saboooor.lumiview;

import java.util.Arrays;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ComplexRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;

/** Check the server's recipe without opening a menu or performing a craft. */
record ArrowCrafting(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        var type = held.getType();
        boolean tipped = type == Material.LINGERING_POTION;
        if (!tipped && type != Material.FLINT && type != Material.GLOWSTONE_DUST) return;
        var other = player.getInventory().getItemInOffHand();
        if (other.getType() != (type == Material.FLINT ? Material.FEATHER : Material.ARROW)) return;
        if ((tipped ? ItemComponents.hidesBrew(held) : ItemComponents.hidesName(held)) || ItemComponents.hidesName(other)) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null || hit.getHitBlock().getType() != Material.CRAFTING_TABLE) return;
        var text = tipped ? preview(player, held, other) : shaped(player, held, other);
        if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
    }

    static Component shaped(Player player, ItemStack held, ItemStack other) {
        boolean spectral = held.getType() == Material.GLOWSTONE_DUST;
        var type = spectral ? Material.SPECTRAL_ARROW : Material.ARROW;
        var key = type.getKey();
        if (!CraftingNotes.canPreview(player, player.getWorld(), key)) return null;
        var grid = new ItemStack[9];
        grid[1] = held.asOne();
        grid[4] = spectral ? other.asOne() : ItemStack.of(Material.STICK);
        grid[7] = spectral ? grid[1] : other.asOne();
        if (spectral) grid[3] = grid[5] = grid[1];
        var match = player.getServer().getCraftingRecipe(grid, player.getWorld());
        if (!(match instanceof ShapedRecipe recipe) || !key.equals(recipe.getKey())) return null;
        var result = recipe.getResult();
        if (result.getType() != type || result.getAmount() <= 0 || result.hasItemMeta()) return null;

        long main = 0, secondary = other.getAmount(), sticks = 0;
        for (var item : player.getInventory().getStorageContents()) {
            if (item == null || item.isEmpty()) continue;
            var material = item.getType();
            if (material == held.getType() && held.isSimilar(item)) main += item.getAmount();
            else if (material == other.getType() && other.isSimilar(item)) secondary += item.getAmount();
            else if (!spectral && material == Material.STICK && grid[4].isSimilar(item)) sticks += item.getAmount();
        }
        if (main < 1 || secondary < 1) return null;
        long batches = spectral ? Math.min(main / 4, secondary) : Math.min(Math.min(main, sticks), secondary);
        String recipeName = spectral ? "Spectral arrows" : "Arrows";
        String pattern = spectral ? "4 dust around 1 arrow · Cross" : "Top to bottom · Flint, stick, feather";
        String supplies = spectral ? "Dust " + main + " · Arrows " + secondary
                : "Flint " + main + " · Sticks " + sticks + " · Feathers " + secondary;
        var status = batches > 0 ? Component.text("Can make " + (batches * result.getAmount()), NamedTextColor.GREEN)
                : Component.text(spectral ? "Need " + (4 - main) + " more dust" : "Need 1 plain stick", NamedTextColor.YELLOW);
        return Component.text(recipeName + " × " + result.getAmount(), NamedTextColor.GOLD)
                .appendNewline().append(Component.text(pattern, NamedTextColor.WHITE))
                .appendNewline().append(Component.text(supplies, NamedTextColor.AQUA))
                .appendNewline().append(status);
    }

    static Component preview(Player player, ItemStack potion, ItemStack arrow) {
        var key = Material.TIPPED_ARROW.getKey();
        if (!CraftingNotes.canPreview(player, player.getWorld(), key)) return null;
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
