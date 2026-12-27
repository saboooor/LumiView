package io.github.saboooor.lumiview;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Packet entities for one block. A layout assigns each slot a fixed content type and scale. */
final class BlockHolograms {
    private static final class Slot {
        final int id;
        final UUID uuid = UUID.randomUUID();
        Location location;
        ItemStack item;
        Component text;

        Slot(int id) { this.id = id; }
    }

    final Location blockLocation;
    private final PacketHolograms.Sender sender;
    private final Slot[] slots;
    private final Set<UUID> viewers = new HashSet<>();
    private Display.Billboard billboard;

    BlockHolograms(Location blockLocation, PacketHolograms.Sender sender, int capacity) {
        this.blockLocation = blockLocation;
        this.sender = sender;
        slots = new Slot[capacity];
    }

    private int[] activeIds() {
        int[] ids = new int[slots.length];
        int size = 0;
        for (Slot slot : slots) {
            if (slot != null) ids[size++] = slot.id;
        }
        return size == ids.length ? ids : Arrays.copyOf(ids, size);
    }

    void forgetViewer(UUID id) { viewers.remove(id); }

    void destroyAll() {
        if (billboard == null) return;
        if (!viewers.isEmpty()) {
            int[] ids = activeIds();
            for (UUID id : viewers) {
                Player player = Bukkit.getPlayer(id);
                if (player != null && ids.length > 0) sender.destroy(player, ids);
            }
            viewers.clear();
        }
        Arrays.fill(slots, null);
        billboard = null;
    }

    void begin(BlockViewers nearby, Map<UUID, Player> current, Display.Billboard mode) {
        nearby.removeDeparted(viewers, current, this::activeIds);
        // Teleports and content updates cannot change a display's billboard mode.
        if (billboard != null && billboard != mode) destroyAll();
        billboard = mode;
    }

    void finish(Map<UUID, Player> current) {
        if (viewers.size() != current.size()) viewers.addAll(current.keySet());
    }

    void item(Map<UUID, Player> current, int index, ItemStack item, Location location, float scale) {
        sync(current, index, item, null, location, scale);
    }

    void text(Map<UUID, Player> current, int index, Component text, Location location, float scale) {
        sync(current, index, null, text, location, scale);
    }

    private void sync(Map<UUID, Player> current, int index, ItemStack item, Component text, Location location, float scale) {
        Slot slot = slots[index];
        if (item == null && text == null) {
            if (slot != null) {
                for (UUID id : viewers) sender.destroy(current.get(id), slot.id);
                slots[index] = null;
            }
            return;
        }

        boolean created = slot == null;
        if (created) {
            slot = new Slot(sender.nextEntityId());
            slots[index] = slot;
        }
        boolean changed = created || (item == null
                ? !text.equals(slot.text) : !PacketHolograms.sameStack(slot.item, item));
        boolean moved = !location.equals(slot.location);
        // begin() removed departures, so equal sizes mean there are no new viewers.
        if (!changed && !moved && viewers.size() == current.size()) return;
        if (moved) slot.location = location;
        if (changed) {
            slot.item = item == null ? null : item.clone();
            slot.text = text;
        }
        for (var entry : current.entrySet()) {
            Player player = entry.getValue();
            if (created || !viewers.contains(entry.getKey())) {
                if (item != null) {
                    sender.spawnItem(player, slot.id, slot.uuid, location, slot.item, scale, billboard);
                } else {
                    sender.spawnText(player, slot.id, slot.uuid, location, text,
                            BlockLabels.BACKGROUND_ARGB, 0f, scale, billboard);
                }
            } else {
                if (moved) sender.teleport(player, slot.id, location);
                if (changed) {
                    if (item != null) sender.updateItem(player, slot.id, slot.item);
                    else sender.updateText(player, slot.id, text);
                }
            }
        }
    }
}
