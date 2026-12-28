package io.github.saboooor.lumiview;

import io.papermc.paper.event.block.TargetHitEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

/** Read the score of this hit, even if a previous shot is still powering the target. */
final class TargetScores implements Listener, SneakInspections.Tool {
    private record Card(long expiresAt, List<Integer> hits) {
        int total() { return hits.stream().mapToInt(Integer::intValue).sum(); }
    }

    static final int HITS = 5;
    final TargetMatches matches = new TargetMatches();
    private final LinkedHashMap<UUID, Card> cards = new LinkedHashMap<>();
    private long tick;

    static boolean practiceTool(ItemStack item) {
        return switch (item.getType()) {
            case BOW, CROSSBOW, TRIDENT, ARROW, TIPPED_ARROW, SPECTRAL_ARROW, SNOWBALL, EGG,
                    BLUE_EGG, BROWN_EGG, WIND_CHARGE -> true;
            default -> false;
        };
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() == Material.TARGET) {
            if (NoteItems.visible(held)) matches.choose(player);
            return;
        }
        if (held.getType() != Material.CLOCK || player.getGameMode() == GameMode.SPECTATOR) return;
        var off = player.getInventory().getItemInOffHand();
        if (off.getType() != Material.TARGET && off.getType() != Material.WRITABLE_BOOK) return;
        if (!NoteItems.visible(held) || !NoteItems.visible(off)) return;
        UUID id = player.getUniqueId();
        if (off.getType() == Material.TARGET) {
            player.sendActionBar(matches.status(id));
        } else {
            var card = cards.get(id);
            player.sendActionBar(card == null ? Component.text("No active scorecard", NamedTextColor.GRAY)
                    : Component.text("Scorecard " + card.hits.size() + "/" + HITS + " · " + card.total() + " pts · "
                            + ActivityLabels.duration(card.expiresAt - tick) + " left", NamedTextColor.GOLD));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(TargetHitEvent event) {
        var shot = event.getEntity();
        if (!(shot.getShooter() instanceof Player player) || !player.isOnline() || player.isDead()
                || !HologramGroup.ACTIVITY.visibleTo(player)) return;
        var target = event.getHitBlock();
        if (target == null) return;
        var point = target.getLocation();
        if (player.getWorld() != point.getWorld() || !player.isChunkSent(Chunk.getChunkKey(point))) return;
        int score = event.getSignalStrength();
        var line = score == 15 ? Component.text("Bullseye · 15/15", NamedTextColor.GOLD)
                : Component.text("Target · " + score + "/15", NamedTextColor.YELLOW);
        var origin = shot.getOrigin();
        if (origin != null && origin.getWorld() == point.getWorld()) {
            double range = origin.distance(point.add(.5, .5, .5));
            if (Double.isFinite(range)) {
                line = line.append(Component.text(" · " + Math.round(range * 10) / 10.0 + " blocks", NamedTextColor.AQUA));
            }
        }
        if (NoteItems.recording(player)) {
            int hits = recordHit(player, score);
            line = line.append(Component.text(" · Hit " + hits + "/" + HITS, NamedTextColor.WHITE));
        } else {
            cards.remove(player.getUniqueId());
        }
        player.sendActionBar(matches.score(player, score, line));
    }

    private int recordHit(Player player, int score) {
        var id = player.getUniqueId();
        var card = cards.computeIfAbsent(id, ignored -> new Card(tick + 1200, new ArrayList<>(HITS)));
        var hits = card.hits();
        hits.add(score);
        if (hits.size() == HITS) {
            cards.remove(id);
            String total = card.total() + "/" + HITS * 15;
            String order = hits.stream().map(String::valueOf).collect(Collectors.joining(" "));
            var copy = NoteItems.copy("Copy score", "Target practice\n" + order + "\nTotal " + total);
            player.sendMessage(Component.text("Target practice · " + total + " · " + order, NamedTextColor.GOLD)
                    .appendSpace().append(copy));
        }
        return hits.size();
    }

    void refresh(long now) {
        tick = now;
        matches.refresh(now);
        // Each card has one fixed deadline from the first hit, so the oldest always expires first.
        while (!cards.isEmpty() && cards.firstEntry().getValue().expiresAt <= now) cards.pollFirstEntry();
    }

    void forget(UUID id) {
        matches.forget(id);
        cards.remove(id);
    }

    void clear() {
        matches.clear();
        cards.clear();
    }
}
