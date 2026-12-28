package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A player explicitly offers one tooltip. No viewer ever reads another player's inventory. */
final class ItemPresentations {
    private record Presentation(int slot, ItemStack sample, long until) {}

    private final Map<UUID, Presentation> active = new HashMap<>();
    private long tick;

    void command(Player owner, String label, String[] args) {
        if (args.length == 2 && args[1].equalsIgnoreCase("stop")) {
            stop(owner);
            owner.sendMessage(Component.text("Item presentation off.", NamedTextColor.GRAY));
            return;
        }
        if (args.length != 1) {
            owner.sendMessage(Component.text("Use /" + label + " present [stop].", NamedTextColor.GRAY));
            return;
        }
        stop(owner);
        if (!eligible(owner)) {
            owner.sendMessage(Component.text("You must be visible with hover labels enabled to present an item.", NamedTextColor.GRAY));
            return;
        }
        var inventory = owner.getInventory();
        var held = inventory.getItemInMainHand();
        if (held.isEmpty() || PacketHolograms.tooltipItem(held) == null) {
            owner.sendMessage(Component.text("Hold an item with a visible tooltip.", NamedTextColor.GRAY));
            return;
        }
        active.put(owner.getUniqueId(), new Presentation(inventory.getHeldItemSlot(), held.clone(), tick + 400));
        owner.sendMessage(Component.text("For 20 seconds, nearby players can sneak and aim at you to see this tooltip. ",
                NamedTextColor.GREEN).append(Component.text("[Stop]", NamedTextColor.AQUA)
                .clickEvent(ClickEvent.runCommand("/" + label + " present stop"))));
    }

    private static boolean eligible(Player player) {
        return player != null && HologramGroup.HOVER.visibleTo(player) && !player.isDead()
                && !player.isInvisible() && player.getGameMode() != GameMode.SPECTATOR;
    }

    void refresh() {
        if (active.isEmpty()) return;
        tick += HoverLabels.PERIOD;
        active.entrySet().removeIf(entry -> {
            Presentation show = entry.getValue();
            if (tick >= show.until()) return true;
            Player owner = Bukkit.getPlayer(entry.getKey());
            if (!eligible(owner)) return true;
            var inventory = owner.getInventory();
            return show.slot() != inventory.getHeldItemSlot()
                    || !PacketHolograms.sameStack(show.sample(), inventory.getItemInMainHand());
        });
    }

    ItemStack sample(Player owner, Player viewer) {
        if (active.isEmpty() || owner == viewer) return null;
        var show = active.get(owner.getUniqueId());
        return show != null && owner.canSee(viewer) ? show.sample() : null;
    }

    void stop(Player owner) { active.remove(owner.getUniqueId()); }

    void clear() { active.clear(); }
}
