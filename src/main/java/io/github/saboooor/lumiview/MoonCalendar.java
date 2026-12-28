package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A private reading of the current phase and the next full moon in the normal eight-day cycle. */
record MoonCalendar(ActivityLabels labels) implements SneakInspections.Tool {
    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.BOOK || player.getInventory().getItemInOffHand().getType() != Material.CLOCK) return;
        var eye = player.getEyeLocation();
        var hit = Sightline.block(player, eye, 6);
        if (hit == null) return;
        var face = ClockFace.read(eye.getWorld());
        if (face != null) labels.showPrivateText(player, Sightline.label(eye, hit), reading(face), 80);
    }

    static Component reading(ClockFace face) {
        int days = switch (face.phase()) {
            case WAXING_GIBBOUS -> 1;
            case FIRST_QUARTER -> 2;
            case WAXING_CRESCENT -> 3;
            case NEW_MOON -> 4;
            case WANING_CRESCENT -> 5;
            case LAST_QUARTER -> 6;
            case WANING_GIBBOUS -> 7;
            case FULL_MOON -> 8;
        };
        return face.line().appendNewline().append(Component.text(
                "Next full moon · " + days + (days == 1 ? " day" : " days"), NamedTextColor.AQUA));
    }
}
