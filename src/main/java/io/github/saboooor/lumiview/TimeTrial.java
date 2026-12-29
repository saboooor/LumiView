package io.github.saboooor.lumiview;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** One private run on a measured course, sampled every two server ticks. */
final class TimeTrial {
    static final int MAX_CHECKPOINTS = 4;
    private static final int COUNTDOWN = 60;
    private static final int GROUP_COUNTDOWN = 300;

    enum Mode { SOLO, GUEST, HOST, JOIN }

    record BestKey(UUID runner, boolean lap) {}

    // Share the route and departure tick. Each runner owns their split, result and retry.
    record Countdown(long go, boolean group, boolean lap) {
        static Countdown start(long now, boolean group, boolean lap) {
            return new Countdown(now + (group ? GROUP_COUNTDOWN : COUNTDOWN), group, lap);
        }
    }

    private final Location start;
    private final Location finish;
    private final BoundingBox launch;
    private final BoundingBox goal;
    private final List<BoundingBox> checkpoints;
    private final Countdown countdown;
    private final ActivityLabels.Survey course;
    private final String label;
    private final Predicate<Player> sharedAccess;
    private Vector previous;
    private long split;
    private int passed;
    private long lastCheckpoint;

    TimeTrial(ActivityLabels.Survey course, Countdown countdown, String label, Predicate<Player> sharedAccess) {
        this.course = course;
        this.start = course.first();
        this.finish = course.last();
        this.launch = zone(start);
        this.goal = zone(finish);
        this.checkpoints = course.checkpoints().stream().map(TimeTrial::zone).toList();
        this.countdown = countdown;
        this.label = label;
        this.sharedAccess = sharedAccess;
    }

    // Allow players on mounts and on the lower half of a slab.
    private static BoundingBox zone(Location block) {
        double x = block.getBlockX(), y = block.getBlockY(), z = block.getBlockZ();
        return new BoundingBox(x - 1, y + .5, z - 1, x + 2, y + 4, z + 2);
    }

    private static void outline(Player player, Location corner, BlockOutline.Style style) {
        BlockOutline.draw(player, corner.clone().add(-1, 1.05, -1), 3, 0, 3, style);
    }

    static Component checkpointProblem(ActivityLabels.Survey survey, Location point) {
        if (tooClose(survey.first(), survey.last())) return separationHint();
        if (tooClose(point, survey.first()) || tooClose(point, survey.last())
                || survey.checkpoints().stream().anyMatch(mark -> tooClose(mark, point))) {
            return Component.text("Leave at least 5 blocks horizontally between marks.", NamedTextColor.GRAY);
        }
        return null;
    }

    static Component checkpoints(Player player, String label, List<Location> marks) {
        if (marks.isEmpty()) return Component.text("Checkpoints cleared. Start and finish kept.", NamedTextColor.AQUA);
        for (var mark : marks) outline(player, mark, BlockOutline.Style.ORANGE);
        return Component.text("Checkpoints · " + marks.size() + "/" + MAX_CHECKPOINTS + " · Best times reset ", NamedTextColor.GOLD)
                .append(Component.text("[Undo]", NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.runCommand("/" + label + " measure checkpoint undo")));
    }

    static Component preview(Player player, Location start, Location finish, String refresh, List<Location> checkpoints) {
        if (tooClose(start, finish)) return separationHint();
        outline(player, start, BlockOutline.Style.AQUA);
        outline(player, finish, BlockOutline.Style.LIME);
        Component course = Component.text("Start ", NamedTextColor.AQUA);
        var from = start;
        for (int i = 0; i < checkpoints.size(); i++) {
            var mark = checkpoints.get(i);
            outline(player, mark, BlockOutline.Style.ORANGE);
            course = course.append(Component.text("→ " + (i + 1) + " · " + CompassReading.bearing(from, mark), NamedTextColor.GOLD))
                    .appendNewline();
            from = mark;
        }
        course = course.append(Component.text("→ Finish · " + CompassReading.bearing(from, finish), NamedTextColor.GREEN));
        if (refresh == null) return course;
        return course.appendSpace().append(Component.text("[Time run]", NamedTextColor.GOLD)
                .clickEvent(ClickEvent.runCommand(refresh + " time")))
                .appendSpace().append(Component.text("[Lap]", NamedTextColor.GOLD)
                        .clickEvent(ClickEvent.runCommand(refresh + " lap")));
    }

    private static boolean tooClose(Location start, Location finish) {
        double dx = finish.getX() - start.getX(), dz = finish.getZ() - start.getZ();
        return dx * dx + dz * dz < 25;
    }

    private static Component separationHint() {
        return Component.text("Mark two floor blocks at least 5 blocks apart horizontally.", NamedTextColor.GRAY);
    }

    Countdown openStart(ActivityLabels.Survey survey, long now) {
        return course == survey && sharedAccess == null && countdown.group && countdown.go - now >= COUNTDOWN
                ? countdown : null;
    }

    Component checkStart(Player player) {
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return Component.text("Leave spectator mode to run.", NamedTextColor.GRAY);
        }
        if (course.expiresAt() <= countdown.go + 2) return Component.text("Re-mark the course for more time.", NamedTextColor.GRAY);
        if (tooClose(start, finish)) return separationHint();
        if (!launch.contains(player.getLocation().toVector())) {
            outline(player, start, BlockOutline.Style.AQUA);
            if (sharedAccess != null) {
                return Component.text("Stand in the aqua start and aim at the builder. ", NamedTextColor.GRAY)
                        .append(button("Start"));
            }
            return Component.text("Stand on the first mark at " + start.getBlockX() + ", " + start.getBlockY()
                    + ", " + start.getBlockZ() + ". ", NamedTextColor.GRAY).append(button("Start"));
        }
        return null;
    }

    Component begin(Player player, long now) {
        outline(player, start, BlockOutline.Style.AQUA);
        outline(player, finish, BlockOutline.Style.LIME);
        player.sendActionBar(Component.text("Ready · " + Math.ceilDiv(countdown.go - now, 20), NamedTextColor.GOLD));
        String directions;
        if (checkpoints.isEmpty()) {
            directions = countdown.lap ? "Stay in aqua until Go, then run to lime and back to aqua. "
                    : "Stay in aqua until Go, then cross the lime finish. ";
        } else {
            outlineNext(player);
            directions = "Stay in aqua until Go. Cross " + checkpoints.size()
                    + (checkpoints.size() == 1 ? " orange checkpoint" : " orange checkpoints in order")
                    + ", then lime. " + (countdown.lap ? "Retrace the route to aqua. " : "");
        }
        var prompt = Component.text(directions, NamedTextColor.AQUA);
        if (countdown.group) {
            String hint = sharedAccess == null ? "Friends can aim at you and use /" + label + " measure view group for "
                    + ActivityLabels.duration(GROUP_COUNTDOWN - COUNTDOWN) + ". "
                    : "Joined the group countdown. ";
            prompt = prompt.append(Component.text(hint, NamedTextColor.GRAY));
        }
        var best = course.bests().get(new BestKey(player.getUniqueId(), countdown.lap));
        if (best != null) prompt = prompt.append(Component.text("Your best · " + time(best) + " ", NamedTextColor.GREEN));
        return prompt.append(Component.text("[Cancel]", NamedTextColor.GOLD)
                .clickEvent(ClickEvent.runCommand("/" + label + " measure time stop")));
    }

    private Component button(String caption) {
        boolean host = sharedAccess == null;
        String route = countdown.lap ? "lap" : "time";
        if (countdown.group) route = host && countdown.lap ? "group lap" : "group";
        String command = "/" + label + (host ? " measure " : " measure view ") + route;
        return Component.text("[" + caption + "]", NamedTextColor.GOLD).clickEvent(ClickEvent.runCommand(command));
    }

    boolean advance(Player player, long tick) {
        if (player == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                || !HologramGroup.ACTIVITY.visibleTo(player) || !start.isWorldLoaded() || start.getWorld() != player.getWorld()) return false;
        if (tick >= course.expiresAt()) {
            player.sendActionBar(Component.text("Time trial ended · Measurement expired", NamedTextColor.GRAY));
            return false;
        }
        if (sharedAccess != null && !sharedAccess.test(player)) {
            player.sendActionBar(Component.text("Time trial cancelled · Sharing ended", NamedTextColor.GRAY));
            return false;
        }
        var feet = player.getLocation().toVector();
        long elapsed = tick - countdown.go;
        if (elapsed <= 0) {
            if (!launch.contains(feet)) {
                var early = Component.text("Early start.", NamedTextColor.YELLOW);
                player.sendActionBar(early);
                player.sendMessage(early.appendSpace().append(button("Retry")));
                return false;
            }
            if (elapsed == 0) {
                previous = feet;
                player.sendActionBar(Component.text("Go!", NamedTextColor.GREEN));
            } else if (elapsed % 20 == 0) {
                outline(player, start, BlockOutline.Style.AQUA);
                player.sendActionBar(Component.text("Ready · " + (-elapsed / 20), NamedTextColor.GOLD));
            }
        } else {
            double after = passCheckpoints(feet, elapsed);
            if (passed == checkpoints.size() && crossing(split == 0 ? goal : launch, feet) > after) {
                if (countdown.lap && split == 0) {
                    split = elapsed;
                    passed = 0;
                    previous = feet;
                    String next = checkpoints.isEmpty() ? "Back to aqua" : "Back through orange";
                    player.sendActionBar(Component.text("Turn · " + time(split) + " · " + next, NamedTextColor.GOLD));
                    outlineNext(player);
                    return true;
                }
                var result = Component.text("Finish · " + time(elapsed), NamedTextColor.GREEN);
                player.sendActionBar(result);
                if (split > 0) {
                    result = result.append(Component.text(" · Out " + time(split) + " · Back " + time(elapsed - split), NamedTextColor.AQUA));
                }
                player.sendMessage(recordFinish(player, result, elapsed).appendSpace().append(button("Again")));
                return false;
            }
            previous = feet;
            if (after >= 0) {
                player.sendActionBar(Component.text("Checkpoint " + passed + "/" + checkpoints.size() + " · " + time(elapsed),
                        NamedTextColor.GOLD));
                outlineNext(player);
                return true;
            }
            if ((elapsed - Math.max(split, lastCheckpoint)) % 10 == 0) {
                if (passed < checkpoints.size()) {
                    String bearing = CompassReading.bearing(feet.toLocation(start.getWorld()).subtract(0, 1, 0),
                            course.checkpoints().get(nextIndex()));
                    player.sendActionBar(Component.text("Orange " + (nextIndex() + 1) + " · " + bearing + " · " + time(elapsed),
                            NamedTextColor.GOLD));
                } else {
                    String direction = split > 0 ? "Back to aqua" : "Time";
                    player.sendActionBar(Component.text(direction + " · " + time(elapsed), NamedTextColor.AQUA));
                }
            }
        }
        if (elapsed % 20 == 0) outlineNext(player);
        return true;
    }

    // A fast rider can cross several zones per sample. Only accept them in travel order.
    private double passCheckpoints(Vector feet, long elapsed) {
        double after = -1;
        while (passed < checkpoints.size()) {
            double entry = crossing(checkpoints.get(nextIndex()), feet);
            if (entry <= after) break;
            after = entry;
            passed++;
            lastCheckpoint = elapsed;
        }
        return after;
    }

    private int nextIndex() {
        return split == 0 ? passed : checkpoints.size() - passed - 1;
    }

    private void outlineNext(Player player) {
        if (passed < checkpoints.size()) outline(player, course.checkpoints().get(nextIndex()), BlockOutline.Style.ORANGE);
        else if (split > 0) outline(player, start, BlockOutline.Style.AQUA);
        else outline(player, finish, BlockOutline.Style.LIME);
    }

    private Component recordFinish(Player runner, Component result, long elapsed) {
        var id = new BestKey(runner.getUniqueId(), countdown.lap);
        var best = course.bests().get(id);
        if (best == null || elapsed < best) course.bests().put(id, elapsed);
        if (best == null) return result;
        if (elapsed == best) return result.append(Component.text(" · Matched your best", NamedTextColor.AQUA));
        if (elapsed < best) return result.append(Component.text(" · New best by " + time(best - elapsed), NamedTextColor.GOLD));
        return result.append(Component.text(" · " + time(elapsed - best) + " behind your best", NamedTextColor.GRAY));
    }

    // A fast horse or boat can pass the entire finish between two samples.
    private double crossing(BoundingBox zone, Vector feet) {
        if (previous != null) {
            double fraction = entry(zone, previous, feet);
            if (fraction >= 0) return fraction;
        }
        return zone.contains(feet) ? 1 : -1;
    }

    // First fraction inside the zone, or -1 on a miss. A move along a
    // boundary must test that coordinate directly, without dividing by zero.
    static double entry(BoundingBox box, Vector from, Vector to) {
        var path = new Interval();
        return path.clip(from.getX(), to.getX(), box.getMinX(), box.getMaxX())
                && path.clip(from.getY(), to.getY(), box.getMinY(), box.getMaxY())
                && path.clip(from.getZ(), to.getZ(), box.getMinZ(), box.getMaxZ()) ? path.enter : -1;
    }

    private static final class Interval {
        private double enter;
        private double exit = 1;

        boolean clip(double from, double to, double min, double max) {
            if (from == to) return from >= min && from < max;
            double a = (min - from) / (to - from);
            double b = (max - from) / (to - from);
            enter = Math.max(enter, Math.min(a, b));
            exit = Math.min(exit, Math.max(a, b));
            return enter < exit;
        }
    }

    private static String time(long ticks) {
        return ticks / 20 + "." + ticks % 20 / 2 + "s";
    }
}
