package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.IronGolem;

/** Forecast one heal and the supplies needed to reach the server's effective health cap. */
final class Healing {
    private Healing() {}

    static Component iron(IronGolem golem, int stack) {
        var maximum = golem.getAttribute(Attribute.MAX_HEALTH);
        return maximum == null ? null : preview("One ingot", golem.getHealth(), maximum.getValue(), 25, stack);
    }

    static Component preview(String unit, double health, double maximum, long gain, int stack) {
        float current = (float) health, limit = (float) maximum;
        if (!Float.isFinite(current) || !Float.isFinite(limit) || current <= 0 || limit <= 0
                || gain <= 0 || stack < 1) return null;
        if (current >= limit) return Component.text("Already at full health", NamedTextColor.GREEN);
        float after = Math.min(limit, current + gain);
        if (after == current) return null;
        long needed = uses(current, limit, gain);
        return Component.text(unit + " · " + hearts(current) + " → " + hearts(after) + " ♥ · " + needed + " to full",
                stack >= needed ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
    }

    private static long uses(float current, float limit, long gain) {
        // Fractional health rounds after each heal. Bound the replay at Paper's default health cap.
        int steps = 0;
        while (current < limit && current != (long) current && steps < 1024) {
            current += gain;
            steps++;
        }
        if (current >= limit) return steps;
        return (long) (steps + Math.ceil(((double) limit - current) / gain));
    }

    static double hearts(double points) {
        double tenths = (float) points * 5;
        return Math.round(tenths) / 10.0;
    }
}
