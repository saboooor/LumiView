package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** One powered stretch, or two separated by an ordinary rail at the bend. */
record RailPower(long first, long second) {
    // One directly powered rail reaches up to eight more in each direction, including slopes.
    private static final int SPAN = 17;

    long inputs() {
        return Math.ceilDiv(first, SPAN) + Math.ceilDiv(second, SPAN);
    }

    boolean direct(long index) {
        if (index < first) return center(index, first);
        return index > first && center(index - first - 1, second);
    }

    private static boolean center(long index, long length) {
        long offset = index % SPAN;
        long size = Math.min(SPAN, length - index + offset);
        return offset == size / 2;
    }

    Component summary() {
        long count = inputs();
        String track = (first + second) + " powered rails" + (second > 0 ? " · 1 ordinary curve" : "");
        return Component.text(track, NamedTextColor.GOLD).appendNewline()
                .append(Component.text(count + (count == 1 ? " direct input" : " direct inputs"), NamedTextColor.RED));
    }
}
