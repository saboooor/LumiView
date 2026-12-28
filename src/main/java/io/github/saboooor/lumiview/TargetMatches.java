package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Two players independently choose each other. Only completed matches disclose scores. */
final class TargetMatches {
    private record Choice(UUID partner, long expiresAt) {}

    private static final class Side {
        final UUID partner;
        final long expiresAt;
        int hits;
        int score;

        Side(UUID partner, long expiresAt) {
            this.partner = partner;
            this.expiresAt = expiresAt;
        }
    }

    private final LinkedHashMap<UUID, Choice> choices = new LinkedHashMap<>();
    private final LinkedHashMap<UUID, Side> playing = new LinkedHashMap<>();
    private long tick;

    void choose(Player player) {
        UUID id = player.getUniqueId();
        if (playing.containsKey(id)) {
            cancel(id, "Target match cancelled");
            return;
        }
        if (!eligible(player)) return;
        Player partner = Sightline.sharingPartner(player);
        if (!eligible(partner) || player.getWorld() != partner.getWorld() || playing.containsKey(partner.getUniqueId())) {
            if (choices.remove(id) != null) {
                player.sendActionBar(Component.text("Target match request cleared", NamedTextColor.GRAY));
            }
            return;
        }
        UUID other = partner.getUniqueId();
        Choice theirChoice = choices.get(other);
        if (theirChoice == null || !theirChoice.partner.equals(id)) {
            choices.putLast(id, new Choice(other, tick + 300));
            player.sendActionBar(Component.text("Ask them to aim back and sneak with a target · 15s",
                    NamedTextColor.AQUA));
            return;
        }
        // Clear any other requests before either player can join a second match.
        withdraw(id);
        withdraw(other);
        playing.put(id, new Side(other, tick + 1200));
        playing.put(other, new Side(id, tick + 1200));
        var start = Component.text("Target match started · Five hits each in 60s. Sneak with a target block to cancel.",
                NamedTextColor.AQUA);
        player.sendMessage(start);
        partner.sendMessage(start);
    }

    private static boolean eligible(Player player) {
        return player != null && player.isOnline() && HologramGroup.ACTIVITY.visibleTo(player) && Sightline.visiblePlayer(player);
    }

    Component score(Player player, int points, Component line) {
        if (playing.isEmpty()) return line;
        UUID id = player.getUniqueId();
        Side own = playing.get(id);
        if (own == null) return line;
        var partner = Bukkit.getPlayer(own.partner);
        if (!eligible(player) || !eligible(partner) || player.getWorld() != partner.getWorld()
                || !player.canSee(partner) || !partner.canSee(player)) {
            cancel(id, "Target match ended");
            return line;
        }
        if (own.hits < TargetScores.HITS) {
            own.hits++;
            own.score += points;
        }
        Side other = playing.get(own.partner);
        if (own.hits == TargetScores.HITS && other.hits == TargetScores.HITS) {
            playing.remove(id);
            playing.remove(own.partner);
            result(player, own.score, other.score);
            result(partner, other.score, own.score);
        }
        return line.append(Component.text(" · " + progress(own, other.hits < TargetScores.HITS), NamedTextColor.GOLD));
    }

    private static String progress(Side own, boolean pending) {
        String text = "Match " + own.hits + "/" + TargetScores.HITS + " · " + own.score + " pts";
        return own.hits == TargetScores.HITS && pending ? text + " · Waiting" : text;
    }

    // Only read this player's side. Even a pending choice is private until both players opt in.
    Component status(UUID id) {
        var own = playing.get(id);
        if (own != null) {
            return Component.text(progress(own, true) + " · " + ActivityLabels.duration(own.expiresAt - tick)
                    + " left", NamedTextColor.GOLD);
        }
        var choice = choices.get(id);
        if (choice == null) return Component.text("No active target match", NamedTextColor.GRAY);
        return Component.text("Target match · Awaiting reply · " + ActivityLabels.duration(choice.expiresAt - tick)
                + " left", NamedTextColor.GOLD);
    }

    private static void result(Player player, int own, int other) {
        String outcome = own == other ? "Tie" : own > other ? "You won" : "You lost";
        player.sendMessage(Component.text("Target match · " + outcome + " · " + own + "–" + other,
                own > other ? NamedTextColor.GREEN : NamedTextColor.GOLD));
    }

    private void withdraw(UUID id) {
        if (choices.isEmpty()) return;
        choices.remove(id);
        choices.values().removeIf(choice -> choice.partner.equals(id));
    }

    private void cancel(UUID id, String reason) {
        var side = playing.remove(id);
        if (side == null) return;
        playing.remove(side.partner);
        var message = Component.text(reason, NamedTextColor.GRAY);
        var player = Bukkit.getPlayer(id);
        var partner = Bukkit.getPlayer(side.partner);
        if (eligible(player)) player.sendActionBar(message);
        if (eligible(partner)) partner.sendActionBar(message);
    }

    void forget(UUID id) {
        withdraw(id);
        cancel(id, "Target match ended");
    }

    void refresh(long now) {
        tick = now;
        while (!choices.isEmpty() && choices.firstEntry().getValue().expiresAt <= now) choices.pollFirstEntry();
        // Both sides enter together. Hits never extend the time limit or change expiry order.
        while (!playing.isEmpty() && playing.firstEntry().getValue().expiresAt <= now) {
            cancel(playing.firstEntry().getKey(), "Target match timed out");
        }
    }

    void clear() {
        choices.clear();
        playing.clear();
    }
}
