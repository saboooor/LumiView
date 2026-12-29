package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Base contributions from a single piece, in the slot where it belongs. */
record ArmorStats(int armor, int toughness, int resistance) {
    static final ArmorStats EMPTY = new ArmorStats(0, 0, 0);

    Component compare(ArmorStats next) {
        Component text = change("Armor ", armor, next.armor, "");
        if (toughness != 0 || next.toughness != 0) {
            text = text.append(change(" · Toughness ", toughness, next.toughness, ""));
        }
        if (resistance != 0 || next.resistance != 0) {
            text = text.append(change(" · Knockback resistance ", resistance, next.resistance, "%"));
        }
        return text;
    }

    private static Component change(String name, int before, int after, String unit) {
        var color = after > before ? NamedTextColor.GREEN : after < before ? NamedTextColor.RED : NamedTextColor.GRAY;
        return Component.text(name + before + unit + " → " + after + unit, color);
    }
}
