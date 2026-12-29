package io.github.saboooor.lumiview;

import java.util.List;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Cumulative server ticks for one completed route. Compare against a single best run. */
record TrialTime(long total, long turn, List<Long> checkpoints) {
    TrialTime {
        checkpoints = List.copyOf(checkpoints);
    }

    static String time(long ticks) {
        return ticks / 20 + "." + ticks % 20 / 2 + "s";
    }

    Component pace(int index, long elapsed) {
        long gap = elapsed - checkpoints.get(index);
        if (gap == 0) return Component.text(" · On pace", NamedTextColor.AQUA);
        return gap < 0 ? Component.text(" · " + time(-gap) + " ahead", NamedTextColor.GREEN)
                : Component.text(" · " + time(gap) + " behind", NamedTextColor.GRAY);
    }

    Component report(Component result, TrialTime best) {
        if (turn > 0) {
            result = result.append(Component.text(" · Out " + time(turn) + " · Back " + time(total - turn), NamedTextColor.AQUA));
        }
        if (best != null) {
            long gap = total - best.total;
            result = result.append(gap == 0 ? Component.text(" · Matched your best", NamedTextColor.AQUA)
                    : gap < 0 ? Component.text(" · New best by " + time(-gap), NamedTextColor.GOLD)
                    : Component.text(" · " + time(gap) + " behind your best", NamedTextColor.GRAY));
        }
        if (checkpoints.isEmpty()) return result;
        return result.appendSpace().append(NoteItems.copy("Copy splits", splits(best)));
    }

    Component compare(TrialTime other) {
        long gap = total - other.total;
        String result = gap == 0 ? "Tie" : time(Math.abs(gap)) + (gap < 0 ? " ahead" : " behind");
        var summary = Component.text("You " + time(total) + " · Them " + time(other.total) + " · ", NamedTextColor.AQUA)
                .append(Component.text(result, gap < 0 ? NamedTextColor.GREEN : NamedTextColor.GOLD));
        if (turn == 0 && checkpoints.isEmpty()) return summary;
        return summary.appendSpace().append(NoteItems.copy("Copy gaps", splits(other)));
    }

    private String splits(TrialTime best) {
        // Keep every line short enough for a book and quill, even with a signed gap.
        var rows = new StringJoiner("\n");
        int out = turn == 0 ? checkpoints.size() : checkpoints.size() / 2;
        for (int i = 0; i < checkpoints.size(); i++) {
            if (i == out) rows.add(row("Turn", turn, best == null ? null : best.turn));
            String mark = i < out ? "#" + (i + 1) : "R" + (checkpoints.size() - i);
            rows.add(row(mark, checkpoints.get(i), best == null ? null : best.checkpoints.get(i)));
        }
        if (turn > 0 && checkpoints.isEmpty()) rows.add(row("Turn", turn, best == null ? null : best.turn));
        rows.add(row("End", total, best == null ? null : best.total));
        return rows.toString();
    }

    private static String row(String name, long elapsed, Long best) {
        String row = name + " " + time(elapsed);
        if (best == null) return row;
        long gap = elapsed - best;
        return row + (gap == 0 ? " =" : (gap < 0 ? " -" : " +") + time(Math.abs(gap)));
    }
}
