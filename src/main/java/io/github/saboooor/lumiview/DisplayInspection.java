package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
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

/** Use paper to check a display or public bookshelf without picking up its contents. */
record DisplayInspection(PlacedItems placed, ActivityLabels labels, ConfigurationSection config) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.PAPER) return;
        var eye = player.getEyeLocation();
        var hit = placed == null ? Sightline.block(player, eye, 6) : Sightline.trace(player, eye, 6, Interaction.class);
        if (hit == null) return;
        if (!(hit.getHitEntity() instanceof Interaction box)) {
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
        if (group.showsSupplies()) {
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
        // Each placed piece is a detached, one-item stack. Preserve the order of first appearance.
        var visible = new LinkedHashMap<ItemStack, Integer>();
        boolean concealed = false;
        for (ItemStack sample : samples) {
            if (ItemComponents.hidesName(sample)) concealed = true;
            else visible.merge(sample, 1, Integer::sum);
        }
        if (visible.isEmpty()) return null;
        ItemStack[] storage = inventory.getStorageContents();
        ItemStack offhand = inventory.getItemInOffHand();
        var result = Component.text().color(NamedTextColor.GOLD);
        long sets = Long.MAX_VALUE;
        for (var requirement : visible.entrySet()) {
            ItemStack sample = requirement.getKey();
            int needed = requirement.getValue();
            long count = MatchingStacks.carried(storage, offhand, sample);
            sets = Math.min(sets, count / needed);
            var color = count >= needed ? NamedTextColor.GREEN : count > 0 ? NamedTextColor.YELLOW : NamedTextColor.RED;
            result.appendNewline().append(BookReading.sharedCover(sample)).append(Component.text(" × " + count, color));
            if (needed > 1) result.append(Component.text(" · " + needed + " per set", NamedTextColor.GRAY));
        }
        String heading = "On hand";
        if (!concealed && samples.size() > 1) heading += " · " + sets + (sets == 1 ? " set" : " sets");
        return result.content(heading).build();
    }
}
