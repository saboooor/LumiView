package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Preview vanilla repair points without throwing a bottle, choosing gear or drawing random values. */
record MendingReading(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.EXPERIENCE_BOTTLE || ItemComponents.hidesName(held)) return;
        var wear = ItemComponents.mendingWear(player.getInventory().getItemInOffHand());
        if (wear == null) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        labels.showPrivateText(player, Sightline.label(eye, hit), reading(wear, held.getAmount()), 100);
    }

    static Component reading(ItemComponents.Wear wear, int bottles) {
        int xp = Math.ceilDiv(wear.damage(), 2);
        // Vanilla bottles give 3 plus two independent rolls from 0 to 4.
        int best = Math.ceilDiv(xp, 11), worst = Math.ceilDiv(xp, 3);
        String needed = worst == 1 ? "1 bottle" : best + "–" + worst + " bottles";
        long minimum = bottles * 3L, maximum = bottles * 11L;
        var color = xp <= minimum ? NamedTextColor.GREEN : xp <= maximum ? NamedTextColor.YELLOW : NamedTextColor.RED;
        return Component.text("Mending · " + wear.damage() + " to repair", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("If all XP goes here", NamedTextColor.GRAY))
                .appendNewline().append(Component.text(xp + " XP · " + needed, NamedTextColor.WHITE))
                .appendNewline().append(Component.text("Held × " + bottles + " · " + minimum + "–" + maximum + " XP", color));
    }
}
