package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

/** A short chat guide. Navigation only runs help commands and respects the alias used. */
enum PlayerGuide {
    SHELVES("Shelves"), PLACE("Place items"), EDIT("Edit displays"),
    INSPECT("Inspect"), FARM("Farm"), WORKSHOP("Workshop"),
    EXPLORE("Explore"), SETTINGS("Settings");

    static final List<String> TOPICS = Arrays.stream(values()).map(PlayerGuide::topic).toList();
    private final String title;

    PlayerGuide(String title) { this.title = title; }

    private String topic() { return name().toLowerCase(Locale.ROOT); }

    private static Component button(String text, String command) {
        return Component.text("[" + text + "]", NamedTextColor.AQUA)
                .hoverEvent(Component.text(command, NamedTextColor.GRAY)).clickEvent(ClickEvent.runCommand(command));
    }

    static Component menu(String label) {
        Component menu = Component.text("LumiView · Choose a topic", NamedTextColor.GOLD);
        int column = 0;
        for (PlayerGuide page : values()) {
            menu = menu.append(column++ % 3 == 0 ? Component.newline() : Component.space())
                    .append(button(page.title, "/" + label + " help " + page.topic()));
        }
        return menu.append(Component.newline()).append(Component.text(
                "Type /" + label + " help and press Tab for topics.", NamedTextColor.GRAY));
    }

    static Component page(String label, String topic, ConfigurationSection config, Player player) {
        for (PlayerGuide page : values()) {
            if (!page.topic().equalsIgnoreCase(topic)) continue;
            Component text = Component.text("LumiView · " + page.title + "  ", NamedTextColor.GOLD)
                    .append(button("All topics", "/" + label + " help"));
            if (page == SETTINGS) return settings(text, label, player);
            List<String> lines = page.lines(label, config);
            if (lines.isEmpty()) lines.add("This feature is disabled on this server.");
            for (String line : lines) {
                text = text.append(Component.newline()).append(Component.text("• ", NamedTextColor.AQUA))
                        .append(Component.text(line, NamedTextColor.WHITE));
            }
            return text;
        }
        return menu(label);
    }

    private static Component settings(Component title, String label, Player player) {
        var id = player.getUniqueId();
        Component text = title.append(Component.space()).append(button("Refresh", "/" + label + " help settings"));
        if (!HologramGroup.GLOBAL.enabledFor(id)) {
            text = text.append(Component.newline()).append(Component.text(
                    "All holograms are hidden. Group choices stay saved.", NamedTextColor.GRAY));
        }
        for (var group : HologramGroup.values()) {
            boolean global = group == HologramGroup.GLOBAL;
            boolean on = group.enabledFor(id);
            String command = "/" + label + (on ? " hide" : " show") + (global ? "" : " " + group.option());
            text = text.append(Component.newline())
                    .append(Component.text("• " + (global ? "All holograms" : group.option()) + "  ", NamedTextColor.WHITE))
                    .append(Component.text(on ? "On " : "Off ", on ? NamedTextColor.GREEN : NamedTextColor.RED))
                    .append(button(on ? "Hide" : "Show", command));
        }
        return text;
    }

    private List<String> lines(String label, ConfigurationSection config) {
        List<String> lines = new ArrayList<>();
        boolean displays = config.getBoolean("world-displays", true);
        boolean placed = config.getBoolean("placed-items", true);
        switch (this) {
            case SHELVES -> {
                if (config.getBoolean("read-chiseled-books", false)) {
                    lines.add("Sneak-right-click a signed book on a chiseled bookshelf with a feather. Empty your offhand first.");
                }
                if (!config.getBoolean("shelves", true)) break;
                lines.add("Face an empty shelf away from the container behind it. Match the front of a chest.");
                lines.add("Right-click the shelf to open storage. Pair shelves on a double chest for six slots.");
                if (config.getBoolean("shelf-finder", true)) {
                    lines.add("Sneak with a compass in your offhand and a sample in your main hand. Matching previews sparkle.");
                }
                if (config.getInt("shelf-page-seconds", 0) > 0) lines.add("Wait for the next page to see more items.");
            }
            case PLACE -> {
                if (!placed) break;
                var categories = new PlacedItems.Categories(config);
                if (categories.books()) lines.add("Right-click a solid top with a book. Stack up to four.");
                if (categories.foods()) lines.add("Sneak-right-click a solid top with food to set it down.");
                if (categories.bottles()) lines.add("Sneak-right-click with a bottle or potion to place it.");
                if (categories.treasures()) lines.add("Sneak-right-click a solid top with a gem or ingot. Mix up to four.");
                if (categories.tools()) lines.add("Put a stick in your offhand. Sneak-right-click a solid top with a tool.");
            }
            case EDIT -> {
                if (!placed) break;
                lines.add("Right-click with empty hands or punch to pick up one item.");
                lines.add("In Survival, sneak-punch with an empty main hand to collect a whole group.");
                lines.add("Empty your offhand and sneak-right-click with a stick to turn a display, except bottles.");
                lines.add("Use a feather the same way to move the top book to the bottom.");
                lines.add("Use a brush to swap a bottle, food or treasure with the next piece clockwise.");
                if (config.getBoolean("read-placed-books", false)) lines.add("Sneak-right-click with empty hands to read a signed book.");
            }
            case INSPECT -> {
                if (config.getBoolean("hover-labels", true)) {
                    String items = placed ? "shelf slots or placed items" : "shelf slots";
                    lines.add("Aim at " + items + ". Sneak to inspect frames and armor stands.");
                    if (config.getBoolean("item-presentations", true)) {
                        lines.add("Use /" + label + " present to show your held item for 20 seconds. Sneak and aim at a presenter to inspect it.");
                    }
                }
                if (displays && config.getBoolean("trader-inspection", true)) {
                    lines.add("Aim at a villager or wandering trader with an emerald and press sneak.");
                }
            }
            case FARM -> {
                if (!displays) break;
                if (config.getBoolean("farm-inspection", true)) {
                    lines.add("Sneak-right-click crops, farmland or eggs with both hands empty.");
                    lines.add("Or aim with bone meal and press sneak. This also checks berry plants without picking them.");
                }
                if (config.getBoolean("animal-inspection", true)) lines.add("Aim at an animal with a clock and press sneak.");
                if (config.getBoolean("harvest-hints", true)) lines.add("Harvest berries or shear sheep to see a private tally.");
            }
            case WORKSHOP -> {
                if (!displays) break;
                List<String> timers = new ArrayList<>();
                timers.add("lit campfires");
                if (config.getBoolean("furnaces", true)) timers.add("burning furnaces");
                if (config.getBoolean("brewing-stands", true)) timers.add("active brewing stands");
                lines.add("Sneak-right-click with a clock for timers on " + String.join(" or ", timers) + ".");
                if (config.getBoolean("redstone-labels", true)) lines.add("Sneak-right-click a circuit with a compass to read power.");
                if (config.getBoolean("anvil-estimates", true)) {
                    lines.add("Aim at an anvil and press sneak with damaged gear in hand and repair material in your offhand.");
                }
            }
            case EXPLORE -> {
                if (!displays) break;
                if (config.getBoolean("block-measurements", true)) {
                    lines.add("Hold string and press sneak at two corners within 30 seconds to measure a build. Aim at air to reset.");
                }
                if (config.getBoolean("spyglass-pins", true)) {
                    lines.add("Press sneak while zoomed with a spyglass. Follow your distance marker for 30 seconds.");
                    lines.add("Mark empty sky to clear the marker early.");
                }
                if (config.getBoolean("fishing-hints", true)) lines.add("Watch your bobber for a bite cue and your catch.");
                if (config.getBoolean("anchor-charge-hints", true)) lines.add("Charge a respawn anchor with glowstone to see its charges.");
            }
        }
        return lines;
    }
}
