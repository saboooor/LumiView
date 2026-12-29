package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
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
    EXPLORE("Explore"), HELD("In hand"), OFFHAND("Offhand"), HANDS("Both hands"),
    HERE("Looking at"), MATCH("Match"), HOTBAR("Hotbar"), SETTINGS("Settings"), FIND("Find"), ITEM("By item");

    static final List<String> TOPICS = Arrays.stream(values()).map(PlayerGuide::topic).toList();
    private static final List<PlayerGuide> CONTROLS = List.of(SHELVES, PLACE, EDIT, INSPECT, FARM, WORKSHOP, EXPLORE);
    private static final int TIPS_PER_PAGE = 3;
    private static final Pattern SEARCH_PREFIX = Pattern.compile("(?:[a-z]+[-_])*+[a-z]{2,}");
    private static final Pattern SEARCH_WORD = Pattern.compile("\\b[a-z]{3,}\\b");
    // Settings uses live toggle buttons. Search should describe them without running a toggle.
    private static final List<String> SETTINGS_HINTS = List.of(
            "Use inventory privacy to keep your workstation previews and click and drag animations private.",
            "Show or hide all holograms, hover labels, drops and block displays.",
            "Show or hide previews at workstations, activity hints and moving item animations.");
    private final String title;
    private volatile SearchText lastSearch;

    private record SearchText(List<String> lines, List<String> normalized) {}

    PlayerGuide(String title) { this.title = title; }

    private String topic() { return name().toLowerCase(Locale.ROOT); }

    private boolean aimed() { return this == HERE || this == MATCH || this == HOTBAR; }

    private boolean contextual() { return this == HELD || this == OFFHAND || this == HANDS || aimed(); }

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

    private List<String> instructions(String label, ConfigurationSection config) {
        var lines = new ArrayList<String>();
        collect(label, config, new Tips(null, this, null, null, lines),
                config.getBoolean("world-displays", true), config.getBoolean("placed-items", true));
        return lines;
    }

    static List<String> pageOptions(String label, String topic, ConfigurationSection config) {
        for (var page : values()) {
            if (!page.topic().equalsIgnoreCase(topic)) continue;
            // Completing a command should not trace the player's aim or inspect held items.
            if (page.contextual()) return List.of("all");
            int pages = Math.ceilDiv(page.instructions(label, config).size(), TIPS_PER_PAGE);
            if (pages <= 1) break;
            var options = new ArrayList<String>();
            for (int i = 1; i <= pages; i++) options.add(Integer.toString(i));
            options.add("all");
            return options;
        }
        return List.of();
    }

    static Component page(String label, String topic, String selection, ConfigurationSection config, Player player,
                          PlacedItems placed) {
        int requested = pageNumber(selection);
        if (requested < 0) return menu(label);
        for (PlayerGuide page : values()) {
            if (!page.topic().equalsIgnoreCase(topic)) continue;
            if (page == FIND) return find(label, "", config);
            if (page == ITEM) return itemPrompt(label, false);
            Component text = Component.text("LumiView · " + page.title + "  ", NamedTextColor.GOLD)
                    .append(button("All topics", "/" + label + " help"));
            if (page == SETTINGS) return settings(text, label, player);
            List<String> lines;
            if (page.contextual()) {
                lines = new ArrayList<>();
                text = text.append(Component.space()).append(button("Refresh", "/" + label + " help " + page.topic()));
                var targets = page.aimed() ? GuideTarget.at(player, placed) : null;
                if (page.aimed()) {
                    if (page != HERE) text = text.appendSpace().append(button("All tools", "/" + label + " help here"));
                    if (page != MATCH) text = text.appendSpace().append(button("Match", "/" + label + " help match"));
                    if (page != HOTBAR) text = text.appendSpace().append(button("Hotbar", "/" + label + " help hotbar"));
                    if (targets.isEmpty()) {
                        return text.appendNewline().append(Component.text(
                                "• Aim at a shelf, crop, animal or workstation within six blocks and refresh.", NamedTextColor.GRAY));
                    }
                    if (page == HOTBAR) {
                        return display(text, "/" + label + " help hotbar", hotbar(label, config, player, targets), requested);
                    }
                }
                var item = switch (page) {
                    case HELD, HANDS, MATCH -> player.getInventory().getItemInMainHand();
                    case OFFHAND -> player.getInventory().getItemInOffHand();
                    default -> null;
                };
                var partner = page == HANDS || page == MATCH ? player.getInventory().getItemInOffHand() : null;
                var tips = new Tips(item, page, partner, targets, lines);
                collectAll(label, config, tips);
                if (lines.isEmpty() && page == HANDS) {
                    var swapped = new Tips(partner, HANDS, item, null, lines);
                    collectAll(label, config, swapped);
                    if (!lines.isEmpty()) {
                        text = text.appendNewline().append(Component.text("Swap hands to use these controls.", NamedTextColor.YELLOW));
                    }
                }
                if (lines.isEmpty()) lines.add(switch (page) {
                    case HELD -> "No special controls for this item. Switch items and refresh.";
                    case OFFHAND -> "Try paper, a stick or a compass in your offhand and refresh.";
                    case HANDS -> "No two-hand controls for this pair. Switch items and refresh.";
                    case MATCH -> "No matching tools here. Switch items and refresh or choose All tools.";
                    default -> "Aim at a shelf, crop, animal or workstation within six blocks and refresh.";
                });
            } else {
                lines = page.instructions(label, config);
                if (lines.isEmpty()) lines.add("This feature is disabled on this server.");
            }
            return display(text, "/" + label + " help " + page.topic(), lines, requested);
        }
        return menu(label);
    }

    private static List<String> hotbar(String label, ConfigurationSection config, Player player, EnumSet<GuideTarget> targets) {
        var inventory = player.getInventory();
        var other = inventory.getItemInOffHand();
        if (!other.isEmpty() && ItemComponents.hidesName(other)) return List.of("Clear your offhand and refresh.");
        var byTip = new LinkedHashMap<String, StringJoiner>();
        var lines = new ArrayList<String>();
        for (int slot = 0; slot < 9; slot++) {
            var tool = inventory.getItem(slot);
            if (!NoteItems.visible(tool)) continue;
            lines.clear();
            collectAll(label, config, new Tips(tool, MATCH, other, targets, lines));
            for (String line : lines) {
                byTip.computeIfAbsent(line, ignored -> new StringJoiner(", ")).add(Integer.toString(slot + 1));
            }
        }
        if (byTip.isEmpty()) return List.of("No matching hotbar tools here. Switch your offhand or choose All tools.");
        lines.clear();
        byTip.forEach((tip, slots) -> lines.add((slots.length() == 1 ? "Slot " : "Slots ") + slots + " · " + tip));
        return lines;
    }

    private static int pageNumber(String value) {
        if (value.equalsIgnoreCase("all")) return 0;
        return value.matches("[1-9][0-9]{0,8}") ? Integer.parseInt(value) : -1;
    }

    static List<String> itemOptions(String[] args) {
        String last = args[args.length - 1];
        if (args.length == 3 && last.isEmpty()) return List.of("brush", "clock", "string", "torch", "writable_book");
        var names = ItemIds.complete(args, 2);
        if (names.isEmpty() && args.length > 3 && "all".startsWith(last.toLowerCase(Locale.ROOT))
                && ItemIds.parse(args, 2, args.length - 1) != null) return List.of("all");
        return names;
    }

    private static Component itemHeading(String label, Component title) {
        String help = "/" + label + " help";
        return Component.text("LumiView · ", NamedTextColor.GOLD).append(title).appendSpace()
                .append(button("All topics", help)).appendSpace()
                .append(Component.text("[Look up]", NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.suggestCommand(help + " item ")));
    }

    private static Component itemPrompt(String label, boolean unknown) {
        String base = "/" + label + " help item ";
        return itemHeading(label, Component.text(ITEM.title)).appendNewline()
                .append(Component.text(unknown ? "• Unknown item or page. " : "• Browse both hands without carrying the item. ",
                        unknown ? NamedTextColor.YELLOW : NamedTextColor.WHITE))
                .append(Component.text("Select Look up and press Tab, or try ", NamedTextColor.WHITE))
                .append(button("clock", base + "clock")).appendSpace().append(button("torch", base + "torch"));
    }

    static Component item(String label, String[] args, ConfigurationSection config) {
        // An item ID can end in a number, as in "music disc 11". Prefer a complete ID over a page.
        Material type = ItemIds.parse(args, 2, args.length);
        int requested = 1;
        if (type == null && args.length > 3) {
            requested = pageNumber(args[args.length - 1]);
            if (requested >= 0) type = ItemIds.parse(args, 2, args.length - 1);
        }
        if (type == null) return itemPrompt(label, true);
        var sample = ItemStack.of(type);
        var lines = new ArrayList<String>();
        var tips = new Tips(sample, ITEM, null, null, lines);
        collectAll(label, config, tips);
        if (lines.isEmpty()) lines.add("No special controls for this item on this server.");
        var title = Component.translatable(type).hoverEvent(Component.text(ItemIds.id(type)));
        return display(itemHeading(label, title), "/" + label + " help item " + ItemIds.id(type), lines, requested);
    }

    private static String command(String base, int number) {
        return number == 1 ? base : base + " " + number;
    }

    private static Component display(Component text, String base, List<String> lines, int requested) {
        int pages = Math.ceilDiv(lines.size(), TIPS_PER_PAGE);
        // A link can outlive a change of item, target or server configuration.
        int number = Math.min(pages, requested);
        if (number > 0) {
            lines = lines.subList((number - 1) * TIPS_PER_PAGE, Math.min(lines.size(), number * TIPS_PER_PAGE));
        }
        for (String line : lines) {
            text = text.appendNewline().append(Component.text("• ", NamedTextColor.AQUA))
                    .append(Component.text(line, NamedTextColor.WHITE));
        }
        if (number == 0 || pages == 1) return text;
        text = text.appendNewline();
        if (number > 1) text = text.append(button("Prev", command(base, number - 1))).appendSpace();
        text = text.append(Component.text(number + "/" + pages, NamedTextColor.GRAY));
        if (number < pages) text = text.appendSpace().append(button("Next", command(base, number + 1)));
        return text.appendSpace().append(button("All", base + " all"));
    }

    // Keep only the last set of public instructions per topic. Compare the actual text so changed
    // settings and command aliases take effect immediately. Never retain queries or player context.
    private SearchText searchText(String label, ConfigurationSection config) {
        var lines = this == SETTINGS ? SETTINGS_HINTS : instructions(label, config);
        var cached = lastSearch;
        if (cached != null && cached.lines().equals(lines)) return cached;
        var current = new SearchText(lines, lines.stream().map(PlayerGuide::searchable).toList());
        lastSearch = current;
        return current;
    }

    static List<String> findOptions(String label, String[] args, ConfigurationSection config) {
        String partial = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (!SEARCH_PREFIX.matcher(partial).matches()) return List.of();
        int start = Math.max(partial.lastIndexOf('_'), partial.lastIndexOf('-')) + 1;
        String stem = partial.substring(0, start), prefix = partial.substring(start);
        String[] words = searchable(String.join(" ", List.of(args).subList(2, args.length))).strip().split("\\s+");
        var options = new TreeSet<String>();
        var word = SEARCH_WORD.matcher("");
        for (var page : values()) {
            if (page.contextual() || page == FIND || page == ITEM) continue;
            for (String line : page.searchText(label, config).normalized()) {
                if (!matchesAll(line, words)) continue;
                word.reset(line);
                while (word.find()) {
                    if (line.startsWith(prefix, word.start())) options.add(stem + word.group());
                }
            }
        }
        return options.stream().limit(20).toList();
    }

    static Component find(String label, String query, ConfigurationSection config) {
        String help = "/" + label + " help";
        var result = Component.text().append(Component.text("LumiView · Find  ", NamedTextColor.GOLD))
                .append(button("All topics", help)).appendSpace()
                .append(Component.text("[Search]", NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.suggestCommand(help + " find ")));
        String normalized = searchable(query).strip();
        if (normalized.isEmpty()) {
            return result.appendNewline().append(Component.text("• Select Search. Type two letters and press Tab. Try ", NamedTextColor.WHITE))
                    .append(button("brush", help + " find brush")).appendSpace()
                    .append(button("water bucket", help + " find water bucket")).build();
        }
        String[] words = normalized.split("\\s+");
        boolean found = false;
        for (var page : values()) {
            if (page.contextual() || page == FIND || page == ITEM) continue;
            var tips = page.searchText(label, config);
            var matches = new LinkedHashMap<Integer, List<String>>();
            for (int i = 0; i < tips.lines().size(); i++) {
                if (!matchesAll(tips.normalized().get(i), words)) continue;
                int number = page == SETTINGS ? 1 : i / TIPS_PER_PAGE + 1;
                matches.computeIfAbsent(number, ignored -> new ArrayList<>()).add(tips.lines().get(i));
            }
            if (matches.isEmpty()) continue;
            // Keep one line per topic. Only the fixed topic and page number go into commands.
            found = true;
            result.appendNewline();
            var first = matches.firstEntry();
            matches.forEach((number, hints) -> {
                String title = number.equals(first.getKey()) ? page.title : "p" + number;
                String link = command(help + " " + page.topic(), number);
                result.append(button(title, link).hoverEvent(Component.text(String.join("\n", hints), NamedTextColor.WHITE)))
                        .appendSpace();
            });
            result.append(Component.text(first.getValue().getFirst(), NamedTextColor.WHITE));
        }
        if (!found) result.appendNewline().append(Component.text("No matching controls. Try fewer words.", NamedTextColor.GRAY));
        return result.build();
    }

    private static boolean matchesAll(String candidate, String[] words) {
        for (var word : words) if (!candidate.contains(word)) return false;
        return true;
    }

    private static String searchable(String text) {
        return text.toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ');
    }

    private static Component settings(Component title, String label, Player player) {
        var id = player.getUniqueId();
        Component text = title.append(Component.space()).append(button("Refresh", "/" + label + " help settings"));
        if (!HologramGroup.GLOBAL.enabledFor(id)) {
            text = text.append(Component.newline()).append(Component.text(
                    "All holograms are hidden. Group choices stay saved.", NamedTextColor.GRAY));
        } else if (!HologramGroup.ACTIVITY.enabledFor(id)) {
            text = text.append(Component.newline()).append(Component.text(
                    "Showing animations also requires activity.", NamedTextColor.GRAY));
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
        boolean privacy = HologramGroup.privateInventory(player);
        return text.appendNewline().append(Component.text("• Inventory privacy  ", NamedTextColor.WHITE))
                .append(Component.text(privacy ? "On " : "Off ", privacy ? NamedTextColor.GREEN : NamedTextColor.GRAY))
                .append(button(privacy ? "Disable" : "Enable", "/" + label + " privacy " + (privacy ? "off" : "on")));
    }

    // Topic pages, search and contextual lookups share one set of enabled instructions.
    private record Tips(ItemStack held, PlayerGuide view, ItemStack partner, EnumSet<GuideTarget> targets, List<String> lines) {
        boolean includes(GuideTarget target) {
            return targets == null || targets.contains(target);
        }

        void add(String text) {
            if (held == null) lines.add(text);
        }

        void add(Material trigger, String text) {
            if (mainControls() && (held == null || held.getType() == trigger)) lines.add(text);
        }

        void add(Predicate<ItemStack> trigger, String text) {
            if (mainControls() && matches(trigger)) lines.add(text);
        }

        // Both hands is specifically for combinations. Match also covers single-tool gestures at this target.
        private boolean mainControls() {
            return view != OFFHAND && (partner == null || targets != null);
        }

        boolean matches(Predicate<ItemStack> trigger) {
            return held == null || trigger.test(held);
        }

        void either(Predicate<ItemStack> trigger, String text) {
            if (partner == null ? matches(trigger) : targets != null && (matches(trigger) || trigger.test(partner))) {
                lines.add(text);
            }
        }

        void combination(Predicate<ItemStack> main, Predicate<ItemStack> other, String text) {
            if (partner != null) {
                if (main.test(held) && other.test(partner)) lines.add(text);
            } else if (matches(view == OFFHAND ? other : main) || view == ITEM && matches(other)) {
                lines.add(text);
            }
        }

        // In-hand lookup also teaches what to move into the offhand. Offhand lookup is specific to that slot.
        void pair(Material modifier, Predicate<ItemStack> main, String text) {
            if (partner != null) {
                if (partner.getType() == modifier && main.test(held)) lines.add(text);
            } else if (held == null || held.getType() == modifier || view != OFFHAND && main.test(held)) lines.add(text);
        }

        void pair(Material modifier, Material main, String text) {
            pair(modifier, item -> item.getType() == main, text);
        }

        void modifier(Material type, Predicate<ItemStack> main, String text) {
            if (partner != null) pair(type, main, text);
            else if (held == null || held.getType() == type) lines.add(text);
        }

        void reversible(Material tool, String text) {
            if (targets != null && partner != null && partner.isEmpty()) add(tool, text);
            else pair(Material.PAPER, tool, text);
        }
    }

    private static void collectAll(String label, ConfigurationSection config, Tips tips) {
        boolean displays = config.getBoolean("world-displays", true);
        boolean placed = config.getBoolean("placed-items", true);
        for (var page : CONTROLS) page.collect(label, config, tips, displays, placed);
    }

    private void collect(String label, ConfigurationSection config, Tips tips, boolean displays, boolean placed) {
        switch (this) {
            case SHELVES -> {
                if (displays && tips.includes(GuideTarget.BOOKSHELF) && config.getBoolean("bookshelf-index", false)) {
                    tips.add(Material.PAPER, "Aim at the front of a chiseled bookshelf and press sneak with paper for a private title index.");
                }
                if (tips.includes(GuideTarget.BOOKSHELF) && config.getBoolean("read-chiseled-books", false)) {
                    tips.add(Material.FEATHER, "Sneak-right-click a signed book on a chiseled bookshelf with a feather. Empty your offhand first.");
                }
                if (!config.getBoolean("shelves", true)) break;
                if (placed && tips.includes(GuideTarget.SUPPLIES) && config.getBoolean("shelf-finder", true)) {
                    tips.pair(Material.RECOVERY_COMPASS, ItemStack::isEmpty,
                            "Empty your main hand and aim at samples, plants, treasures, artifacts, arrows, dyes or lanterns. Use /" + label
                            + " locate missing for shelf directions to finish one set. Click Copy set for base materials. Sneak with an offhand recovery compass to see matches sparkle.");
                }
                if (!tips.includes(GuideTarget.SHELF)) break;
                tips.add("Face an empty shelf away from the container behind it. Match the front of a chest.");
                tips.add("Right-click the shelf to open storage. Pair shelves on a double chest for six slots.");
                if (config.getBoolean("shelf-finder", true)) {
                    tips.modifier(Material.COMPASS, item -> !item.isEmpty() && item.getType() != Material.WRITABLE_BOOK
                                    && !ItemComponents.hidesName(item),
                            "Sneak with a compass in your offhand and a sample in your main hand. Matching previews sparkle.");
                    tips.pair(Material.COMPASS, Material.WRITABLE_BOOK, "Write ?iron or ?oak log on separate lines on page one of a book and quill. End a list page with +page to continue. Sneak holding the book with a compass in your offhand.");
                    tips.pair(Material.RECOVERY_COMPASS, Material.WRITABLE_BOOK,
                            "Sneak with a shopping list and a recovery compass in your offhand. Only missing supplies sparkle. Try ?64x =stone for stone alone.");
                    tips.add("Hold a sample or list and use /" + label + " locate for the closest visible slot in chat. Use /"
                            + label + " locate missing for unfinished list entries.");
                    tips.add(Material.WRITABLE_BOOK, "Hold a shopping list and use /" + label
                            + " locate list. Click Shelf on a row for directions to just that entry. Click List to recheck your counts.");
                    if (displays && config.getBoolean("carried-storage", true)) {
                        tips.add(Material.WRITABLE_BOOK, "Click Packed beside a list entry to find that item in your shulker boxes and bundles, including an offhand box.");
                    }
                    tips.add("No sample handy? Try /" + label + " locate find oak log to see up to three nearby shelf slots by material or custom name.");
                }
                if (config.getInt("shelf-page-seconds", 0) > 0) tips.add("Wait for the next page to see more items.");
            }
            case PLACE -> {
                if (!placed || tips.targets() != null) break;
                var categories = new PlacedItems.Categories(config);
                if (categories.books()) {
                    tips.either(BookModel::isBook, "Right-click a solid top with a book in either hand. Stack up to four.");
                }
                if (categories.foods()) {
                    tips.either(item -> !BookModel.isBook(item) && FlatItemModel.isFood(item),
                            "Sneak-right-click a solid top with food in either hand to set it down.");
                }
                if (categories.bottles()) {
                    tips.either(PlacedItems::isBottle, "Sneak-right-click with a bottle or potion in either hand to place it.");
                }
                if (categories.treasures()) {
                    tips.either(TreasureModel::isTreasure, "Sneak-right-click a solid top with a gem or ingot in either hand. Mix up to four.");
                }
                if (categories.tools()) {
                    tips.pair(Material.STICK, ToolModel::isTool,
                            "Put a stick in your offhand. Sneak-right-click a solid top with a tool or clock.");
                }
                if (categories.discs()) {
                    tips.pair(Material.STICK, FlatItemModel::isDisc,
                            "Hold a music disc with a stick in your offhand. Sneak-right-click a solid top to display up to four discs.");
                }
                if (categories.samples()) {
                    tips.pair(Material.STICK, SampleModel::isSample,
                            "Put a stick in your offhand. Sneak-right-click a solid top with stone, wool, planks or other building samples. Mix up to four.");
                }
                if (categories.plants()) {
                    tips.pair(Material.FLOWER_POT, PlantModel::isPlant,
                            "Put a flower pot in your offhand. Sneak-right-click a solid top with flowers or saplings to group up to four tabletop plants.");
                }
                if (categories.lanterns()) {
                    tips.pair(Material.STICK, LanternModel::isLantern,
                            "Hold a lantern with a stick in your offhand. Sneak-right-click a solid top to group up to four decorative lanterns. They leave room lighting unchanged.");
                }
                if (categories.artifacts()) {
                    tips.pair(Material.STICK, FlatItemModel::isArtifact,
                            "Put a stick in your offhand. Sneak-right-click a solid top to mix up to four artifacts. Try pottery sherds, smithing templates and banner patterns.");
                }
                if (categories.dyes()) {
                    tips.pair(Material.STICK, FlatItemModel::isDye,
                            "Put a stick in your offhand. Sneak-right-click a solid top with up to four dyes to make a palette. Colors can repeat.");
                }
                if (categories.arrows()) {
                    tips.pair(Material.STICK, FlatItemModel::isArrow,
                            "Put a stick in your offhand. Sneak-right-click a solid top with up to four arrows. Mix ordinary, spectral and tipped arrows.");
                }
            }
            case EDIT -> {
                if (!placed || !tips.includes(GuideTarget.DISPLAY)) break;
                tips.add(ItemStack::isEmpty, "Right-click with empty hands or punch to pick up one item.");
                if (tips.includes(GuideTarget.MOVE)) {
                    var categories = new PlacedItems.Categories(config);
                    tips.modifier(Material.BRUSH, categories::allows,
                            "Hold a matching stack with a brush in your offhand. Sneak-right-click to exchange one piece. Hold one replacement if your inventory is full.");
                    tips.add(Material.LEAD, "Empty your offhand and sneak-right-click with a lead to pull a display one block toward you.");
                    tips.add(item -> PlacedItems.piston(item.getType()),
                            "Empty your offhand and sneak-right-click with a piston to push a display one block away.");
                    tips.pair(Material.HOPPER, item -> PlacedItems.moveTool(item.getType()),
                            "With a hopper in your offhand, sneak-right-click with a lead or piston to move one piece. Pull or push it into a matching group with room.");
                    tips.pair(Material.SLIME_BALL, item -> PlacedItems.moveTool(item.getType()),
                            "With a slimeball in your offhand, sneak-right-click with a lead or piston to make two neighboring displays trade places.");
                    tips.pair(Material.IRON_CHAIN, item -> PlacedItems.moveTool(item.getType()),
                            "With an iron chain in your offhand, sneak-right-click with a lead or piston to trade matching slots across two displays of the same kind and size. Book piles trade top books.");
                    tips.pair(Material.IRON_CHAIN, Material.BRUSH,
                            "Hold a brush with an iron chain in your offhand. Sneak-right-click one piece on each of two visible displays of the same kind within 15 seconds to trade them.");
                    if (tips.includes(GuideTarget.SUPPLIES)
                            && (categories.samples() || categories.plants() || categories.lanterns()
                            || categories.treasures() || categories.artifacts() || categories.dyes() || categories.arrows())) {
                        if (config.getBoolean("repeat-displays", true)) {
                            tips.pair(Material.CRAFTING_TABLE, item -> PlacedItems.moveTool(item.getType()),
                                    "With a crafting table in your offhand, sneak-right-click with a lead or piston to repeat a display of samples, plants, lanterns, artifacts, arrows, dyes or treasures using your own matching set.");
                        }
                        if (config.getBoolean("bundle-displays", true)) {
                            tips.pair(Material.LEATHER, item -> CarriedStorage.bundle(item.getType()),
                                    "In Survival, sneak-punch with an empty bundle and offhand leather to pack a display of samples, plants, lanterns, artifacts, arrows, dyes or treasures. Sneak-right-click a solid top to unpack.");
                        }
                    }
                }
                if (tips.includes(GuideTarget.CYCLE) || tips.includes(GuideTarget.SWAP)) {
                    tips.add(ItemStack::isEmpty, "In Survival, sneak-punch with an empty main hand to collect a whole group.");
                }
                if (tips.includes(GuideTarget.TURN)) {
                    tips.reversible(Material.STICK, "Sneak-right-click with a stick and empty offhand to turn a display, except bottles. Hold paper in your offhand to reverse.");
                }
                if (tips.includes(GuideTarget.CYCLE)) {
                    tips.reversible(Material.FEATHER, "Sneak-right-click with a feather and empty offhand to cycle the top book. Hold paper in your offhand to go back.");
                    if (displays && config.getBoolean("book-pile-index", false)) {
                        tips.add(Material.PAPER, "Aim at a stack of books and press sneak with paper for a pile index. The numbers count feather turns.");
                        if (BookReading.indexedReading(config)) {
                            tips.pair(Material.FEATHER, Material.PAPER, "Hold paper with 1–3 offhand feathers matching a pile index number. Sneak-right-click to read that signed book in place.");
                        }
                    }
                }
                if (tips.includes(GuideTarget.SWAP)) {
                    tips.reversible(Material.BRUSH, "Sneak-right-click with a brush and empty offhand to swap pieces clockwise. Hold paper in your offhand to swap counterclockwise.");
                    tips.pair(Material.STRING, Material.BRUSH, "Hold a brush with string in your offhand. Sneak-right-click two pieces on one display within 15 seconds to swap them. Pick the same piece twice to cancel.");
                }
                if (tips.includes(GuideTarget.SIGNED_BOOK) && config.getBoolean("read-placed-books", false)) {
                    tips.add(ItemStack::isEmpty, "Sneak-right-click with empty hands to read a signed book.");
                }
            }
            case INSPECT -> {
                if (displays && tips.includes(GuideTarget.DROP) && config.getBoolean("dropped-items", true)) {
                    tips.add(Material.HOPPER, "Hold a hopper, aim at a dropped stack and press sneak to check how much fits in your inventory and any pickup delay.");
                    if (config.getBoolean("carried-storage", true)) {
                        if (tips.view() != HANDS) {
                            tips.modifier(Material.WRITABLE_BOOK, item -> true,
                                    "Keep a book and quill in your offhand while picking up drops. Goal met confirms a page-one target like ?64x =stone.");
                        }
                        tips.pair(Material.CHEST, Material.HOPPER,
                                "Hold a hopper with a chest in your offhand. Press sneak at a drop to find carried boxes and bundles with room for it.");
                        tips.pair(Material.WRITABLE_BOOK, Material.HOPPER,
                                "Hold a hopper with a book and quill in your offhand. Press sneak at a drop to preview progress toward a page-one quantity like ?80x =stone.");
                        tips.combination(item -> item.getType() == Material.HOPPER, item -> CarriedStorage.supports(item.getType()),
                                "Hold a hopper with a bundle or shulker box in your offhand. Press sneak at a drop to check room for manual packing separately.");
                    }
                }
                if (displays && tips.targets() == null && config.getBoolean("carried-storage", true)) {
                    tips.add("Hold a stack and run /" + label + " locate room for boxes or bundles with space. Green fits the stack, yellow fits some.");
                    tips.add("Hold a sample or shopping list and run /" + label + " locate packed to find matching boxes and bundles by slot. Try /"
                            + label + " locate packed oak log to search by name.");
                    tips.pair(Material.PAPER, item -> CarriedStorage.supports(item.getType()),
                            "Hold a shulker box or bundle with paper in your offhand. Aim at a surface and press sneak for a private packing list.");
                    tips.pair(Material.WRITABLE_BOOK, item -> CarriedStorage.supports(item.getType()),
                            "Use a book and quill with ?iron in your offhand to search a held box or bundle. For packing goals, ?64x =stone counts only stone. Aim and press sneak.");
                    tips.pair(Material.PAPER, Material.WRITABLE_BOOK,
                            "Write ?64x oak log for a quantity. Put +page on a final line to continue. For a long copy, paste P1, P2 and so on into separate pages. Hold your shopping list with paper in your offhand. Aim at a surface and press sneak to check what you carry.");
                    tips.pair(Material.CHEST, Material.WRITABLE_BOOK,
                            "Hold your shopping list with a chest in your offhand. Aim at a surface and press sneak to count loose supplies plus packed boxes and bundles.");
                }
                if (displays && placed && tips.includes(GuideTarget.SUPPLIES)) {
                    tips.add(Material.PAPER, "Aim at a miniature palette, tabletop plants, lanterns, artifacts, arrows, dyes or treasures with paper and press sneak to count your matching supplies and complete sets.");
                }
                if (displays && placed && tips.includes(GuideTarget.DISCS) && config.getBoolean("redstone-labels", true)) {
                    tips.add(Material.PAPER, "Aim at a disc collection with paper and press sneak to compare track lengths and comparator outputs.");
                }
                if (displays && placed && config.getBoolean("potion-readings", true)) {
                    if (tips.includes(GuideTarget.POTIONS)) {
                        tips.add(Material.PAPER, "Aim at tabletop potions with paper and press sneak to compare effects and durations.");
                    }
                    if (tips.includes(GuideTarget.ARROWS)) {
                        tips.add(Material.FEATHER, "Aim at an arrow display with a feather and press sneak to compare listed effects and durations by slot.");
                    }
                }
                if (displays && config.getBoolean("food-readings", true)) {
                    if (placed && tips.includes(GuideTarget.MENU)) {
                        tips.add(Material.PAPER, "Aim at tabletop food with paper and press sneak to compare food points and saturation per serving.");
                    }
                    if (tips.includes(GuideTarget.CAKE)) {
                        tips.add(Material.PAPER, "Aim at cake with paper and press sneak to count remaining slices and preview one bite.");
                    }
                    if (tips.targets() == null) {
                        tips.pair(Material.PAPER, item -> FoodReading.serving(item) != null,
                                "Hold food with paper in your offhand. Aim at a surface and press sneak to preview your hunger and saturation after one serving.");
                    }
                }
                if (tips.includes(GuideTarget.FRAME) && config.getBoolean("read-framed-books", false)) {
                    tips.add(Material.FEATHER, "Sneak-right-click a framed signed book with a feather and an empty offhand to read it.");
                }
                if (config.getBoolean("hover-labels", true)) {
                    if (tips.includes(GuideTarget.SHELF) || tips.includes(GuideTarget.BOOKSHELF)) {
                        tips.add(ItemStack::isEmpty, "Aim at a shelf slot to see its tooltip.");
                    }
                    if (placed && tips.includes(GuideTarget.DISPLAY)) {
                        tips.add(ItemStack::isEmpty, "Aim at a placed item to see its tooltip.");
                    }
                    if (tips.includes(GuideTarget.FRAME) || tips.includes(GuideTarget.STAND)) {
                        tips.add(ItemStack::isEmpty, "Sneak to inspect frames and armor stands.");
                    }
                    if (tips.includes(GuideTarget.FRAME)) {
                        tips.add(Material.CLOCK, "Sneak and aim at a framed clock to read world time and moon phase.");
                    }
                    if (tips.includes(GuideTarget.PLAYER) && config.getBoolean("item-presentations", true)) {
                        tips.add(Material.WRITABLE_BOOK, "Write ?64x oak_log in a book and quill. Use /" + label
                                + " present list to draft supply requests for missing amounts. Choose Nearby or aim at one player for Private. Copy missing makes a list of just the shortages.");
                        tips.add(ItemStack::isEmpty, "With your main hand empty, use /" + label
                                + " present 64 oak_log to request supplies for 20 seconds. Aim at one player for /" + label
                                + " present private 64 oak_log. Keep your hand empty.");
                        tips.add(item -> !item.isEmpty() && !ItemComponents.hidesName(item),
                                "Use /" + label + " present to show your item for 20 seconds or aim at one player for /" + label
                                        + " present private. Add a quantity to request supplies. Check /" + label
                                        + " present status for the timer. Sneak and aim at a presenter to inspect it.");
                        tips.add("Compare gear with a friend. Each hold one tool, weapon, armor piece or enchanted book, aim at each other and use /"
                                + label + " present compare within 20 seconds. Only you two see durability, armor stats and enchantment differences.");
                        tips.add("Aim at someone requesting supplies. Hold a matching stack and use /" + label
                                + " present offer. Only they can inspect your offer. You keep the items.");
                        if (displays && (tips.partner() == null || tips.partner().isEmpty())) {
                            tips.add(Material.WRITABLE_BOOK, "Hold a book and quill with an empty offhand. Aim at a requester within five blocks and press sneak for a private supply note. Click Copy goal for a shopping list.");
                        }
                        if (displays) {
                            tips.add("Aim at someone requesting supplies or sharing a list with you. Use /" + label
                                    + " present check to privately check your own supplies."
                                    + (config.getBoolean("carried-storage", true) ? " Add packed to include boxes and bundles." : ""));
                            tips.add(Material.WRITABLE_BOOK, "Hold a shopping list, aim at one helper and use /" + label
                                    + " present private list to share exact material goals from page one only. They can take a supply note or offer one of the requested materials while you hold the book.");
                            tips.add(Material.WRITABLE_BOOK, "Aim at one helper with your book and use /" + label
                                    + " present private missing to share only page one shortages for 20 seconds."
                                    + (config.getBoolean("carried-storage", true) ? " Add packed to count boxes and bundles." : ""));
                        }
                        if (displays && config.getBoolean("carried-storage", true)) {
                            tips.add(Material.WRITABLE_BOOK, "Hold a shopping list and use /" + label
                                    + " present list packed to subtract loose supplies and the contents of bundles and boxes before drafting requests.");
                            tips.add(ItemStack::isEmpty, "Empty your main hand and aim at a requester or a player sharing a list. Use /" + label
                                    + " locate packed to find the right boxes. For a single request you also see loose supplies.");
                        }
                        if (displays && config.getBoolean("block-measurements", true)) {
                            tips.add(ItemComponents::visibleBlock, "After measuring, hold a block in your main hand. Use /" + label
                                    + " present fill, shell, border or frame to request just the missing blocks for 20 seconds.");
                        }
                        if (config.getBoolean("shelves", true) && config.getBoolean("shelf-finder", true)) {
                            tips.pair(Material.COMPASS, ItemStack::isEmpty,
                                    "Aim at a player requesting supplies or sharing a list and use /" + label + " locate request. For shelf sparkles, sneak with a compass in your offhand and your main hand empty.");
                        }
                    }
                }
                if (displays && tips.targets() == null && config.getBoolean("light-readings", true)) {
                    tips.add(item -> LightReading.isTorch(item.getType()),
                            "Hold a regular, soul or copper torch and press sneak to read light at a surface.");
                }
                if (displays && config.getBoolean("trader-inspection", true)) {
                    if (tips.includes(GuideTarget.TRADER)) {
                        tips.add(Material.EMERALD, "Aim at a villager or wandering trader with an emerald and press sneak.");
                        tips.either(item -> item.getType() == Material.WRITABLE_BOOK,
                                "Keep a book and quill in your offhand while trading. Select rows and close for up to five private price quotes. Click Copy list for the ingredients.");
                        tips.either(item -> item.getType() == Material.WRITABLE_BOOK,
                                "Write ?17x =bread on page one. Select a bread trade and close the window. Click Order to copy its price for the quantity in stock.");
                    }
                    if (tips.includes(GuideTarget.PIGLIN)) {
                        tips.add(Material.GOLD_INGOT, "Aim at a piglin with a gold ingot and press sneak to check bartering before spending gold.");
                        tips.combination(item -> item.getType() == Material.GOLD_NUGGET, NoteItems::visible,
                                "Hold a gold nugget and an offhand sample. Aim at a piglin and press sneak to check if it values the item or accepts it in barter.");
                    }
                    if (tips.includes(GuideTarget.ZOMBIE_VILLAGER)) {
                        tips.add(item -> item.getType() == Material.GOLDEN_APPLE || item.getType() == Material.EMERALD,
                                "Aim at a zombie villager and press sneak with a regular golden apple or an emerald to check Weakness or estimate the remaining cure time.");
                    }
                }
                if (displays && tips.includes(GuideTarget.ARCHAEOLOGY) && config.getBoolean("archaeology-hints", true)) {
                    tips.add(Material.BRUSH, "Aim at suspicious sand or gravel with a brush. Press sneak before brushing "
                            + "to follow the estimated strokes left.");
                }
                if (displays && tips.includes(GuideTarget.POT) && config.getBoolean("pot-recipes", true)) {
                    tips.add(Material.BRUSH, "Aim at a decorated pot with a brush and press sneak to see its crafting recipe.");
                    tips.pair(Material.WRITABLE_BOOK, Material.BRUSH,
                            "Aim at a decorated pot with a brush and a book and quill in your offhand. Press sneak to save the grid in chat and copy its sherds and bricks.");
                    if (tips.targets() == null) {
                        tips.pair(Material.BRUSH, Material.DECORATED_POT,
                                "Hold a decorated pot in your main hand with a brush in your offhand. Aim at a surface and press sneak for the recipe.");
                    }
                }
                if (displays && placed && tips.includes(GuideTarget.DYES) && config.getBoolean("armor-designs", true)) {
                    tips.add(item -> ArmorDye.dyeable(item.getType()),
                            "Hold leather or wolf armor with an empty offhand. Press sneak at a tabletop dye palette to preview its mixed color.");
                }
                if (displays && tips.includes(GuideTarget.CRAFTING) && config.getBoolean("armor-designs", true)) {
                    tips.combination(item -> ArmorDye.pigment(item.getType()) || tips.partner() == null && ArmorDye.dyeable(item.getType()),
                            item -> ArmorDye.dyeable(item.getType()),
                            "Aim at a crafting table with dye in your main hand and leather or wolf armor in your offhand. Press sneak to preview one dye and up to eight dye slots.");
                    if (config.getBoolean("carried-storage", true)) {
                        tips.combination(item -> CarriedStorage.bundle(item.getType()), item -> ArmorDye.dyeable(item.getType()),
                                "Hold a bundle of 1–8 dyes with leather or wolf armor in your offhand. Press sneak at any surface to preview the mix. Each dye counts separately.");
                    }
                }
                if (displays && tips.includes(GuideTarget.CRAFTING) && config.getBoolean("template-copies", true)) {
                    tips.pair(Material.PAPER, item -> TemplateCopies.supports(item.getType()),
                            "Hold a smithing template and press sneak at a crafting table to price one extra copy. Use one offhand paper per extra copy to plan more.");
                }
                if (displays && config.getBoolean("template-copies", true)
                        && (tips.includes(GuideTarget.FRAME) || placed && tips.includes(GuideTarget.ARTIFACTS))) {
                    tips.pair(Material.PAPER, Material.CRAFTING_TABLE, "Hold a crafting table and press sneak at a displayed smithing template to check copy costs. Offhand paper sets the quantity.");
                }
                if (displays && tips.includes(GuideTarget.STAND) && config.getBoolean("armor-designs", true)) {
                    tips.add(Material.BRUSH, "Aim at an armor stand with a brush and press sneak for trim patterns, materials and dye colors.");
                    if (tips.targets() == null) {
                        tips.pair(Material.BRUSH, item -> ArmorStyle.supports(item.getType()),
                                "Hold armor with a brush in your offhand. Aim at a surface and press sneak to read its trim and dye color.");
                    }
                }
                if (displays && tips.includes(GuideTarget.BANNER) && config.getBoolean("banner-patterns", true)) {
                    tips.add(Material.BRUSH, "Aim at a banner with a brush and press sneak for its loom layers.");
                    tips.pair(Material.WRITABLE_BOOK, Material.BRUSH,
                            "Aim at a banner with a brush and a book and quill in your offhand. Press sneak to copy colors and reusable pattern items separately.");
                    if (tips.targets() == null) {
                        tips.pair(Material.BRUSH, item -> BrushInspection.hasDesign(item.getType()),
                                "Hold a decorated shield or banner with a brush in your offhand. Aim at a surface and press sneak to see the banner design.");
                    }
                }
                if (displays && config.getBoolean("golem-sorting", true)) {
                    if (tips.includes(GuideTarget.COPPER_GOLEM)) {
                        tips.add(Material.COPPER_INGOT, "Aim a copper ingot at a copper golem and press sneak to see its job and load. Compare an offhand sample by material.");
                    }
                    if (tips.includes(GuideTarget.PICKUP_CHEST) || tips.includes(GuideTarget.DROP_CHEST)) {
                        tips.add(Material.COPPER_INGOT, "Aim a copper ingot at a chest and press sneak to check its sorting role without opening it.");
                    }
                    if (tips.includes(GuideTarget.PICKUP_CHEST)) {
                        tips.modifier(Material.COPPER_INGOT, item -> true,
                                "Close a copper chest with a copper ingot in your offhand for the next pickup and total loads.");
                    }
                    if (tips.includes(GuideTarget.DROP_CHEST)) {
                        tips.modifier(Material.COPPER_INGOT, item -> !item.isEmpty(),
                                "Close a regular or trapped chest with an offhand copper ingot and a main-hand sample to test a golem delivery.");
                    }
                }
                if (displays && tips.includes(GuideTarget.WAX) && config.getBoolean("wax-inspection", true)) {
                    tips.add(Material.HONEYCOMB, "Hold honeycomb and press sneak to check wax on copper blocks, copper golems or signs.");
                }
            }
            case FARM -> {
                if (!displays) break;
                if (config.getBoolean("farm-inspection", true)) {
                    if (tips.includes(GuideTarget.PLANT)) {
                        tips.add(ItemStack::isEmpty, "Sneak-right-click crops, farmland or eggs with both hands empty.");
                    }
                    if (tips.includes(GuideTarget.PLANT) || tips.includes(GuideTarget.BERRIES)) {
                        tips.add(Material.BONE_MEAL, "Aim at crops, soil, eggs or berry plants with bone meal and press sneak. Eggs include a ground check.");
                    }
                    if (tips.includes(GuideTarget.SOIL)) {
                        tips.add(Material.WATER_BUCKET, "Aim at soil with a water bucket and press sneak to outline a 9 × 9 farm.");
                    }
                    if (tips.targets() == null) {
                        tips.add(Material.BUCKET, "Aim at existing water with an empty bucket and press sneak to check its reach.");
                    }
                    if (tips.includes(GuideTarget.COMPOSTER)) {
                        tips.combination(item -> item.getType() == Material.BONE_MEAL, ItemComponents::compostSample,
                                "Hold bone meal and aim at a composter. Press sneak for layer progress. Put seeds or other compost in your offhand for the fill chance.");
                    }
                    if (tips.includes(GuideTarget.HIVE)) {
                        tips.add(item -> item.getType() == Material.SHEARS || item.getType() == Material.GLASS_BOTTLE,
                                "Aim at a hive or bee nest with shears or a glass bottle and press sneak. Check smoke and honey. A lime arrow marks a clear exit, orange a blocked one.");
                    }
                }
                if (config.getBoolean("animal-inspection", true)) animalTips(tips);
                if (tips.includes(GuideTarget.HARVEST) && config.getBoolean("harvest-hints", true)) {
                    tips.add(Material.SHEARS, "Pick berries or use shears on sheep, hives or pumpkins to see a private tally.");
                }
            }
            case WORKSHOP -> {
                if (!displays) break;
                if (tips.includes(GuideTarget.CRAFTING) && config.getBoolean("crafting-notes", true)) {
                    tips.either(item -> item.getType() == Material.WRITABLE_BOOK,
                            "Keep a book and quill in your offhand. Close a crafting table with a result still showing for private recipe notes. Hover Grid or click Copy list.");
                }
                if (tips.includes(GuideTarget.STONECUTTER) && config.getBoolean("crafting-notes", true)) {
                    tips.either(item -> item.getType() == Material.WRITABLE_BOOK,
                            "Keep a book and quill in your offhand, select a stonecutter recipe and close it with a result showing for a private cut list and stack yield.");
                }
                if (tips.includes(GuideTarget.SMITHING) && config.getBoolean("crafting-notes", true)) {
                    if (tips.view() != OFFHAND) {
                        tips.combination(item -> ItemComponents.wornSlot(item) != null, ItemStack::isEmpty,
                                "Hold armor with an empty offhand and press sneak at a smithing table to compare it with what you wear.");
                    }
                    tips.combination(ItemComponents::comparisonGear, ItemComponents::comparisonGear,
                            "Hold gear or an enchanted book in each hand. Aim at a smithing table and press sneak to compare durability, armor stats and enchantments.");
                    String extra = config.getBoolean("template-copies", true)
                            ? " Keep template includes supplies to duplicate it first when available." : "";
                    tips.either(item -> item.getType() == Material.WRITABLE_BOOK,
                            "Close a smithing table with a result showing and a book and quill in your offhand for a private smithing note." + extra);
                }
                if ((tips.includes(GuideTarget.CRAFTING) || tips.includes(GuideTarget.STONECUTTER))
                        && config.getBoolean("crafting-notes", true)) {
                    tips.either(item -> item.getType() == Material.WRITABLE_BOOK,
                            "Write a goal like ?17x =oak_fence on page one. Close the table or stonecutter with that result showing and click Order to copy the ingredients.");
                    if (config.getBoolean("block-measurements", true)) {
                        tips.either(item -> item.getType() == Material.WRITABLE_BOOK || item.getType() == Material.STRING,
                                "Measure with string first. Take notes on a block recipe within one minute to copy supplies for the measured fill, border, shell or frame.");
                    }
                }
                List<String> timers = new ArrayList<>();
                if (tips.includes(GuideTarget.CAMPFIRE)) timers.add("lit campfires");
                if (tips.includes(GuideTarget.FURNACE) && config.getBoolean("furnaces", true)) {
                    timers.add("burning furnaces");
                    tips.combination(item -> item.getType() == Material.CLOCK, ItemComponents::fuelSample,
                            "Hold a clock with fuel in your offhand. Aim at a furnace, smoker or blast furnace and press sneak to see standard recipes and fuel needed after the current burn.");
                    tips.pair(Material.PAPER, Material.CLOCK, "Sneak-right-click a cooking furnace, smoker or blast furnace with a clock and offhand paper for batch time and current fuel coverage.");
                }
                if (tips.includes(GuideTarget.BREWING) && config.getBoolean("brewing-stands", true)) {
                    timers.add("active brewing stands");
                    tips.pair(Material.PAPER, Material.CLOCK, "Sneak-right-click a brewing stand with a clock and offhand paper to check each bottle slot, even before adding fuel.");
                    tips.combination(BrewingPlan::bottle, BrewingPlan::ingredient,
                            "Hold a potion with a brewing ingredient in your offhand. Aim at a brewing stand and press sneak to preview the standard mix.");
                    if (config.getBoolean("crafting-notes", true)) {
                        tips.pair(Material.GLASS_BOTTLE, BrewingPlan::bottle,
                                "Hold a finished potion with glass bottles in your offhand. Aim at a brewing stand and press sneak to plan that many bottles, including batches and fuel.");
                        tips.pair(Material.WRITABLE_BOOK, BrewingPlan::bottle,
                                "Hold a potion with a book and quill in your offhand. Aim at a brewing stand and press sneak to copy brewing steps and supplies from water bottles.");
                    }
                }
                if (!timers.isEmpty()) {
                    tips.add(Material.CLOCK, "Sneak-right-click with a clock for timers on " + String.join(" or ", timers) + ".");
                }
                if (tips.includes(GuideTarget.CRAFTER) && config.getBoolean("redstone-labels", true)) {
                    tips.modifier(Material.COMPARATOR, item -> true,
                            "Close a crafter with an offhand comparator. Each occupied or disabled slot adds one signal level, up to nine.");
                }
                if (tips.includes(GuideTarget.CONTAINER_SIGNAL) && config.getBoolean("redstone-labels", true)) {
                    tips.modifier(Material.COMPARATOR, item -> true,
                            "Close a storage block, hopper, furnace or brewing stand with a comparator in your offhand to read its fill signal. In ordinary storage, hold a sample to find the next level.");
                }
                if (tips.includes(GuideTarget.CIRCUIT) && config.getBoolean("redstone-labels", true)) {
                    tips.add(Material.COMPASS, "Sneak-right-click a circuit with a compass to read power or rail direction.");
                    if (tips.targets() == null || !tips.includes(GuideTarget.BOOKSHELF)
                            && !tips.includes(GuideTarget.JUKEBOX) && !tips.includes(GuideTarget.LECTERN)
                            && !tips.includes(GuideTarget.RAIL) && !tips.includes(GuideTarget.DIODE) && !tips.includes(GuideTarget.WIRE)) {
                        tips.add(Material.REDSTONE_TORCH, "Aim and press sneak with a redstone torch to trace outputs, check power and comparator signals or read a note block silently.");
                    }
                    if (tips.includes(GuideTarget.PULSE)) {
                        tips.pair(Material.CLOCK, Material.REDSTONE_TORCH,
                                "Hold a redstone torch with a clock in your offhand. Press sneak at a wire or switch to time pulses for 10 seconds. Repeat to finish early.");
                    }
                    if (tips.includes(GuideTarget.WIRE)) {
                        tips.add(Material.REDSTONE_TORCH, "Press sneak with a redstone torch at dust. Aqua dots mark side connections. Orange and ↑ show where the wire climbs.");
                    }
                    if (tips.includes(GuideTarget.DIODE)) {
                        tips.add(Material.REDSTONE_TORCH, "Press sneak with a redstone torch at a repeater or comparator. Aqua marks the main input, lime the output and orange the side inputs.");
                    }
                    if (tips.includes(GuideTarget.RAIL)) {
                        tips.add(Material.REDSTONE_TORCH, "Aim at a rail and press sneak with a redstone torch. Dots mark both ends. Orange marks the uphill end.");
                    }
                    if (tips.includes(GuideTarget.BOOKSHELF)) {
                        tips.add(Material.REDSTONE_TORCH, "Aim at a chiseled bookshelf and press sneak with a redstone torch to check the last slot and signal.");
                    }
                    if (tips.includes(GuideTarget.JUKEBOX)) {
                        tips.add(Material.REDSTONE_TORCH, "Aim at a jukebox and press sneak with a redstone torch to check disc length and signal.");
                    }
                    if (tips.includes(GuideTarget.LECTERN)) {
                        tips.add(Material.REDSTONE_TORCH, "Aim at a lectern and press sneak with a redstone torch to check the comparator output without turning the page.");
                    }
                    if (tips.targets() == null) {
                        tips.pair(Material.REDSTONE_TORCH, item -> FlatItemModel.isDisc(item.getType()),
                                "Hold a music disc with a redstone torch in your offhand. Aim at a surface and press sneak for disc length and signal.");
                    }
                }
                if (tips.includes(GuideTarget.FRAME) && config.getBoolean("redstone-labels", true)) {
                    tips.add(Material.REDSTONE_TORCH, "Aim at an item frame with a redstone torch and press sneak to check its signal without turning it.");
                }
                if (tips.includes(GuideTarget.ENCHANTING) && config.getBoolean("enchanting-rooms", true)) {
                    tips.add(Material.LAPIS_LAZULI, "Aim at an enchanting table with lapis lazuli and press sneak. Green marks active bookshelves, aqua marks open spots and orange marks blocked gaps.");
                }
                if (tips.targets() == null && config.getBoolean("mending-estimates", true)) {
                    tips.combination(item -> item.getType() == Material.EXPERIENCE_BOTTLE && !ItemComponents.hidesName(item),
                            item -> ItemComponents.mendingWear(item) != null,
                            "Hold XP bottles and put damaged Mending gear in your offhand. Aim at a block and press sneak to preview XP and bottle counts for that item alone.");
                }
                boolean anvil = tips.includes(GuideTarget.ANVIL) && config.getBoolean("anvil-estimates", true);
                if (anvil && config.getBoolean("crafting-notes", true)) {
                    tips.either(item -> item.getType() == Material.WRITABLE_BOOK,
                            "Close an anvil with a result showing and a book and quill in your offhand for a private anvil quote. Hover Inputs to compare the two slots.");
                }
                boolean grindstone = tips.includes(GuideTarget.GRINDSTONE) && config.getBoolean("grindstone-estimates", true);
                if (grindstone) {
                    tips.pair(Material.BOOK, item -> GrindstoneReading.single(item) != null,
                            "Hold one enchanted item or enchanted book with a plain book in your offhand. Aim and press sneak for grindstone XP and curse counts.");
                }
                if (!anvil && !grindstone || !tips.matches(item -> ItemComponents.wear(item) != null)) break;
                var other = tips.partner();
                boolean pair = other == null || RepairEstimates.matchingPair(tips.held(), other) && ItemComponents.wear(other) != null;
                if (anvil) {
                    boolean material = other != null && !other.isEmpty() && tips.held().isRepairableBy(other);
                    if (tips.view() != OFFHAND && (other == null || material && !ItemComponents.hidesName(other))
                            && tips.matches(ItemComponents::materialRepair)) {
                        tips.lines().add("Aim at an anvil and press sneak with damaged gear in hand and repair material in your offhand for durability and a Survival level estimate.");
                    }
                    if (pair && (other == null || !material && ItemComponents.anvilPair(tips.held(), other))) {
                        tips.lines().add("Hold two worn tools of the same type, one in each hand. Aim at an anvil and press sneak for combined durability and excess.");
                    }
                }
                if (grindstone && pair) {
                    tips.lines().add("Hold matching worn gear in both hands. Aim at a grindstone and press sneak for combined durability. Grinding removes non-curse enchantments.");
                }
            }
            case EXPLORE -> {
                if (!displays) break;
                if (tips.includes(GuideTarget.SCAFFOLDING) && config.getBoolean("block-measurements", true)) {
                    tips.add(Material.BAMBOO, "Aim at scaffolding with bamboo and press sneak to check its remaining horizontal reach without new supports.");
                }
                if (tips.targets() == null && config.getBoolean("block-measurements", true)) {
                    tips.add(Material.STRING, "Hold string and press sneak at two corners within 30 seconds to measure a build. Aim at air to reset.");
                    tips.add(Material.STRING, "Use /" + label + " measure for one minute after marking both corners. Change your offhand item and click Refresh to redraw or check supplies. Click Copy list for rails, wire, scaffolding, obsidian or torches.");
                    tips.pair(Material.CLOCK, Material.STRING, "Hold string with an offhand clock and mark two floor blocks at least five blocks apart. Check the route with /"
                            + label + " measure and click Time run or Lap to start.");
                    tips.add(Material.STRING, "Mark two floor blocks with string, stand on the first and use /" + label
                            + " measure time. Wait for Go, then cross the lime finish. Use /" + label + " measure time stop to cancel.");
                    tips.add(Material.STRING, "Use /" + label + " measure lap to run to the lime square and back to aqua. Check both splits and your personal best in chat.");
                    tips.combination(item -> item.getType() == Material.CLOCK && NoteItems.visible(item),
                            item -> item.getType() == Material.STRING && NoteItems.visible(item),
                            "After marking both ends, hold a clock with string in your offhand. Aim at a floor block and press sneak to add a checkpoint.");
                    tips.add(Material.STRING, "Aim at up to four floor blocks after marking the finish. Use /" + label
                            + " measure checkpoint at each. Cross orange in order and reverse on the way back. Add undo to remove the last.");
                    tips.add(Material.STRING, "Aim at a new first corner within 12 blocks and use /" + label
                            + " measure move to shift your private plan and checkpoints. The original timer keeps running.");
                    tips.add(Material.STRING, "Use /" + label + " measure rotate to turn right around your first mark. Use /"
                            + label + " measure mirror x to flip east/west or mirror z to flip north/south.");
                    tips.add(Material.STRING, "Use /" + label + " measure reverse to swap corners and reverse checkpoint order. With a clock or redstone dust in your offhand, click Reverse in the private preview.");
                    tips.add(Material.STRING, "Click Supplies or use /" + label + " measure list to check what you still need."
                            + (config.getBoolean("carried-storage", true) ? " Use /" + label + " measure packed to count boxes and bundles too." : ""));
                    tips.combination(item -> item.getType() == Material.STRING, BlockMeasurements::sampleBlock,
                            "Measure with string and a block in your offhand to check fill and shell costs. Frame counts all twelve edges. Flat walls and floors show the border cost.");
                    tips.pair(Material.GLOW_INK_SAC, Material.STRING, "Measure with string and mark the second corner with a glow ink sac in your offhand for a brief outline only you can see.");
                    tips.pair(Material.STRING, Material.GLOW_INK_SAC, "Press sneak with a glow ink sac and offhand string to redraw your last box for up to a minute.");
                    tips.pair(Material.GLOWSTONE_DUST, Material.STRING, "Measure with string and glowstone dust in your offhand for an orange outline and directions to the center from your second mark.");
                    tips.pair(Material.LEAD, Material.STRING, "Measure a flat wall or floor with string and a lead in your offhand. Trace a circle or oval 3–31 blocks per side. Lime dots mark the arch on a wall.");
                    tips.combination(item -> item.getType() == Material.STRING || item.getType() == Material.PAPER,
                            item -> item.getType() == Material.ITEM_FRAME || item.getType() == Material.GLOW_ITEM_FRAME,
                            "Measure a map wall with string and an offhand item frame or glow item frame. Hold 1–4 paper and run /"
                                    + label + " measure list to plan the zoom and check supplies.");
                    tips.pair(Material.SNOWBALL, Material.STRING,
                            "Mark a level floor 3–31 blocks per side with string. The snowball count in your offhand selects a dome layer. Lime marks the top of each column.");
                    tips.combination(BlockMeasurements::sampleBlock, item -> switch (item.getType()) {
                        case LEAD, ARROW, SPECTRAL_ARROW, STICK -> true;
                        case null, default -> false;
                    }, "Hold a block with an offhand lead, arrow, spectral arrow or sticks. Use /" + label
                            + " measure list to price the rim, line or one block per post.");
                    tips.pair(Material.SNOWBALL, BlockMeasurements::sampleBlock,
                            "Keep snowballs in your offhand and hold a block. Use /" + label + " measure list to price the whole dome in that block.");
                    tips.pair(Material.FLINT_AND_STEEL, Material.STRING,
                            "Mark opposite outer corners of a vertical portal frame with string and offhand flint and steel. Purple dots skip the four optional corners.");
                    tips.pair(Material.SCAFFOLDING, Material.STRING, "Measure a level row with string and offhand scaffolding. Stack size sets walkway height. Build towers at the orange dots, then work inward.");
                    tips.pair(Material.STICK, Material.STRING, "Measure a straight row or column with string. Hold 2–64 sticks in your offhand, one per post. Yellow dots space the posts including both ends.");
                    tips.pair(Material.ARROW, Material.STRING, "Measure with string and an ordinary arrow in your offhand to trace a diagonal path or roofline. Refresh /" + label + " measure for the nearby stretch.");
                    tips.pair(Material.SPECTRAL_ARROW, Material.STRING, "Use string with an offhand spectral arrow for a connected border. Each orange dot shares a block face with the next. Refresh /" + label + " measure as you walk.");
                    tips.pair(Material.REDSTONE, Material.STRING, "Measure level supports with string and offhand redstone dust. Follow X first. Lime marks a dust turn and red dots mark repeater positions. Refresh /" + label + " measure as you walk.");
                    tips.combination(item -> item.getType() == Material.STRING, BlockMeasurements::lightingTool,
                            "Measure a level floor with string and an offhand torch. Orange dots mark torch positions for open air. Compare regular, soul and copper torches with /" + label + " measure.");
                    tips.pair(Material.WATER_BUCKET, Material.STRING, "Measure a level field with string and an offhand water bucket. Aqua dots mark water tiles every nine blocks. Walk and refresh /" + label + " measure for the next rows.");
                    tips.pair(Material.STRING, GableRoof::tool,
                            "Hold stairs or slabs with string in your offhand. Mark level corners for a gable roof. Aqua marks bottom slabs, lime marks top slabs. Refresh /" + label + " measure along the ridge.");
                    tips.pair(Material.LEATHER_BOOTS, Material.STRING, "Measure between two floors with string and offhand leather boots. Orange marks stairs, aqua marks full blocks and lime marks a landing. Reverse the marks to turn the other way.");
                    tips.pair(Material.LEATHER_BOOTS, GradedPath::stair, "Keep leather boots in your offhand and hold stairs. Use /"
                            + label + " measure list for the stairs and matching full blocks, including a level landing at a turn.");
                    tips.pair(Material.MINECART, Material.STRING, "Measure between two supports with string and an offhand minecart. Orange marks slopes, aqua marks flat rails and lime marks a curve. Count both stations.");
                    tips.pair(Material.FURNACE_MINECART, Material.STRING, "Measure with string and a furnace minecart in your offhand for powered rails. Supply redstone at each red dot. Use an ordinary rail on the lime turn.");
                    if (config.getBoolean("spyglass-pins", true)) {
                        tips.pair(Material.STRING, Material.SPYGLASS,
                                "Zoom with a spyglass and string in your offhand. Press sneak to measure a corner up to 64 blocks away.");
                        tips.pair(Material.STRING, Material.SPYGLASS,
                                "Measure repeatedly from a marker. Keep the spyglass down, put string in your offhand and press sneak at each new endpoint.");
                        tips.combination(item -> item.getType() == Material.SPYGLASS, BlockMeasurements::planningTool,
                                "Plan from your marker. Keep the spyglass down and press sneak at a new endpoint. Use the same offhand tools as string, like an arrow for a line or leather boots for stairs.");
                        tips.combination(item -> item.getType() == Material.SPYGLASS, BlockMeasurements::sampleBlock,
                                "Price a build from your marker. Keep the spyglass down with a sample block in your offhand. Press sneak at each new endpoint to check your supplies.");
                    }
                }
                if (tips.includes(GuideTarget.PLAYER) && config.getBoolean("block-measurements", true)
                        && config.getBoolean("measurement-sharing", true)) {
                    tips.add(Material.STRING, "Offer your last measurement with /" + label + " measure share. Aim at a nearby builder and use /"
                            + label + " measure view with your own offhand item. Click Supplies to check your inventory. End sharing with /" + label + " measure stop.");
                    tips.add(Material.STRING, "Stand on a shared start, aim at the builder and use /" + label
                            + " measure view time or /" + label + " measure view lap. Your countdown and finish time stay private.");
                    tips.add(Material.STRING, "Start together on a shared course. The builder uses /" + label
                            + " measure group or /" + label + " measure group lap. Stand in aqua, aim at them and use /" + label
                            + " measure view group with at least three seconds left. Each runner gets a private time.");
                    if (config.getBoolean("hover-labels", true) && config.getBoolean("item-presentations", true)) {
                        tips.add(Material.STRING, "Measure a route, hold string with an offhand minecart and aim at a helper. Use /"
                                + label + " measure request to share just the full material list for 20 seconds.");
                    }
                    tips.add(Material.STRING, "After finishing the same shared run or lap, aim at each other and click Compare or use /"
                            + label + " measure compare within 15 seconds to compare times and checkpoint gaps.");
                    tips.pair(Material.PAPER, Material.GLOW_INK_SAC, "Aim at a builder sharing a measurement within five blocks. Press sneak with a glow ink sac and offhand paper to see their outline.");
                }
                if (tips.includes(GuideTarget.PLAYER) && config.getBoolean("spyglass-pins", true)) {
                    if (tips.targets() == null) {
                        tips.add(Material.SPYGLASS, "Press sneak while zoomed with a spyglass. Follow your distance marker for 30 seconds.");
                        tips.pair(Material.NAME_TAG, Material.SPYGLASS,
                                "Zoom with a spyglass and a renamed name tag in your offhand. Press sneak to label your marker. Shared copies include the label.");
                        tips.add(Material.SPYGLASS, "Use /" + label + " pin status to check direction, time remaining and sharing.");
                        tips.add(Material.SPYGLASS, "Mark empty sky or use /" + label + " pin clear to clear it early.");
                    }
                    if (config.getBoolean("pin-sharing", true)) {
                        tips.add(Material.SPYGLASS, "Use /" + label + " pin share to offer this marker. Aim at a nearby sharer and use /"
                                + label + " pin copy to follow theirs.");
                        tips.pair(Material.PAPER, Material.SPYGLASS,
                                "Hold a lowered spyglass with paper in your offhand. Aim at a player sharing a marker within five blocks and press sneak to copy it.");
                    }
                }
                if (tips.includes(GuideTarget.TARGET) && config.getBoolean("hand-games", true)) {
                    tips.pair(Material.CLOCK, Material.BLAZE_ROD,
                            "Hold a blaze rod and an offhand clock. Tap sneak at a target block within five blocks, release, then tap again at Go to test your reaction time.");
                }
                if (tips.includes(GuideTarget.PLAYER) && config.getBoolean("hand-games", true)) {
                    tips.pair(Material.CLOCK, Material.BLAZE_ROD,
                            "For a reaction match, both hold a blaze rod with an offhand clock. Aim at each other within five blocks and tap sneak within 15 seconds. Release, then tap again at Go.");
                    tips.add("Decide who goes first. Aim at each other within five blocks and use /" + label
                            + " play to pick rock, paper or shears within 15 seconds. Choose First to 2 for a match. Only you two see the result.");
                }
                boolean projectiles = config.getBoolean("projectile-readings", true);
                if (projectiles && tips.includes(GuideTarget.CRAFTING)) {
                    tips.pair(Material.FEATHER, Material.FLINT,
                            "Hold flint with an offhand feather. Aim at a crafting table and press sneak to check plain sticks and plan ordinary arrows.");
                    tips.pair(Material.ARROW, Material.GLOWSTONE_DUST,
                            "Hold glowstone dust with an offhand arrow. Aim at a crafting table and press sneak to plan spectral arrows.");
                    tips.pair(Material.ARROW, Material.LINGERING_POTION,
                            "Hold a lingering potion with ordinary arrows in your offhand. Aim at a crafting table and press sneak to preview tipped arrows and check supplies.");
                }
                if (projectiles && (tips.includes(GuideTarget.PLAYER) || tips.includes(GuideTarget.TARGET))) {
                    tips.pair(Material.TARGET, Material.CLOCK, "Hold a clock with a target block in your offhand. Press sneak to see your match score and time left.");
                    tips.add(Material.TARGET, "Start a target match. Both hold target blocks, aim at each other within five blocks and tap sneak within 15 seconds. Score five hits each in a minute. Sneak with a target to cancel.");
                }
                if (projectiles && tips.includes(GuideTarget.LIGHTNING_ROD)) {
                    tips.combination(item -> item.getType() == Material.TRIDENT, ItemComponents::lightningRod,
                            "Hold a trident with a lightning rod in your offhand. Aim at a placed rod and press sneak to check Channeling, thunder and sky exposure.");
                }
                if (projectiles && tips.includes(GuideTarget.TARGET)) {
                    tips.either(item -> item.getType() == Material.TARGET || TargetScores.practiceTool(item),
                            "Hit a target block with a projectile to check your score and range. Aim for a 15/15 bullseye.");
                    tips.pair(Material.WRITABLE_BOOK, Material.CLOCK, "Hold a clock with your book and quill in your offhand. Press sneak to check your scorecard and time left.");
                    tips.pair(Material.WRITABLE_BOOK, TargetScores::practiceTool,
                            "Keep a book and quill in your offhand for five target hits in one minute. Click Copy score for your private scorecard.");
                }
                if (projectiles && tips.targets() == null) {
                    tips.pair(Material.PAPER, Material.BOW,
                            "Hold a bow with paper in your offhand and press sneak for your next arrow stack and its slot. An unloaded crossbow works too.");
                    tips.pair(Material.PAPER, Material.CROSSBOW,
                            "Hold a loaded crossbow with paper in your offhand and press sneak to check the shots, tipped effects or rocket stars.");
                    tips.pair(Material.PAPER, Material.TRIDENT,
                            "Hold a trident with paper in your offhand and press sneak. Check Riptide in water or rain, Loyalty on throws and remaining durability.");
                }
                if (tips.targets() == null && config.getBoolean("weather-clock", true)) {
                    tips.pair(Material.CLOCK, ItemComponents::lightningRod,
                            "Hold a lightning rod with a clock in your offhand. Aim at a surface and press sneak for world weather and the next change.");
                }
                if (tips.targets() == null && config.getBoolean("moon-calendar", true)) {
                    tips.pair(Material.CLOCK, Material.BOOK,
                            "Hold a plain book with a clock in your offhand. Aim at a surface and press sneak for the time and next full moon.");
                }
                if (tips.includes(GuideTarget.CRAFTING) && config.getBoolean("firework-readings", true)) {
                    tips.pair(Material.PAPER, Material.GUNPOWDER,
                            "Hold gunpowder and offhand paper. Press sneak at a crafting table to compare rocket counts and fuse times for all three flight levels.");
                }
                if (tips.targets() == null && config.getBoolean("firework-readings", true)) {
                    tips.pair(Material.PAPER, item -> FireworkReading.supports(item.getType()),
                            "Check a firework rocket or star with paper in your offhand. Press sneak at a surface to see colors and spot explosive rockets before an elytra flight.");
                    tips.pair(Material.PAPER, item -> item.getType() == Material.ELYTRA || item.getType() == Material.FIREWORK_ROCKET,
                            "Hold elytra, or wear them and hold a rocket. With paper in your offhand, press sneak at a surface to estimate base glide time before repairs.");
                }
                boolean compass = config.getBoolean("compass-readings", true);
                if (compass && (tips.includes(GuideTarget.BED) || tips.includes(GuideTarget.ANCHOR))) {
                    tips.pair(Material.PAPER, Material.COMPASS,
                            "Hold an ordinary compass with paper in your offhand. Aim at a surface and press sneak to find your saved respawn or check a bed or anchor.");
                }
                if (compass && tips.targets() == null) {
                    tips.add(item -> item.getType() == Material.COMPASS || item.getType() == Material.RECOVERY_COMPASS,
                            "Aim at a surface and press sneak with a recovery or lodestone compass for a bearing.");
                    tips.pair(Material.WRITABLE_BOOK, Material.RECOVERY_COMPASS,
                            "Hold a recovery compass with an offhand book and quill. Aim at a surface and tap sneak to save your last death as a waypoint.");
                    tips.pair(Material.INK_SAC, Material.WRITABLE_BOOK,
                            "Hold a book and quill with an ink sac in your offhand. Tap sneak and click Copy waypoint to save your position for a book page.");
                    if (config.getBoolean("spyglass-pins", true)) {
                        tips.pair(Material.SPYGLASS, Material.WRITABLE_BOOK,
                                "Hold a book and quill with a spyglass in your offhand. Tap sneak to copy your own marker as a waypoint.");
                    }
                    tips.pair(Material.LEAD, Material.WRITABLE_BOOK,
                            "Hold a book and quill with offhand leads for a walking tour. Tap sneak to follow consecutive @x y z pages. Lead count selects the start.");
                    tips.pair(Material.FEATHER, Material.WRITABLE_BOOK,
                            "Start a book and quill page with @120 65 -90 Camp. Hold it and tap sneak with 1–64 offhand feathers to follow the matching page in this world.");
                    tips.pair(Material.FEATHER, item -> item.getType() == Material.COMPASS || item.getType() == Material.RECOVERY_COMPASS,
                            "Hold a recovery or lodestone compass with an offhand feather. Tap sneak for live turns above your hotbar for 30 seconds. Tap again to stop."
                                    + (config.getBoolean("spyglass-pins", true) ? " An ordinary compass follows your marker." : ""));
                    if (config.getBoolean("spyglass-pins", true)) {
                        tips.add(Material.COMPASS, "Aim at a surface and press sneak with an ordinary compass to find your active spyglass marker.");
                    }
                }
                if (tips.includes(GuideTarget.BEACON) && config.getBoolean("beacon-planning", true)) {
                    tips.add(ItemComponents::beaconBase,
                            "Aim at a beacon with a mineral block such as an iron block. Press sneak to outline the next full layer.");
                    if (tips.targets() == null) {
                        tips.pair(Material.PAPER, Material.BEACON,
                                "Hold a beacon and press sneak at the floor for a pyramid outline and block count. Use 1–4 sheets of paper in your offhand to choose a tier.");
                    }
                }
                if (tips.includes(GuideTarget.CONDUIT) && config.getBoolean("conduit-planning", true)) {
                    tips.add(ItemComponents::conduitFrame,
                            "Aim at a conduit with prismarine or a sea lantern. Press sneak to check range and see the frame. Aqua marks a starter ring.");
                }
                if (tips.includes(GuideTarget.PORTAL) && config.getBoolean("portal-estimates", true)) {
                    tips.add(Material.FLINT_AND_STEEL, "Aim at a Nether portal or a frame block like obsidian with flint and steel. Press sneak to estimate coordinates.");
                    tips.pair(Material.GOLD_INGOT, Material.FLINT_AND_STEEL,
                            "Use flint and steel with an offhand gold ingot at a portal or frame block to check worn armor for piglins and visible Fire Resistance.");
                }
                if (tips.includes(GuideTarget.FRAME) && config.getBoolean("map-planning", true)
                        && (tips.partner() == null || tips.partner().isEmpty())) {
                    tips.add(Material.FILLED_MAP, "With your offhand empty, aim a filled map at a framed wall map and press sneak. See where your panel fits and how many times to rotate it.");
                }
                if (tips.includes(GuideTarget.CARTOGRAPHY) && config.getBoolean("map-planning", true)) {
                    tips.pair(Material.PAPER, Material.MAP, "Hold an empty map and press sneak at a surface to see where the next map starts. Leave your offhand empty or add 1–4 paper to preview zoom levels.");
                    tips.pair(Material.MAP, Material.FILLED_MAP, "Hold a filled map and an offhand empty map. Face the missing panel and press sneak at a surface for directions and zoom steps.");
                    tips.pair(Material.FILLED_MAP, Material.FILLED_MAP, "Hold a filled map in each hand. Aim at a surface and press sneak to position the offhand map on a north-up map wall.");
                    tips.pair(Material.FEATHER, Material.FILLED_MAP, "Hold a filled map with an offhand feather. Tap sneak to follow live turns to the map center for 30 seconds. Tap again to stop.");
                    tips.pair(Material.PAPER, Material.FILLED_MAP, "Hold a filled map with paper in your offhand. Aim and press sneak to check coverage or return to its edge.");
                }
                if (tips.targets() == null && config.getBoolean("fishing-hints", true)) {
                    if (config.getBoolean("fishing-clock", true)) {
                        tips.pair(Material.CLOCK, Material.FISHING_ROD, "With an offhand clock and your fishing rod in hand, press sneak while the bobber floats. Check the base wait, a fish approaching or a warning about overhead cover.");
                    }
                    tips.add(Material.FISHING_ROD, "Press sneak while your bobber floats to check open water. Lime marks an open spot and orange means check the area. Watch your bobber for a bite cue and your catch.");
                }
                if (tips.includes(GuideTarget.ANCHOR) && config.getBoolean("anchor-charge-hints", true)) {
                    tips.add(Material.GLOWSTONE, "Charge a respawn anchor with glowstone to see its charges.");
                }
            }
        }
    }

    private static void animalTips(Tips tips) {
        if (tips.targets() == null) {
            tips.add(Material.SULFUR_CUBE_BUCKET, "Hold a bucket of sulfur cube and press sneak to check its block and trait.");
            tips.pair(Material.SULFUR_CUBE_BUCKET, Material.SULFUR_CUBE_BUCKET,
                    "Hold a bucket of sulfur cube in each hand and press sneak to compare blocks and traits without releasing either cube.");
        }
        if (tips.includes(GuideTarget.SHEARABLE)) {
            tips.add(Material.SHEARS, "Aim shears at a mob and press sneak to check what you can shear."
                    + (tips.includes(GuideTarget.MOOSHROOM) ? " Shearing a mooshroom turns it into a cow." : ""));
        }
        if (tips.includes(GuideTarget.GOLEM_FRAME)) {
            tips.add(item -> GolemFrame.tool(item.getType()),
                    "Hold a carved pumpkin or jack o'lantern. Aim at the block under the future head and press sneak to check an upright golem frame. Add aqua, clear red, place the head at orange.");
        }
        if (tips.includes(GuideTarget.IRON_GOLEM)) {
            tips.add(Material.IRON_INGOT, "Aim iron ingots at an iron golem and press sneak to preview one repair and count ingots to full health.");
        }
        if (tips.includes(GuideTarget.LEASH)) {
            tips.add(Material.LEAD, "Aim at a mob or boat leashed to you with a spare lead and press sneak. Keep holding it to watch lead distance for ten seconds.");
        }
        if (tips.includes(GuideTarget.RESCUE)) {
            tips.pair(Material.WATER_BUCKET, Material.NAUTILUS_SHELL,
                    "Aim a nautilus shell at a fish, tadpole or axolotl with a water bucket in your offhand and press sneak to check drying time and bucket history.");
        }
        if (tips.includes(GuideTarget.SCHOOL) && (tips.partner() == null || tips.partner().getType() != Material.WATER_BUCKET)) {
            tips.add(Material.NAUTILUS_SHELL, "Aim a nautilus shell at a cod, salmon or tropical fish and press sneak to count its school and mark a visible leader.");
        }
        if (tips.includes(GuideTarget.TROPICAL_FISH) || tips.includes(GuideTarget.SALMON)
                || tips.includes(GuideTarget.AXOLOTL)) {
            tips.add(Material.NAME_TAG, "Aim at a tropical fish, salmon or axolotl with a name tag and press sneak to identify its colors, size or variant.");
            if (tips.includes(GuideTarget.TROPICAL_FISH)) {
                tips.add(Material.TROPICAL_FISH_BUCKET, "Aim at a tropical fish with a bucket of tropical fish and press sneak to compare pattern, body and marking colors.");
            }
            if (tips.includes(GuideTarget.SALMON)) {
                tips.add(Material.SALMON_BUCKET, "Aim at a salmon with a bucket of salmon and press sneak to compare sizes without releasing it.");
            }
            if (tips.includes(GuideTarget.AXOLOTL)) {
                tips.add(Material.AXOLOTL_BUCKET, "Aim at an axolotl with a bucket of axolotl and press sneak to compare variants without releasing it.");
            }
        }
        if (tips.includes(GuideTarget.BOAT_TRIP) || tips.includes(GuideTarget.PLAYER)) {
            tips.add(item -> BoatTrip.tool(item.getType()),
                    "Hold a boat or raft. Aim at a mob, friend or boat and press sneak to check boarding width, seats or visible riders.");
        }
        if (tips.includes(GuideTarget.CAMEL)) {
            tips.add(Material.SADDLE, "Aim a saddle at a camel or camel husk and press sneak to check steering and count visible riders.");
        }
        if (tips.includes(GuideTarget.PIG)) {
            tips.add(Material.CARROT_ON_A_STICK, "Aim a carrot on a stick at a pig and press sneak to check its saddle and estimate boosts before riding.");
        }
        if (tips.includes(GuideTarget.STRIDER)) {
            tips.add(Material.WARPED_FUNGUS_ON_A_STICK, "Aim warped fungus on a stick at a strider and press sneak to check for shivering and estimate boosts before riding.");
        }
        if (tips.includes(GuideTarget.BEE)) {
            tips.add(item -> item.getType() == Material.BEEHIVE || item.getType() == Material.BEE_NEST,
                    "Aim a beehive or bee nest at a bee and press sneak to check its saved hive, nectar and hive delay.");
            tips.add(Material.FLOWER_POT, "Aim a flower pot at a bee and press sneak to find the flower it remembers.");
        }
        if (tips.includes(GuideTarget.ARMADILLO)) {
            tips.add(Material.BRUSH, "Aim a brush at an armadillo and press sneak to check growth or remaining brush uses at base cost.");
        }
        if (tips.includes(GuideTarget.TURTLE)) {
            tips.add(Material.SEAGRASS, "Aim at a turtle with seagrass and press sneak. If it has eggs, check the direction home and when it is near its nesting beach.");
        }
        if (tips.includes(GuideTarget.MOOSHROOM)) {
            tips.add(Material.BOWL, "Aim at a mooshroom with a bowl and press sneak to check stew readiness before using a flower.");
        }
        if (tips.includes(GuideTarget.GOAT)) {
            tips.add(Material.GOAT_HORN, "Aim at a goat with a goat horn and press sneak to compare its horn group and check how many horns remain.");
        }
        if (tips.includes(GuideTarget.RAM_BLOCK)) {
            tips.add(Material.GOAT_HORN, "Aim a goat horn at a wall and press sneak to see if that block can break a horn. Test both heights.");
        }
        if (tips.includes(GuideTarget.DIG_SOIL)) {
            tips.add(Material.PITCHER_POD, "Aim a pitcher pod at the ground and press sneak to check for diggable material for sniffers.");
        }
        if (tips.includes(GuideTarget.SNIFFER)) {
            tips.add(Material.PITCHER_POD, "Aim at a sniffer with a pitcher pod and press sneak to check its activity and mark visible dig sites within 12 blocks.");
        }
        if (tips.includes(GuideTarget.DRIED_GHAST)) {
            tips.add(Material.SNOWBALL, "Aim a snowball at a dried ghast and press sneak to check hydration and steps to a ghastling.");
        }
        if (tips.includes(GuideTarget.HAPPY_GHAST)) {
            tips.add(Material.SNOWBALL, "Aim snowballs at a ghastling and press sneak to preview growth after one feed or several.");
            tips.add(item -> GhastCare.harness(item.getType()),
                    "Aim a harness at a happy ghast and press sneak to compare harnesses and count visible riders.");
        }
        if (tips.includes(GuideTarget.GROWTH)) {
            tips.add(Material.GOLDEN_DANDELION, "Aim a golden dandelion at a baby and press sneak. Check the growth reset before locking or unlocking its age.");
        }
        if (tips.includes(GuideTarget.TADPOLE)) {
            tips.add(Material.SLIME_BALL, "Aim at a tadpole with slimeballs and press sneak. Preview time to a frog after one feed and the useful part of your stack.");
        }
        if (tips.includes(GuideTarget.SULFUR_CUBE)) {
            tips.add(Material.SLIME_BALL, "Aim slimeballs at a sulfur cube and press sneak to check growth and when you can use an empty bucket.");
            tips.add(Material.SULFUR, "Hold sulfur and press sneak at a sulfur cube to identify the block inside.");
            tips.combination(item -> item.getType() == Material.SULFUR, ItemComponents::visibleBlock,
                    "Hold sulfur with a sample in your offhand. Aim at a sulfur cube and press sneak to preview a block swap and its trait.");
        }
        if (tips.includes(GuideTarget.FROG) || tips.includes(GuideTarget.MAGMA_CUBE)) {
            tips.add(item -> Froglights.tool(item.getType()),
                    "Hold magma cream or a froglight and press sneak. Aim at a frog to check the light it produces or a magma cube to check its size.");
        }
        if (tips.includes(GuideTarget.ALLAY)) {
            tips.add(Material.AMETHYST_SHARD, "Aim at an allay with an amethyst shard and press sneak to check dancing and duplication cooldown.");
            tips.combination(item -> item.getType() == Material.NOTE_BLOCK, ItemComponents::allaySample,
                    "Hold a note block and an offhand sample. Aim at an allay and press sneak to test its item filter.");
        }
        if (tips.includes(GuideTarget.ANIMAL)) {
            tips.add(Material.CLOCK, "Aim at an animal with a clock and press sneak. Check your pet’s hearts and sitting pose.");
            tips.pair(Material.BOWL, Material.CLOCK, "With a clock in your main hand and a bowl in your offhand, aim at an animal and press sneak to see which foods you carry for it. Young farm animals show growth after feeding.");
            if (tips.includes(GuideTarget.SHEEP)) {
                tips.pair(Material.CLOCK, Material.WHEAT, "Hold wheat with an offhand clock. Press sneak at an adult sheep to mark its wool color for 30 seconds.");
                tips.pair(Material.WHEAT, Material.CLOCK, "Swap to a clock with offhand wheat and press sneak at a different adult sheep to preview their lamb's wool.");
                tips.combination(item -> item.getType() == Material.CLOCK, item -> LambColor.sample(item.getType()) != null,
                        "Hold a clock with wool in your offhand and press sneak at an adult sheep. Preview the lamb color if the other parent matched your wool.");
            }
            if (tips.includes(GuideTarget.HORSE)) {
                tips.pair(Material.CLOCK, Material.SADDLE, "Hold a saddle and an offhand clock. Aim at an adult horse and press sneak to mark its traits for 30 seconds.");
                tips.pair(Material.SADDLE, Material.CLOCK, "Swap to a clock with an offhand saddle. Aim at another adult horse and press sneak to compare hearts, speed and jump.");
                tips.pair(Material.GOLDEN_CARROT, Material.CLOCK, "After marking a horse, hold a clock with an offhand golden carrot and press sneak at another adult horse for possible foal traits.");
                tips.pair(Material.FEATHER, Material.CLOCK, "Hold a clock with an offhand feather and press sneak at an adult horse to preview full jump height in blocks. Orange marks the peak.");
            }
            if (tips.includes(GuideTarget.HORSE_ARMOR)) {
                tips.combination(item -> item.getType() == Material.CLOCK, item -> MountArmor.horse(item.getType()),
                        "Aim a clock at your adult horse or zombie horse with horse armor in your offhand. Press sneak to compare armor points and toughness.");
            }
            if (tips.includes(GuideTarget.PARROT)) {
                tips.combination(item -> item.getType() == Material.CLOCK, ItemComponents::parrotPoison,
                        "Check food before feeding a parrot. Aim a clock at the bird with a cookie in your offhand and press sneak for a poison warning.");
                tips.combination(item -> item.getType() == Material.CLOCK, ItemComponents::parrotTreat,
                        "Hold a clock with seeds in your offhand. Aim at a wild parrot and press sneak to check taming odds.");
            }
            if (tips.includes(GuideTarget.CAT)) {
                tips.combination(item -> item.getType() == Material.CLOCK, ItemComponents::catTreat,
                        "Hold a clock with raw fish in your offhand. Aim at a wild cat and press sneak to check taming odds.");
            }
            if (tips.includes(GuideTarget.NAUTILUS)) {
                tips.combination(item -> item.getType() == Material.CLOCK, item -> MountArmor.nautilus(item.getType()),
                        "Aim a clock at your adult nautilus or zombie nautilus with nautilus armor in your offhand. Press sneak to compare armor points and toughness.");
                tips.combination(item -> item.getType() == Material.CLOCK, ItemComponents::nautilusTreat,
                        "Hold a clock with pufferfish or a pufferfish bucket in your offhand. Aim at a wild adult nautilus and press sneak to check taming odds.");
                tips.add(Material.SADDLE, "Aim a saddle at a nautilus or zombie nautilus and press sneak. Check a wild mount before taming or check your own saddle and visible rider.");
                tips.combination(item -> item.getType() == Material.CLOCK, ItemComponents::nautilusFood,
                        "Aim a clock at your adult nautilus or zombie nautilus and press sneak with a fish or fish bucket in your offhand to preview healing.");
            }
            boolean wolf = tips.includes(GuideTarget.WOLF);
            if (wolf || tips.includes(GuideTarget.CAT)) {
                tips.combination(item -> item.getType() == Material.CLOCK,
                        tips.targets() == null ? ItemComponents::petFood : item -> ItemComponents.petFood(item, wolf),
                        "Aim at your wolf or cat with a clock and suitable food in your offhand. Press sneak to preview healing and portions needed.");
                tips.combination(item -> item.getType() == Material.CLOCK,
                        tips.targets() == null ? ItemComponents::collarSample : item -> ItemComponents.collarSample(item, wolf),
                        "Aim at your wolf or cat with a clock and dye in your offhand. Press sneak to compare collar colors without using the dye.");
            }
            if (wolf) {
                tips.pair(Material.BONE, Material.CLOCK, "Hold a clock with bones in your offhand. Aim at a wild wolf and press sneak to check taming odds.");
                tips.add(Material.ARMADILLO_SCUTE, "Aim at your armored wolf with armadillo scutes and press sneak to estimate repairs.");
            }
        }
    }
}
