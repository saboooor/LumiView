package io.github.saboooor.lumiview;

import io.papermc.paper.world.MoonPhase;
import java.time.LocalTime;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.World;

/** The visible minute and moon phase, independent of the clock item's own tooltip. */
record ClockFace(int minute, MoonPhase phase) {
    static ClockFace read(World world) {
        if (!world.hasSkyLight() || world.isFixedTime()) return null;
        // The vanilla day starts at 06:00. Multiply before dividing to keep minute boundaries exact.
        int minute = (int) ((world.getTime() + 6000) % 24000 * 60 / 1000);
        return new ClockFace(minute, world.getMoonPhase());
    }

    Component line() {
        LocalTime time = LocalTime.of(minute / 60, minute % 60);
        String name = phase.name().replace('_', ' ');
        String moon = name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
        return Component.text(time + " · " + moon, NamedTextColor.GOLD);
    }
}
