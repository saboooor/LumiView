package io.github.saboooor.lumiview;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** Private rounds and first-to-two matches. No inventory reads or unsolicited invitations. */
final class HandGame {
    static final List<String> OPTIONS = List.of("rock", "paper", "shears", "match", "stop");
    static final List<String> MATCH_OPTIONS = List.of("rock", "paper", "shears", "stop");

    private enum Move {
        ROCK("Rock"), PAPER("Paper"), SHEARS("Shears");

        final String name;

        Move(String name) { this.name = name; }

        boolean beats(Move other) {
            return switch (this) {
                case ROCK -> other == SHEARS;
                case PAPER -> other == ROCK;
                case SHEARS -> other == PAPER;
            };
        }
    }

    private record Pick(Move move, boolean match, String label) {}
    private record Score(UUID other, int wins, int losses, long expiresAt) {
        String text() { return "You " + wins + " · Them " + losses; }
    }

    private final PartnerChoices<Pick> choices = new PartnerChoices<>();
    private final LinkedHashMap<UUID, Score> scores = new LinkedHashMap<>();
    private long tick;

    void command(Player player, String label, String[] args) {
        UUID id = player.getUniqueId();
        boolean match = args.length >= 2 && args[1].equalsIgnoreCase("match");
        int index = match ? 2 : 1;
        String action = args.length == index + 1 ? args[index].toLowerCase(Locale.ROOT) : "";
        if (action.equals("stop")) {
            choices.cancel(id);
            player.sendMessage(Component.text(endMatch(id) ? "Match ended." : "Your choice is clear.", NamedTextColor.GRAY));
            return;
        }
        if (!PartnerChoices.eligible(player)) {
            forget(id);
            player.sendMessage(Component.text("You need to be visible with activity labels on to play.", NamedTextColor.GRAY));
            return;
        }
        var score = scores.get(id);
        if (!MATCH_OPTIONS.contains(action)) {
            var pending = choices.pending(id);
            String hint = pending == null ? "Aim at each other within five blocks. Both pick within 15s."
                    : "You picked " + pending.value().move.name + " · " + ActivityLabels.duration(pending.expiresAt() - tick) + " left";
            if (score != null) hint += " · " + score.text() + " · Match " + ActivityLabels.duration(score.expiresAt - tick) + " left";
            boolean playing = match || score != null || pending != null && pending.value().match;
            if (match && pending != null && !pending.value().match) hint = "Single round · " + hint;
            var prompt = Component.text(hint, NamedTextColor.AQUA).appendNewline();
            if (playing) prompt = prompt.append(Component.text("First to 2 · ", NamedTextColor.AQUA));
            player.sendMessage(menu(prompt, label, playing, pending != null || score != null));
            return;
        }
        Player partner = Sightline.sharingPartner(player);
        if (!PartnerChoices.eligible(partner) || player.getWorld() != partner.getWorld()) {
            choices.cancel(id);
            player.sendMessage(Component.text("No choice saved. Aim at a visible player within five blocks with activity labels on.",
                    NamedTextColor.GRAY));
            return;
        }
        Move own = Move.valueOf(action.toUpperCase(Locale.ROOT));
        var other = partner.getUniqueId();
        if (score != null && (!match || !score.other.equals(other))) {
            endMatch(id);
            score = null;
        }
        var pick = new Pick(own, match, label);
        var reply = choices.choose(id, other, pick, tick);
        if (reply == null) {
            player.sendMessage(Component.text((match ? "First to 2 · " : "") + "You picked " + own.name
                    + " · Awaiting their choice for 15s. ", NamedTextColor.AQUA).append(button(label, "Stop", " stop")));
            return;
        }
        var theirs = reply.value();
        if (match != theirs.match) {
            var hint = Component.text("Pick the same mode. Both choices cleared. ", NamedTextColor.GRAY);
            player.sendMessage(hint.append(button(label, "Play", "")));
            partner.sendMessage(hint.append(button(theirs.label, "Play", "")));
            return;
        }
        if (!match) {
            result(player, pick, theirs.move, null);
            result(partner, theirs, own, null);
            return;
        }
        int wins = (score == null ? 0 : score.wins) + (own.beats(theirs.move) ? 1 : 0);
        int losses = (score == null ? 0 : score.losses) + (theirs.move.beats(own) ? 1 : 0);
        var mine = new Score(other, wins, losses, tick + 1200);
        var rival = new Score(id, losses, wins, mine.expiresAt);
        if (wins == 2 || losses == 2) {
            endMatch(id);
        } else {
            scores.putLast(id, mine);
            scores.putLast(other, rival);
        }
        result(player, pick, theirs.move, mine);
        result(partner, theirs, own, rival);
    }

    private static Component menu(Component menu, String label, boolean match, boolean stop) {
        for (Move move : Move.values()) {
            String suffix = (match ? " match " : " ") + move.name.toLowerCase(Locale.ROOT);
            menu = menu.append(button(label, move.name, suffix)).appendSpace();
        }
        if (!match) menu = menu.append(button(label, "First to 2", " match")).appendSpace();
        return stop ? menu.append(button(label, "Stop", " stop")) : menu;
    }

    private static Component button(String label, String text, String suffix) {
        return Component.text("[" + text + "]", NamedTextColor.GOLD)
                .clickEvent(ClickEvent.runCommand("/" + label + " play" + suffix));
    }

    private static void result(Player player, Pick own, Move other, Score score) {
        String outcome = own.move == other ? "Tie" : own.move.beats(other) ? "You won" : "You lost";
        var line = Component.text(outcome + " · You played " + own.move.name + ", they played " + other.name,
                own.move.beats(other) ? NamedTextColor.GREEN : NamedTextColor.GOLD);
        if (score == null) {
            player.sendMessage(line.appendSpace().append(button(own.label, "Again", "")));
        } else if (score.wins == 2 || score.losses == 2) {
            String title = score.wins == 2 ? "Match won" : "Match lost";
            player.sendMessage(line.appendNewline().append(Component.text(title + " · " + score.text() + " ", NamedTextColor.AQUA))
                    .append(button(own.label, "Rematch", " match")));
        } else {
            var prompt = line.appendNewline().append(Component.text(score.text() + " · First to 2", NamedTextColor.AQUA));
            player.sendMessage(menu(prompt.appendNewline(), own.label, true, true));
        }
    }

    private boolean endMatch(UUID id) {
        var score = scores.remove(id);
        if (score == null) return false;
        scores.remove(score.other);
        // An active player can only be waiting for the next round with this opponent.
        choices.cancel(score.other);
        return true;
    }

    void refresh(long now) {
        tick = now;
        choices.refresh(now);
        while (!scores.isEmpty() && scores.firstEntry().getValue().expiresAt <= now) {
            var id = scores.firstEntry().getKey();
            choices.cancel(id);
            endMatch(id);
        }
    }

    void forget(UUID id) {
        choices.forget(id);
        endMatch(id);
    }

    void clear() {
        choices.clear();
        scores.clear();
    }
}
