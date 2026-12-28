package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.view.AnvilView;

/** Record the actual price and ordered inputs while the result is still in the menu. */
final class AnvilQuote {
    private AnvilQuote() {}

    static Component note(Player player, AnvilInventory anvil, AnvilView view) {
        var result = anvil.getResult();
        if (!NoteItems.visible(result)) return null;
        Integer next = ItemComponents.priorWork(result);
        var left = anvil.getFirstItem();
        if (next == null || !NoteItems.visible(left) || ItemComponents.priorWork(left) == null) return null;
        int cost = view.getRepairCost();
        int materials = view.getRepairItemCountCost();
        if (cost < 0 || materials < 0) return null;

        var supplies = new LinkedHashMap<Material, Long>();
        supplies.put(left.getType(), (long) left.getAmount());
        Component inputs = Component.text("Left · ", NamedTextColor.AQUA).append(NoteItems.describe(left));
        var right = anvil.getSecondItem();
        if (right != null && !right.isEmpty()) {
            if (ItemComponents.hidesName(right) || ItemComponents.priorWork(right) == null) return null;
            // Material repairs shrink the stack. Combinations and book transfers consume the right slot.
            int used = materials == 0 ? right.getAmount() : Math.min(materials, right.getAmount());
            supplies.merge(right.getType(), (long) used, Long::sum);
            inputs = inputs.appendNewline().append(Component.text("Right · ", NamedTextColor.AQUA))
                    .append(NoteItems.describe(right, used));
        } else if (materials != 0) return null;

        var copy = RequestPlan.copyList(supplies);
        if (copy == null) return null;
        var note = Component.text().append(Component.text("Private anvil · " + RepairEstimates.levels(cost), NamedTextColor.GOLD));
        if (player.getGameMode() != GameMode.CREATIVE) {
            int missing = cost - player.getLevel();
            if (missing > 0) note.append(Component.text(" · Need " + missing + " more", NamedTextColor.YELLOW));
        }
        note.appendSpace().append(Component.text("[Inputs]", NamedTextColor.GREEN).hoverEvent(inputs))
                .appendSpace().append(copy).appendNewline().append(NoteItems.describe(result));
        if (next > 0) note.append(Component.text(" · Prior work +" + next, NamedTextColor.GRAY));
        return note.build();
    }
}
