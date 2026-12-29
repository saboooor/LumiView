package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** Keep only the latest finish. Neither a time nor an invitation leaves the runner until both opt in. */
final class TrialComparisons {
    private record Finish(ActivityLabels.Survey course, TrialTime time) {}

    private final Map<UUID, Finish> latest = new HashMap<>();
    private final PartnerChoices<Finish> choices = new PartnerChoices<>();
    private final BiPredicate<Player, ActivityLabels.Survey> access;
    private long tick;

    TrialComparisons(BiPredicate<Player, ActivityLabels.Survey> access) {
        this.access = access;
    }

    Component finish(Player runner, ActivityLabels.Survey course, TrialTime time, Component report, String label) {
        if (!course.shared() || !access.test(runner, course)) return report;
        latest.put(runner.getUniqueId(), new Finish(course, time));
        return report.appendSpace().append(Component.text("[Compare]", NamedTextColor.AQUA)
                .hoverEvent(Component.text("Compare latest times. Aim at each other and click within 15s."))
                .clickEvent(ClickEvent.runCommand("/" + label + " measure compare")));
    }

    void command(Player player, String label, boolean stop) {
        UUID id = player.getUniqueId();
        choices.cancel(id);
        if (stop) {
            player.sendMessage(Component.text("Time comparison cancelled.", NamedTextColor.GRAY));
            return;
        }
        var own = latest.get(id);
        if (own == null || !PartnerChoices.eligible(player) || !access.test(player, own.course)) {
            player.sendMessage(Component.text("Finish a run on a shared course first.", NamedTextColor.GRAY));
            return;
        }
        var other = Sightline.sharingPartner(player);
        if (!PartnerChoices.eligible(other) || other.getWorld() != player.getWorld()) {
            player.sendMessage(Component.text("Aim at a visible runner within five blocks.", NamedTextColor.GRAY));
            return;
        }
        var reply = choices.choose(id, other.getUniqueId(), own, tick);
        if (reply == null) {
            player.sendMessage(Component.text("Compare " + TrialTime.time(own.time.total())
                    + " · Waiting for their choice for 15s. ", NamedTextColor.AQUA)
                    .append(Component.text("[Cancel]", NamedTextColor.GOLD)
                            .clickEvent(ClickEvent.runCommand("/" + label + " measure compare stop"))));
            return;
        }
        // A replacement share can have exactly the same marks. Bind consent to the original share.
        var theirs = reply.value();
        if (own.course != theirs.course || (own.time.turn() > 0) != (theirs.time.turn() > 0)
                || latest.get(other.getUniqueId()) != theirs || !access.test(other, theirs.course)) {
            var hint = Component.text("Finish the same shared course in the same mode to compare.", NamedTextColor.GRAY);
            player.sendMessage(hint);
            other.sendMessage(hint);
            return;
        }
        player.sendMessage(own.time.compare(theirs.time));
        other.sendMessage(theirs.time.compare(own.time));
    }

    void refresh(long now) {
        tick = now;
        choices.refresh(now);
        if (!latest.isEmpty() && now % 20 == 0) latest.values().removeIf(finish -> finish.course.expiresAt() <= now);
    }

    void forget(UUID id) {
        latest.remove(id);
        choices.forget(id);
    }

    void clear() {
        latest.clear();
        choices.clear();
    }
}
