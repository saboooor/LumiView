package io.github.saboooor.lumiview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;

/** East is +X and south is +Z, so a right turn takes (x, z) to (-z, x). */
enum PlanOrientation {
    RIGHT("Turned right"), LEFT("Turned left"), HALF("Turned 180°"),
    FLIP_X("Flipped east/west"), FLIP_Z("Flipped north/south");

    final String result;

    PlanOrientation(String result) {
        this.result = result;
    }

    static PlanOrientation from(String action) {
        return switch (action) {
            case "rotate", "right" -> RIGHT;
            case "left" -> LEFT;
            case "half" -> HALF;
            case "mirror", "x" -> FLIP_X;
            case "z" -> FLIP_Z;
            default -> null;
        };
    }

    Location apply(Location origin, Location point) {
        double x = origin.getX(), z = origin.getZ();
        double dx = point.getX() - x, dz = point.getZ() - z;
        return switch (this) {
            case RIGHT -> point.clone().set(x - dz, point.getY(), z + dx);
            case LEFT -> point.clone().set(x + dz, point.getY(), z - dx);
            case HALF -> point.clone().set(x - dx, point.getY(), z - dz);
            case FLIP_X -> point.clone().set(x - dx, point.getY(), point.getZ());
            case FLIP_Z -> point.clone().set(point.getX(), point.getY(), z - dz);
        };
    }

    static Component controls(String label) {
        String command = "/" + label + " measure ";
        return Component.text("Around first corner ", NamedTextColor.GRAY)
                .append(button("Left", command + "rotate left")).appendSpace()
                .append(button("Right", command + "rotate right")).appendSpace()
                .append(button("Flip X", command + "mirror x")).appendSpace()
                .append(button("Flip Z", command + "mirror z"));
    }

    private static Component button(String name, String command) {
        return Component.text("[" + name + "]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand(command));
    }
}
