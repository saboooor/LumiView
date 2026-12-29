package io.github.saboooor.lumiview;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** A single private round. Never read a player's hands or announce an unanswered choice. */
final class HandGame {
    static final List<String> OPTIONS = List.of("rock", "paper", "shears", "stop");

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

    private final PartnerChoices<Move> choices = new PartnerChoices<>();
    private long tick;

    void command(Player player, String label, String[] args) {
        UUID id = player.getUniqueId();
        String action = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (action.equals("stop")) {
            choices.cancel(id);
            player.sendMessage(Component.text("Your choice is clear.", NamedTextColor.GRAY));
            return;
        }
        if (!PartnerChoices.eligible(player)) {
            forget(id);
            player.sendMessage(Component.text("You need to be visible with activity labels on to play.", NamedTextColor.GRAY));
            return;
        }
        if (!OPTIONS.contains(action)) {
            var pending = choices.pending(id);
            String hint = pending == null ? "Aim at each other within five blocks. Both pick within 15s."
                    : "You picked " + pending.value().name + " · " + ActivityLabels.duration(pending.expiresAt() - tick) + " left";
            var menu = Component.text(hint, NamedTextColor.AQUA).appendNewline();
            for (Move move : Move.values()) menu = menu.append(button(label, move.name)).appendSpace();
            player.sendMessage(pending == null ? menu : menu.append(button(label, "Stop")));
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
        var reply = choices.choose(id, partner.getUniqueId(), own, tick);
        if (reply == null) {
            player.sendMessage(Component.text("You picked " + own.name + " · Awaiting their choice for 15s. ", NamedTextColor.AQUA)
                    .append(button(label, "Stop")));
            return;
        }
        result(player, own, reply.value());
        result(partner, reply.value(), own);
    }

    private static Component button(String label, String action) {
        return Component.text("[" + action + "]", NamedTextColor.GOLD)
                .clickEvent(ClickEvent.runCommand("/" + label + " play " + action.toLowerCase(Locale.ROOT)));
    }

    private static void result(Player player, Move own, Move other) {
        String outcome = own == other ? "Tie" : own.beats(other) ? "You won" : "You lost";
        player.sendMessage(Component.text(outcome + " · You played " + own.name + ", they played " + other.name,
                own.beats(other) ? NamedTextColor.GREEN : NamedTextColor.GOLD));
    }

    void refresh(long now) {
        tick = now;
        choices.refresh(now);
    }

    void forget(UUID id) { choices.forget(id); }

    void clear() { choices.clear(); }
}
