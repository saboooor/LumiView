package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A short private reaction test. Measure input on the server tick of the sneak event. */
final class ReactionGame implements SneakInspections.Tool {
    private static final int WINDOW = 100;
    private static final Component WAIT = Component.text("Release sneak · Wait for Go", NamedTextColor.GOLD);
    private static final Component GO = Component.text("Go! · Tap sneak", NamedTextColor.GREEN);
    private static final Component LATE = Component.text("Reaction · Time's up", NamedTextColor.GRAY);
    private final Map<UUID, Round> rounds = new HashMap<>();
    private final Map<UUID, Integer> bests = new HashMap<>();

    private static final class Round {
        final int delay = ThreadLocalRandom.current().nextInt(40, 100);
        int since = Bukkit.getCurrentTick();
        boolean started;
    }

    private static boolean ready(Player player, ItemStack held) {
        if (held.getType() != Material.BLAZE_ROD || !PartnerChoices.eligible(player)) return false;
        var clock = player.getInventory().getItemInOffHand();
        return clock.getType() == Material.CLOCK && NoteItems.visible(held) && NoteItems.visible(clock);
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (!ready(player, held)) return;
        UUID id = player.getUniqueId();
        var round = rounds.remove(id);
        if (round != null) {
            int elapsed = Bukkit.getCurrentTick() - round.since;
            if (!round.started) {
                player.sendActionBar(Component.text("Reaction · Too soon", NamedTextColor.RED));
            } else if (elapsed >= WINDOW) {
                player.sendActionBar(LATE);
            } else {
                int best = bests.merge(id, elapsed, Math::min);
                player.sendActionBar(Component.text("Reaction · " + elapsed + "t · Best " + best + "t", NamedTextColor.GREEN));
            }
            return;
        }
        var hit = Sightline.block(player, player.getEyeLocation(), 5);
        if (hit == null || hit.getHitBlock().getType() != Material.TARGET) return;
        rounds.put(id, new Round());
        player.sendActionBar(WAIT);
    }

    void refresh() {
        if (rounds.isEmpty()) return;
        int now = Bukkit.getCurrentTick();
        rounds.entrySet().removeIf(entry -> {
            var player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !ready(player, player.getInventory().getItemInMainHand())) return true;
            var round = entry.getValue();
            int elapsed = now - round.since;
            if (round.started) {
                if (elapsed < WINDOW) return false;
                player.sendActionBar(LATE);
                return true;
            }
            if (elapsed >= round.delay) {
                if (player.isSneaking()) {
                    player.sendActionBar(Component.text("Reaction · Release sneak before Go", NamedTextColor.GRAY));
                    return true;
                }
                round.started = true;
                round.since = now;
                player.sendActionBar(GO);
            } else if (elapsed >= 20 && elapsed % 20 < 2) {
                player.sendActionBar(WAIT);
            }
            return false;
        });
    }

    void forget(UUID id) {
        rounds.remove(id);
        bests.remove(id);
    }

    void clear() {
        rounds.clear();
        bests.clear();
    }
}
