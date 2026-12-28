package io.github.saboooor.lumiview;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Check a display or public bookshelf without picking up its contents. */
record DisplayInspection(PlacedItems placed, ActivityLabels labels, ConfigurationSection config) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        Material tool = held.getType();
        boolean feather = tool == Material.FEATHER;
        if (tool != Material.PAPER && !feather) return;
        if (feather && (placed == null || !config.getBoolean("potion-readings", true))) return;
        var eye = player.getEyeLocation();
        var hit = placed == null ? Sightline.block(player, eye, 6) : Sightline.trace(player, eye, 6, Interaction.class);
        if (hit == null) return;
        if (!(hit.getHitEntity() instanceof Interaction box)) {
            if (feather) return;
            var block = hit.getHitBlock();
            Component text;
            if (config.getBoolean("food-readings", true) && FoodReading.isCake(block.getType())) {
                text = FoodReading.cake(block.getBlockData(), player);
            } else if (config.getBoolean("bookshelf-index", false)) {
                text = BookReading.shelfIndex(player, hit);
            } else return;
            if (text != null) labels.showPrivateText(player, Sightline.label(eye, hit), text, 100);
            return;
        }
        var group = placed.displayAt(box);
        if (group == null) return;
        Component text;
        if (feather) {
            if (!group.arrows()) return;
            text = PotionReading.arrows(group.items());
        } else if (group.showsSupplies()) {
            text = counts(group.items(), player.getInventory());
        } else if (group.discs() && config.getBoolean("redstone-labels", true)) {
            text = tracks(group.items());
        } else if (group.foods() && config.getBoolean("food-readings", true)) {
            text = menu(group.items());
        } else if (group.potions() && config.getBoolean("potion-readings", true)) {
            text = PotionReading.list(group.items());
        } else if (config.getBoolean("book-pile-index", false) && group.canEdit(Material.FEATHER)
                && player.getGameMode() != GameMode.SPECTATOR) {
            text = BookReading.index(player, group.items());
            if (text != null && BookReading.indexedReading(config)) {
                text = text.appendNewline().append(Component.text(
                        "Read signed entries · Match offhand feathers to number", NamedTextColor.GRAY));
            }
        } else {
            return;
        }
        if (text != null) labels.showPrivateText(player, box.getLocation().add(0, 1, 0), text, 100);
    }

    static Component menu(List<ItemStack> dishes) {
        Component result = null;
        for (var item : dishes) {
            var food = ItemComponents.food(item);
            if (food == null) continue;
            if (result == null) result = Component.text("Per item · Food · Saturation", NamedTextColor.GOLD);
            var name = BookReading.sharedCover(item);
            result = result.appendNewline().append(name)
                    .append(Component.text(" · " + food.nutrition(), NamedTextColor.GREEN))
                    .append(Component.text(" · " + FoodReading.points(food.saturation()), NamedTextColor.AQUA));
        }
        return result;
    }

    static Component tracks(List<ItemStack> discs) {
        Component result = null;
        for (ItemStack disc : discs) {
            var song = ItemComponents.disc(disc);
            if (song == null) continue;
            if (result == null) result = Component.text("Track · Length · Signal", NamedTextColor.GOLD);
            result = result.appendNewline().append(song.description())
                    .append(Component.text(" · " + ActivityLabels.duration(song.ticks()), NamedTextColor.AQUA))
                    .append(Component.text(" · " + song.signal() + "/15", NamedTextColor.RED));
        }
        return result;
    }

    static Component counts(List<ItemStack> samples, PlayerInventory inventory) {
        var supplies = DisplaySupplies.count(samples, inventory);
        if (supplies.isEmpty()) return null;
        var result = Component.text().color(NamedTextColor.GOLD);
        long sets = Long.MAX_VALUE;
        int visible = 0;
        for (var supply : supplies) {
            var sample = supply.sample();
            int needed = supply.needed();
            long count = supply.carried();
            visible += needed;
            sets = Math.min(sets, count / needed);
            var color = count >= needed ? NamedTextColor.GREEN : count > 0 ? NamedTextColor.YELLOW : NamedTextColor.RED;
            result.appendNewline().append(BookReading.sharedCover(sample)).append(Component.text(" × " + count, color));
            if (needed > 1) result.append(Component.text(" · " + needed + " per set", NamedTextColor.GRAY));
        }
        String heading = "On hand";
        if (visible == samples.size() && visible > 1) heading += " · " + sets + (sets == 1 ? " set" : " sets");
        return result.content(heading).build();
    }
}
