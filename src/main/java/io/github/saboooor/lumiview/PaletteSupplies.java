package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Compare visible samples with the viewer's supplies. The palette stays on the table. */
record PaletteSupplies(PlacedItems placed, ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.PAPER) return;
        var box = Sightline.entity(player, Interaction.class, 6);
        if (box == null) return;
        var palette = placed.displayAt(box);
        if (palette == null || !palette.samples()) return;
        var text = counts(palette.items(), player.getInventory());
        if (text != null) labels.showPrivateText(player, box.getLocation().add(0, 1, 0), text, 100);
    }

    static Component counts(List<ItemStack> samples, PlayerInventory inventory) {
        List<ItemStack> visible = new ArrayList<>(samples.size());
        for (ItemStack sample : samples) {
            if (PacketHolograms.tooltipItem(sample) != null && !visible.contains(sample)) visible.add(sample);
        }
        if (visible.isEmpty()) return null;
        ItemStack[] storage = inventory.getStorageContents();
        ItemStack offhand = inventory.getItemInOffHand();
        Component result = Component.text("On hand", NamedTextColor.GOLD);
        for (ItemStack sample : visible) {
            long count = MatchingStacks.carried(storage, offhand, sample);
            result = result.append(Component.newline()).append(sample.effectiveName())
                    .append(Component.text(" × " + count, count > 0 ? NamedTextColor.GREEN : NamedTextColor.RED));
        }
        return result;
    }
}
