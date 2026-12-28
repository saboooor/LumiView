package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A short chat guide. Navigation only runs help commands and respects the alias used. */
enum PlayerGuide {
    SHELVES("Shelves"), PLACE("Place items"), EDIT("Edit displays"),
    INSPECT("Inspect"), FARM("Farm"), WORKSHOP("Workshop"),
    EXPLORE("Explore"), HELD("In hand"), SETTINGS("Settings");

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
            List<String> lines = new ArrayList<>();
            if (page == HELD) {
                text = text.append(Component.space()).append(button("Refresh", "/" + label + " help held"));
                var tips = new Tips(player.getInventory().getItemInMainHand(), lines);
                for (var source : values()) source.collect(label, config, tips);
                if (lines.isEmpty()) lines.add("No special controls for this item. Switch items and refresh.");
            } else {
                page.collect(label, config, new Tips(null, lines));
                if (lines.isEmpty()) lines.add("This feature is disabled on this server.");
            }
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

    // Each gesture has one description for its topic and the filtered In hand page.
    private record Tips(ItemStack held, List<String> lines) {
        void add(String text) {
            if (held == null) lines.add(text);
        }

        void add(Material trigger, String text) {
            if (held == null || held.getType() == trigger) lines.add(text);
        }

        void add(Predicate<ItemStack> trigger, String text) {
            if (held == null || trigger.test(held)) lines.add(text);
        }
    }

    private void collect(String label, ConfigurationSection config, Tips tips) {
        boolean displays = config.getBoolean("world-displays", true);
        boolean placed = config.getBoolean("placed-items", true);
        switch (this) {
            case SHELVES -> {
                if (config.getBoolean("read-chiseled-books", false)) {
                    tips.add(Material.FEATHER, "Sneak-right-click a signed book on a chiseled bookshelf with a feather. Empty your offhand first.");
                }
                if (!config.getBoolean("shelves", true)) break;
                tips.add("Face an empty shelf away from the container behind it. Match the front of a chest.");
                tips.add("Right-click the shelf to open storage. Pair shelves on a double chest for six slots.");
                if (config.getBoolean("shelf-finder", true)) {
                    tips.add(Material.COMPASS, "Sneak with a compass in your offhand and a sample in your main hand. Matching previews sparkle.");
                    tips.add(Material.WRITABLE_BOOK, "Write ?iron or ?oak log on separate lines on page one of a book and quill. Sneak holding the book with a compass in your offhand.");
                }
                if (config.getInt("shelf-page-seconds", 0) > 0) tips.add("Wait for the next page to see more items.");
            }
            case PLACE -> {
                if (!placed) break;
                var categories = new PlacedItems.Categories(config);
                if (categories.books()) {
                    tips.add(BookModel::isBook, "Right-click a solid top with a book. Stack up to four.");
                }
                if (categories.foods()) {
                    tips.add(item -> !BookModel.isBook(item) && FoodModel.isFood(item),
                            "Sneak-right-click a solid top with food to set it down.");
                }
                if (categories.bottles()) {
                    tips.add(PlacedItems::isBottle, "Sneak-right-click with a bottle or potion to place it.");
                }
                if (categories.treasures()) {
                    tips.add(TreasureModel::isTreasure, "Sneak-right-click a solid top with a gem or ingot. Mix up to four.");
                }
                if (categories.tools()) {
                    tips.add(item -> item.getType() == Material.STICK || ToolModel.isTool(item),
                            "Put a stick in your offhand. Sneak-right-click a solid top with a tool or clock.");
                }
            }
            case EDIT -> {
                if (!placed) break;
                tips.add(ItemStack::isEmpty, "Right-click with empty hands or punch to pick up one item.");
                tips.add(ItemStack::isEmpty, "In Survival, sneak-punch with an empty main hand to collect a whole group.");
                tips.add(Material.STICK, "Empty your offhand and sneak-right-click with a stick to turn a display, except bottles.");
                tips.add(Material.FEATHER, "Sneak-right-click with a feather and empty offhand to cycle the top book.");
                tips.add(Material.BRUSH, "Sneak-right-click with a brush and empty offhand to swap pieces clockwise.");
                if (config.getBoolean("read-placed-books", false)) {
                    tips.add(ItemStack::isEmpty, "Sneak-right-click with empty hands to read a signed book.");
                }
            }
            case INSPECT -> {
                if (config.getBoolean("hover-labels", true)) {
                    String items = placed ? "shelf slots or placed items" : "shelf slots";
                    tips.add(ItemStack::isEmpty, "Aim at " + items + ". Sneak to inspect frames and armor stands.");
                    tips.add(Material.CLOCK, "Sneak and aim at a framed clock to read world time and moon phase.");
                    if (config.getBoolean("item-presentations", true)) {
                        tips.add(item -> !item.isEmpty() && PacketHolograms.tooltipItem(item) != null,
                                "Use /" + label + " present to show your held item for 20 seconds. Sneak and aim at a presenter to inspect it.");
                    }
                }
                if (displays && config.getBoolean("trader-inspection", true)) {
                    tips.add(Material.EMERALD, "Aim at a villager or wandering trader with an emerald and press sneak.");
                }
                if (displays && config.getBoolean("pot-recipes", true)) {
                    tips.add(Material.BRUSH, "Aim at a decorated pot with a brush and press sneak to see its crafting recipe.");
                }
                if (displays && config.getBoolean("banner-patterns", true)) {
                    tips.add(Material.BRUSH, "Aim at a banner with a brush and press sneak for its loom layers.");
                }
                if (displays && config.getBoolean("wax-inspection", true)) {
                    tips.add(Material.HONEYCOMB, "Hold honeycomb and press sneak to check wax on copper blocks, copper golems or signs.");
                }
            }
            case FARM -> {
                if (!displays) break;
                if (config.getBoolean("farm-inspection", true)) {
                    tips.add(ItemStack::isEmpty, "Sneak-right-click crops, farmland or eggs with both hands empty.");
                    tips.add(Material.BONE_MEAL, "Aim at crops, soil, eggs or berry plants with bone meal and press sneak.");
                }
                if (config.getBoolean("animal-inspection", true)) {
                    tips.add(Material.CLOCK, "Aim at an animal with a clock and press sneak. Check your pet’s hearts and sitting pose.");
                    tips.add(Material.ARMADILLO_SCUTE, "Aim at your armored wolf with armadillo scutes and press sneak to estimate repairs.");
                }
                if (config.getBoolean("harvest-hints", true)) {
                    tips.add(Material.SHEARS, "Harvest berries or shear sheep to see a private tally.");
                }
            }
            case WORKSHOP -> {
                if (!displays) break;
                List<String> timers = new ArrayList<>();
                timers.add("lit campfires");
                if (config.getBoolean("furnaces", true)) timers.add("burning furnaces");
                if (config.getBoolean("brewing-stands", true)) timers.add("active brewing stands");
                tips.add(Material.CLOCK, "Sneak-right-click with a clock for timers on " + String.join(" or ", timers) + ".");
                if (config.getBoolean("redstone-labels", true)) {
                    tips.add(Material.COMPASS, "Sneak-right-click a circuit with a compass to read power.");
                    tips.add(Material.REDSTONE_TORCH, "Aim and press sneak with a redstone torch to check circuits or read a note block silently.");
                }
                if (config.getBoolean("anvil-estimates", true)) {
                    tips.add(item -> item.hasItemMeta() && RepairEstimates.repairTarget(item) != null,
                            "Aim at an anvil and press sneak with damaged gear in hand and repair material in your offhand.");
                }
            }
            case EXPLORE -> {
                if (!displays) break;
                if (config.getBoolean("block-measurements", true)) {
                    tips.add(Material.STRING, "Hold string and press sneak at two corners within 30 seconds to measure a build. Aim at air to reset.");
                    tips.add(Material.STRING, "Put a block in your offhand for stack and hollow shell estimates.");
                }
                if (config.getBoolean("spyglass-pins", true)) {
                    tips.add(Material.SPYGLASS, "Press sneak while zoomed with a spyglass. Follow your distance marker for 30 seconds.");
                    tips.add(Material.SPYGLASS, "Mark empty sky or use /" + label + " pin clear to clear it early.");
                    if (config.getBoolean("pin-sharing", true)) {
                        tips.add(Material.SPYGLASS, "Use /" + label + " pin share to offer this marker. Aim at a nearby sharer and use /"
                                + label + " pin copy to follow theirs.");
                    }
                }
                if (config.getBoolean("compass-readings", true)) {
                    tips.add(item -> item.getType() == Material.COMPASS || item.getType() == Material.RECOVERY_COMPASS,
                            "Aim at a surface and press sneak with a recovery or lodestone compass for a bearing.");
                }
                if (config.getBoolean("fishing-hints", true)) {
                    tips.add(Material.FISHING_ROD, "Watch your bobber for a bite cue and your catch.");
                }
                if (config.getBoolean("anchor-charge-hints", true)) {
                    tips.add(Material.GLOWSTONE, "Charge a respawn anchor with glowstone to see its charges.");
                }
            }
        }
    }
}
