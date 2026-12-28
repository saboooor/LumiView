package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Horse;

/** Compare the displayed precision of inherited traits, without gear or temporary effects. */
record HorseTraits(long tenthsOfHeart, long speedThousandths, long jumpThousandths) {
    static HorseTraits read(Horse horse) {
        return from(horse.getAttribute(Attribute.MAX_HEALTH), horse.getAttribute(Attribute.MOVEMENT_SPEED),
                horse.getAttribute(Attribute.JUMP_STRENGTH));
    }

    static HorseTraits from(AttributeInstance health, AttributeInstance speed, AttributeInstance jump) {
        if (health == null || speed == null || jump == null) return null;
        return new HorseTraits(Math.round(health.getBaseValue() * 5), Math.round(speed.getBaseValue() * 1000),
                Math.round(jump.getBaseValue() * 1000));
    }

    String description() {
        return tenthsOfHeart / 10.0 + " ♥\nSpeed " + speedThousandths / 1000.0 + " · Jump " + jumpThousandths / 1000.0;
    }

    Component compare(HorseTraits reference) {
        return Component.text("♥ ", NamedTextColor.WHITE).append(delta(tenthsOfHeart - reference.tenthsOfHeart, 10))
                .append(Component.text(" · Speed ")).append(delta(speedThousandths - reference.speedThousandths, 1000))
                .append(Component.text(" · Jump ")).append(delta(jumpThousandths - reference.jumpThousandths, 1000));
    }

    private static Component delta(long change, double scale) {
        if (change == 0) return Component.text("=", NamedTextColor.GRAY);
        return Component.text((change > 0 ? "+" : "") + change / scale, change > 0 ? NamedTextColor.GREEN : NamedTextColor.RED);
    }
}
