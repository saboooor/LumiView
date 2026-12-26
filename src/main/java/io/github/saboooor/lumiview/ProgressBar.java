package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Each progress bar has only six possible immutable text values. */
final class ProgressBar {
    private static final int SEGMENTS = 5;
    private final Component[] steps = new Component[SEGMENTS + 1];

    ProgressBar(NamedTextColor color) {
        for (int filled = 0; filled <= SEGMENTS; filled++) {
            Component bar = Component.empty();
            if (filled > 0) bar = bar.append(Component.text("█".repeat(filled), color));
            if (filled < SEGMENTS) {
                bar = bar.append(Component.text("█".repeat(SEGMENTS - filled), NamedTextColor.DARK_GRAY));
            }
            steps[filled] = bar;
        }
    }

    Component at(int elapsed, int total) {
        if (total <= 0) return null;
        int filled = Math.clamp(Math.round((float) elapsed * SEGMENTS / total), 0, SEGMENTS);
        return steps[filled];
    }
}
