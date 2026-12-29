package io.github.saboooor.lumiview;

import static io.github.saboooor.lumiview.PartnerChoices.eligible;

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

/** Private reaction tests. Measure input on the server tick of the sneak event. */
final class ReactionGame implements SneakInspections.Tool {
    private static final int WINDOW = 100;
    private static final Component WAIT = Component.text("Release sneak · Wait for Go", NamedTextColor.GOLD);
    private static final Component GO = Component.text("Go! · Tap sneak", NamedTextColor.GREEN);
    private static final Component LATE = Component.text("Reaction · Time's up", NamedTextColor.GRAY);
    private static final Component CANCEL = Component.text("Reaction match ended", NamedTextColor.GRAY);
    private final PartnerChoices<Void> choices = new PartnerChoices<>();
    private final Map<UUID, Round> rounds = new HashMap<>();
    private final Map<UUID, Integer> bests = new HashMap<>();
    private long tick;

    private static final class Round {
        final UUID first;
        final UUID second;
        final int delay = ThreadLocalRandom.current().nextInt(40, 100);
        int since = Bukkit.getCurrentTick();
        boolean started;
        int firstTime = WINDOW;
        int secondTime = WINDOW;
        boolean ended;

        Round(UUID first, UUID second) {
            this.first = first;
            this.second = second;
        }

        void respond(Player player, int elapsed) {
            boolean host = first.equals(player.getUniqueId());
            if (elapsed >= WINDOW || (host ? firstTime : secondTime) < WINDOW) return;
            if (host) firstTime = elapsed;
            else secondTime = elapsed;
            player.sendActionBar(Component.text("Reaction · " + elapsed + "t · Waiting for result", NamedTextColor.AQUA));
        }

        private static String time(int ticks) { return ticks == WINDOW ? "No tap" : ticks + "t"; }

        static void result(Player player, int own, int other) {
            String outcome = own == other ? "Tie" : own < other ? "You won" : "They won";
            player.sendActionBar(Component.text("Reaction · " + outcome + " · " + time(own) + " vs " + time(other),
                    own < other ? NamedTextColor.GREEN : NamedTextColor.GOLD));
        }
    }

    private static boolean tools(Player player, ItemStack held) {
        if (held.getType() != Material.BLAZE_ROD) return false;
        var clock = player.getInventory().getItemInOffHand();
        return clock.getType() == Material.CLOCK && NoteItems.visible(held) && NoteItems.visible(clock);
    }

    private static boolean ready(Player player) {
        return eligible(player) && tools(player, player.getInventory().getItemInMainHand());
    }

    private static boolean nearby(Player a, Player b) {
        return a.getWorld() == b.getWorld() && a.getEyeLocation().distanceSquared(b.getEyeLocation()) <= 36
                && Sightline.tracked(a, b) && Sightline.tracked(b, a);
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (!tools(player, held) || !eligible(player)) return;
        UUID id = player.getUniqueId();
        var round = rounds.get(id);
        if (round != null) {
            int elapsed = Bukkit.getCurrentTick() - round.since;
            if (!round.started) {
                cancel(round, id);
                player.sendActionBar(Component.text("Reaction · Too soon", NamedTextColor.RED));
            } else if (round.second != null) {
                round.respond(player, elapsed);
            } else {
                rounds.remove(id);
                if (elapsed >= WINDOW) player.sendActionBar(LATE);
                else {
                    int best = bests.merge(id, elapsed, Math::min);
                    player.sendActionBar(Component.text("Reaction · " + elapsed + "t · Best " + best + "t", NamedTextColor.GREEN));
                }
            }
            return;
        }
        var hit = Sightline.trace(player, player.getEyeLocation(), 5, Player.class);
        if (hit != null && hit.getHitBlock() != null && hit.getHitBlock().getType() == Material.TARGET) {
            choices.forget(id);
            rounds.put(id, new Round(id, null));
            player.sendActionBar(WAIT);
        } else if (hit != null && hit.getHitEntity() instanceof Player partner && eligible(partner)
                && nearby(player, partner) && !rounds.containsKey(partner.getUniqueId())) {
            UUID other = partner.getUniqueId();
            if (choices.choose(id, other, null, tick) == null) {
                player.sendActionBar(Component.text("Ask them to aim back with a rod and clock · 15s", NamedTextColor.AQUA));
                return;
            }
            if (!ready(partner)) {
                player.sendActionBar(CANCEL);
                return;
            }
            var match = new Round(id, other);
            rounds.put(id, match);
            rounds.put(other, match);
            player.sendActionBar(WAIT);
            partner.sendActionBar(WAIT);
        } else if (choices.cancel(id)) {
            player.sendActionBar(Component.text("Reaction request cleared", NamedTextColor.GRAY));
        }
    }

    void refresh(long tick) {
        this.tick = tick;
        choices.refresh(tick);
        if (rounds.isEmpty()) return;
        int now = Bukkit.getCurrentTick();
        // The two player IDs point to the same round. Advance it once before removing either side.
        rounds.forEach((id, round) -> {
            if (id.equals(round.first)) round.ended = !advance(round, now);
        });
        rounds.values().removeIf(round -> round.ended);
    }

    private static boolean advance(Round round, int now) {
        var first = Bukkit.getPlayer(round.first);
        var second = round.second == null ? null : Bukkit.getPlayer(round.second);
        if (!ready(first) || round.second != null && (!ready(second) || !nearby(first, second))) {
            if (round.second != null) {
                if (eligible(first)) first.sendActionBar(CANCEL);
                if (eligible(second)) second.sendActionBar(CANCEL);
            }
            return false;
        }
        int elapsed = now - round.since;
        Component cue;
        boolean done = false;
        if (round.started) {
            // Wait for both replies. The slower tap must not start another challenge.
            if (elapsed < WINDOW && (round.firstTime == WINDOW || round.secondTime == WINDOW)) return true;
            if (round.firstTime < WINDOW || round.secondTime < WINDOW) {
                Round.result(first, round.firstTime, round.secondTime);
                Round.result(second, round.secondTime, round.firstTime);
                return false;
            }
            cue = LATE;
            done = true;
        } else if (elapsed >= round.delay) {
            if (first.isSneaking() || second != null && second.isSneaking()) {
                cue = Component.text("Reaction · Release sneak before Go", NamedTextColor.GRAY);
                done = true;
            } else {
                round.started = true;
                round.since = now;
                cue = GO;
            }
        } else {
            if (elapsed < 20 || elapsed % 20 >= 2) return true;
            cue = WAIT;
        }
        first.sendActionBar(cue);
        if (second != null) second.sendActionBar(cue);
        return !done;
    }

    private void cancel(Round round, UUID id) {
        rounds.remove(round.first);
        if (round.second == null) return;
        rounds.remove(round.second);
        var other = Bukkit.getPlayer(id.equals(round.first) ? round.second : round.first);
        if (eligible(other)) other.sendActionBar(CANCEL);
    }

    void forget(UUID id) {
        choices.forget(id);
        var round = rounds.get(id);
        if (round != null) cancel(round, id);
        bests.remove(id);
    }

    void clear() {
        choices.clear();
        rounds.clear();
        bests.clear();
    }
}
