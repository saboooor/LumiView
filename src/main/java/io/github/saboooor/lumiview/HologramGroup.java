package io.github.saboooor.lumiview;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** Personal display preferences. The global switch never overwrites individual choices. */
enum HologramGroup {
    GLOBAL("holograms", "holograms"),
    HOVER("hover", "hover labels"),
    DROPS("drops", "dropped item labels"),
    BLOCKS("blocks", "block displays"),
    WORKSTATIONS("workstations", "workstation previews"),
    ACTIVITY("activity", "activity hints and animations"),
    ANIMATIONS("animations", "moving item animations");

    private static final List<HologramGroup> GROUPS = Arrays.stream(values()).filter(group -> group != GLOBAL).toList();
    static final List<String> OPTIONS = GROUPS.stream().map(group -> group.option).toList();
    // Outgoing inventory privacy is independent of the player's own display preferences.
    static final List<String> PRIVACY_OPTIONS = List.of("on", "off", "status");
    private static final NamespacedKey PRIVATE_KEY = NamespacedKey.fromString("lumiview:private_inventory");
    private static final Set<UUID> PRIVATE_INVENTORIES = new HashSet<>();
    private static long activityHides;

    private final String option;
    private final String description;
    private final NamespacedKey key;
    private final Set<UUID> hidden = new HashSet<>();

    HologramGroup(String option, String description) {
        this.option = option;
        this.description = description;
        key = NamespacedKey.fromString("lumiview:hidden_" + option);
    }

    static HologramGroup parse(String name) {
        for (var group : GROUPS) if (group.option.equalsIgnoreCase(name)) return group;
        return null;
    }

    String option() { return option; }

    boolean enabledFor(UUID id) { return !hidden.contains(id); }

    boolean visibleTo(Player player) {
        if (player == null) return false;
        UUID id = player.getUniqueId();
        return GLOBAL.enabledFor(id) && (this == GLOBAL || enabledFor(id))
                && (this != ANIMATIONS || ACTIVITY.enabledFor(id));
    }

    void setHidden(Player player, boolean value) {
        if (!value) hidden.remove(player.getUniqueId());
        else if (hidden.add(player.getUniqueId()) && (this == GLOBAL || this == ACTIVITY || this == ANIMATIONS)) {
            activityHides++;
        }
    }

    // Existing temporary labels can lose viewers but never gain them when a preference is restored.
    static long activityHides() { return activityHides; }

    static void restore(Player player) {
        var data = player.getPersistentDataContainer();
        for (var group : values()) group.setHidden(player, data.has(group.key, PersistentDataType.BYTE));
        setPrivateInventory(player, data.has(PRIVATE_KEY, PersistentDataType.BYTE));
    }

    static void forget(Player player) {
        UUID id = player.getUniqueId();
        for (var group : values()) group.hidden.remove(id);
        PRIVATE_INVENTORIES.remove(id);
    }

    static void clear() {
        for (var group : values()) group.hidden.clear();
        PRIVATE_INVENTORIES.clear();
    }

    static boolean privateInventory(Player player) { return PRIVATE_INVENTORIES.contains(player.getUniqueId()); }

    static void setPrivateInventory(Player player, boolean enabled) {
        if (enabled) PRIVATE_INVENTORIES.add(player.getUniqueId());
        else PRIVATE_INVENTORIES.remove(player.getUniqueId());
    }

    static void privacy(Player player, String label, String[] args) {
        String option = args.length == 1 ? "status" : args[1].toLowerCase(Locale.ROOT);
        if (args.length > 2 || !PRIVACY_OPTIONS.contains(option)) {
            player.sendMessage(Component.text("/" + label + " privacy [on|off|status]", NamedTextColor.GRAY));
            return;
        }
        boolean enabled = option.equals("status") ? privateInventory(player) : option.equals("on");
        if (enabled != privateInventory(player)) {
            if (enabled) player.getPersistentDataContainer().set(PRIVATE_KEY, PersistentDataType.BYTE, (byte) 1);
            else player.getPersistentDataContainer().remove(PRIVATE_KEY);
            setPrivateInventory(player, enabled);
        }
        player.sendMessage(enabled
                ? Component.text("Inventory privacy on. Only you see your menu previews and moves. "
                        + "Others can still show shared storage.", NamedTextColor.GREEN)
                : Component.text("Inventory privacy off. Nearby players can see public menu previews and moves.",
                        NamedTextColor.GRAY));
    }

    /** Return true only when the command has just hidden this group. */
    boolean apply(Player player, String action, String label) {
        UUID id = player.getUniqueId();
        boolean previous = hidden.contains(id);
        boolean hide = switch (action) {
            case "toggle" -> !previous;
            case "show" -> false;
            case "hide" -> true;
            default -> previous;
        };
        if (hide != previous) {
            if (hide) player.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            else player.getPersistentDataContainer().remove(key);
            setHidden(player, hide);
        }
        String subject = "LumiView " + description;
        if (hide) {
            player.sendMessage(Component.text(subject + " hidden.", NamedTextColor.GRAY));
        } else if (!GLOBAL.visibleTo(player)) {
            player.sendMessage(Component.text(subject + " enabled. Run /" + label + " show to restore enabled groups.",
                    NamedTextColor.GRAY));
        } else if (this == ANIMATIONS && !ACTIVITY.enabledFor(id)) {
            player.sendMessage(Component.text(subject + " enabled. Run /" + label + " show activity to see them.",
                    NamedTextColor.GRAY));
        } else {
            String excluded = "";
            if (this == GLOBAL) {
                excluded = GROUPS.stream().filter(group -> group.hidden.contains(id))
                        .map(group -> group.option).collect(Collectors.joining(", "));
            } else if (this == ACTIVITY && !ANIMATIONS.enabledFor(id)) {
                excluded = ANIMATIONS.option;
            }
            String suffix = excluded.isEmpty() ? "." : " except for " + excluded + ".";
            player.sendMessage(Component.text(subject + " shown" + suffix, NamedTextColor.GREEN));
        }
        return hide && !previous;
    }
}
