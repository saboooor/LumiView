package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Horse;

/** Save the inherited values at full precision. Only the displayed comparison is rounded. */
record HorseTraits(double hearts, double speed, double jump) {
    static HorseTraits read(Horse horse) {
        return from(horse.getAttribute(Attribute.MAX_HEALTH), horse.getAttribute(Attribute.MOVEMENT_SPEED),
                horse.getAttribute(Attribute.JUMP_STRENGTH));
    }

    static HorseTraits from(AttributeInstance health, AttributeInstance speed, AttributeInstance jump) {
        if (health == null || speed == null || jump == null) return null;
        return new HorseTraits(health.getBaseValue() / 2, speed.getBaseValue(), jump.getBaseValue());
    }

    String description() {
        return rounded(hearts, 10) + " ♥\nSpeed " + rounded(speed, 1000) + " · Jump " + rounded(jump, 1000);
    }

    Component compare(HorseTraits reference) {
        return Component.text("♥ ", NamedTextColor.WHITE).append(delta(hearts, reference.hearts, 10))
                .append(Component.text(" · Speed ")).append(delta(speed, reference.speed, 1000))
                .append(Component.text(" · Jump ")).append(delta(jump, reference.jump, 1000));
    }

    Component foal(HorseTraits other) {
        return Component.text("Foal · " + range(hearts, other.hearts, 7.5, 15, 10) + " ♥", NamedTextColor.GOLD)
                .append(Component.text(" · Speed " + range(speed, other.speed, .1125f, .3375f, 1000)
                        + " · Jump " + range(jump, other.jump, .4f, 1, 1000), NamedTextColor.AQUA));
    }

    // Vanilla clamps the parents, adds 15% of the species range on either side, then
    // reflects rolls outside the limits back in. The limits themselves are the extrema.
    private static String range(double first, double second, double low, double high, double scale) {
        double weaker = Math.clamp(Math.min(first, second), low, high);
        double stronger = Math.clamp(Math.max(first, second), low, high);
        double spread = .15 * (high - low);
        return rounded(Math.max(low, weaker - spread), scale) + "–" + rounded(Math.min(high, stronger + spread), scale);
    }

    private static double rounded(double value, double scale) {
        return Math.round(value * scale) / scale;
    }

    private static Component delta(double value, double reference, double scale) {
        long change = Math.round(value * scale) - Math.round(reference * scale);
        if (change == 0) return Component.text("=", NamedTextColor.GRAY);
        return Component.text((change > 0 ? "+" : "") + change / scale, change > 0 ? NamedTextColor.GREEN : NamedTextColor.RED);
    }
}
