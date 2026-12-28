package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Dispenser;
import org.bukkit.block.Dropper;
import org.bukkit.block.Hopper;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.AnvilView;

/** Client-side live item previews and repair cost holograms for open workstation GUIs. */
final class WorkstationLabels {
    static final double RANGE = 12;
    static final int BACKGROUND_ARGB = Color.fromARGB(75, 0, 0, 0).asARGB();
    static final float COST_SCALE = .25f;
    private static final float DEFAULT_ITEM_SCALE = .22f;

    private final PacketHolograms.Sender sender;
    private final Map<StationKey, Station> stations = new HashMap<>();

    record SlotSpec(int slot, double dx, double dy, double dz, float scale, boolean flat) {
        SlotSpec(int slot, double dx, double dy) { this(slot, dx, dy, 0.0, DEFAULT_ITEM_SCALE, false); }
    }

    record OpenStation(Inventory inventory, String typeName, Component statusText, List<Player> openers) {
        boolean sameInventory(Inventory other) {
            if (inventory.equals(other)) return true;
            // Paper can create a different combined inventory for each opening of the same pair.
            return inventory instanceof DoubleChestInventory a && other instanceof DoubleChestInventory b
                    && a.getLeftSide().equals(b.getLeftSide()) && a.getRightSide().equals(b.getRightSide());
        }

        boolean visibleTo(Player viewer) {
            for (Player opener : openers) {
                if (viewer == opener || !HologramGroup.privateInventory(opener) && viewer.canSee(opener)) return true;
            }
            return false;
        }
    }

    // Ender chests and simultaneous independent menus can have several inventories at one block.
    record StationKey(Location location, UUID privateViewer) {
        static StationKey forView(Location location, String typeName, Player player) {
            // Location.toBlockLocation() retains yaw and pitch. Only the block identifies a workstation.
            var base = new Location(location.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
            return new StationKey(base, personal(typeName) ? player.getUniqueId() : null);
        }

        StationKey forPlayer(Player player) { return new StationKey(location, player.getUniqueId()); }
    }

    static boolean personal(String typeName) {
        return switch (typeName) {
            case "ENDER_CHEST", "PLAYER", "CRAFTING", "CREATIVE" -> true;
            default -> false;
        };
    }

    private static final List<SlotSpec> WORKBENCH_SLOTS = buildGrid(1, true);
    private static final List<SlotSpec> STORAGE_GRID = buildGrid(0, false);
    private static final List<SlotSpec> HOPPER_SLOTS = IntStream.range(0, 5)
            .mapToObj(i -> new SlotSpec(i, (i - 2) * .19, 1.1, 0, .17f, false)).toList();
    private static final List<SlotSpec> ANVIL_SLOTS = List.of(
            new SlotSpec(0, -.25, 1.12), new SlotSpec(1, 0.0, 1.12), new SlotSpec(2, .25, 1.12));
    private static final List<SlotSpec> ENCHANTING_SLOTS = List.of(
            new SlotSpec(0, -.14, 1.08), new SlotSpec(1, .14, 1.08));
    private static final List<SlotSpec> LOOM_SLOTS = List.of(
            new SlotSpec(0, -.27, 1.12), new SlotSpec(1, -.09, 1.12),
            new SlotSpec(2, .09, 1.12), new SlotSpec(3, .27, 1.12));
    private static final List<SlotSpec> STONECUTTER_SLOTS = List.of(
            new SlotSpec(0, -.16, .72), new SlotSpec(1, .16, .72));
    private static final List<SlotSpec> GRINDSTONE_SLOTS = List.of(
            new SlotSpec(0, -.22, 1.02), new SlotSpec(1, 0.0, 1.02), new SlotSpec(2, .22, 1.02));
    private static final List<SlotSpec> SMITHING_SLOTS = LOOM_SLOTS;
    private static final List<SlotSpec> CARTOGRAPHY_SLOTS = List.of(
            new SlotSpec(0, -.22, 1.12), new SlotSpec(1, 0.0, 1.12), new SlotSpec(2, .22, 1.12));
    private static final List<SlotSpec> CONTAINER_SLOTS = CARTOGRAPHY_SLOTS;
    private static final List<SlotSpec> BEACON_SLOTS = List.of(new SlotSpec(0, 0.0, 1.12));
    private static final List<Component> CRAFTER_COUNTS = IntStream.rangeClosed(0, 9)
            .<Component>mapToObj(count -> Component.text(count + "/9 enabled",
                    count == 0 ? NamedTextColor.RED : NamedTextColor.AQUA)).toList();
    private static final List<Component> POWERED_COUNTS = CRAFTER_COUNTS.stream()
            .map(count -> count.append(Component.text(" · Powered", NamedTextColor.GOLD))).toList();

    private static List<SlotSpec> buildGrid(int firstInputSlot, boolean includeResult) {
        List<SlotSpec> list = new ArrayList<>(includeResult ? 10 : 9);
        for (int i = 0; i < 9; i++) {
            int row = i / 3;
            int col = i % 3;
            list.add(new SlotSpec(firstInputSlot + i, (col - 1) * .22, 1.02, (row - 1) * .22, .18f, true));
        }
        if (includeResult) list.add(new SlotSpec(0, 0.0, 1.28, 0.0, .26f, false));
        return List.copyOf(list);
    }

    record SlotDisplay(int entityId, UUID uuid, ItemStack item) {
        boolean matches(ItemStack desired) {
            return PacketHolograms.sameStack(item, desired);
        }
    }

    private static final class Station {
        final StationKey key;
        final Set<UUID> viewers = new HashSet<>();
        final Map<Integer, SlotDisplay> displays = new LinkedHashMap<>();
        List<SlotSpec> layout;
        int textId;
        UUID textUuid;
        Component text;

        Station(StationKey key) { this.key = key; }

        int[] activeIds() {
            int[] buffer = new int[displays.size() + (textId != 0 ? 1 : 0)];
            int index = 0;
            for (SlotDisplay slot : displays.values()) buffer[index++] = slot.entityId();
            if (textId != 0) buffer[index] = textId;
            return buffer;
        }

        void destroyAll(PacketHolograms.Sender sender) {
            if (!viewers.isEmpty()) {
                int[] ids = activeIds();
                for (UUID viewerId : viewers) {
                    Player player = Bukkit.getPlayer(viewerId);
                    if (player != null && ids.length > 0) sender.destroy(player, ids);
                }
            }
            viewers.clear();
            displays.clear();
            textId = 0;
            textUuid = null;
            text = null;
        }
    }

    WorkstationLabels() { this(PacketHolograms.INSTANCE); }

    WorkstationLabels(PacketHolograms.Sender sender) { this.sender = sender; }

    String menuType(Inventory inventory) {
        return inventory.getType().name();
    }

    static List<SlotSpec> layoutFor(String typeName) {
        return switch (typeName) {
            case "WORKBENCH" -> WORKBENCH_SLOTS;
            case "CRAFTER", "DISPENSER", "DROPPER" -> STORAGE_GRID;
            case "HOPPER" -> HOPPER_SLOTS;
            case "ANVIL" -> ANVIL_SLOTS;
            case "ENCHANTING" -> ENCHANTING_SLOTS;
            case "LOOM" -> LOOM_SLOTS;
            case "STONECUTTER" -> STONECUTTER_SLOTS;
            case "GRINDSTONE" -> GRINDSTONE_SLOTS;
            case "SMITHING" -> SMITHING_SLOTS;
            case "CARTOGRAPHY" -> CARTOGRAPHY_SLOTS;
            case "CHEST", "ENDER_CHEST", "BARREL", "SHULKER_BOX" -> CONTAINER_SLOTS;
            case "BEACON" -> BEACON_SLOTS;
            default -> List.of();
        };
    }

    static boolean canPreviewStorage(Inventory top, String type, InventoryHolder holder) {
        if ("CHEST".equals(type) && holder instanceof Entity carrier) {
            return !(carrier instanceof Player) && carrier.isValid() && !carrier.isInvisible()
                    && InventoryVisibility.canDisplay(holder) && top.equals(holder.getInventory());
        }
        // Plugins can use hopper and dispenser menus for unrelated private interfaces.
        boolean matching = switch (type) {
            case "HOPPER" -> holder instanceof Hopper;
            case "DROPPER" -> holder instanceof Dropper;
            case "DISPENSER" -> holder instanceof Dispenser;
            default -> true;
        };
        return matching && InventoryVisibility.canDisplay(top, holder);
    }

    static Component statusText(InventoryView view) {
        if (!(view instanceof AnvilView anvil)) return null;
        int cost = anvil.getRepairCost();
        if (cost <= 0) return null;
        boolean tooExpensive = cost >= anvil.getMaximumRepairCost() && anvil.getPlayer().getGameMode() != GameMode.CREATIVE;
        int materials = anvil.getRepairItemCountCost();
        String text = RepairEstimates.levels(cost);
        if (materials > 0) text += " · " + materials + (materials == 1 ? " material" : " materials");
        if (tooExpensive) text += "\nToo expensive";
        return Component.text(text, tooExpensive ? NamedTextColor.RED : NamedTextColor.GREEN);
    }

    void refresh() {
        Map<StationKey, OpenStation> active = new HashMap<>();
        Set<Location> separate = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            InventoryView view = player.getOpenInventory();
            if (view == null) continue;
            Inventory top = view.getTopInventory();
            String typeName = menuType(top);
            if (layoutFor(typeName).isEmpty()) continue;
            Location loc = top.getLocation();
            if (!localMenu(player, loc)) continue;
            var key = StationKey.forView(loc, typeName, player);
            OpenStation open = active.get(key);
            if (open != null) {
                if (open.typeName().equals(typeName) && open.sameInventory(top)) {
                    open.openers().add(player);
                    continue;
                }
                // Distinct grids at the same table have no single public preview.
                separate.add(key.location());
                active.remove(key);
                for (Player opener : open.openers()) active.put(key.forPlayer(opener), open);
            }
            if (separate.contains(key.location())) key = key.forPlayer(player);
            List<Player> openers = new ArrayList<>(1);
            openers.add(player);
            active.put(key, new OpenStation(top, typeName, statusText(view), openers));
        }
        refresh(active);
    }

    private static boolean localMenu(Player opener, Location block) {
        // A plugin can keep a menu open across teleports or access a block remotely.
        if (block == null || block.getWorld() == null) return false;
        Location eye = opener.getEyeLocation();
        return block.getWorld() == eye.getWorld() && block.isChunkLoaded()
                && opener.isChunkSent(Chunk.getChunkKey(block))
                && eye.distanceSquared(block.toBlockLocation().add(.5, 1, .5)) <= RANGE * RANGE;
    }

    void refresh(Map<StationKey, OpenStation> active) {
        Iterator<Map.Entry<StationKey, Station>> iterator = stations.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<StationKey, Station> entry = iterator.next();
            if (!active.containsKey(entry.getKey())) {
                entry.getValue().destroyAll(sender);
                iterator.remove();
            }
        }
        if (active.isEmpty()) return;
        var nearby = new BlockViewers(RANGE, sender, HologramGroup.WORKSTATIONS);
        for (Map.Entry<StationKey, OpenStation> entry : active.entrySet()) {
            Station station = stations.computeIfAbsent(entry.getKey(), Station::new);
            update(nearby, station, entry.getValue());
        }
    }

    private void update(BlockViewers nearby, Station station, OpenStation open) {
        Location base = station.key.location();
        if (base.getWorld() == null || !base.getWorld().isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) {
            station.destroyAll(sender);
            return;
        }
        Location center = base.clone().add(.5, 1.0, .5);
        Map<UUID, Player> viewers = nearby.select(base, center, null, station.key.privateViewer());
        if (!viewers.isEmpty()) viewers.values().removeIf(viewer -> !open.visibleTo(viewer));
        Inventory inv = open.inventory();
        if (viewers.isEmpty()) {
            station.destroyAll(sender);
            return;
        }
        List<SlotSpec> specs = layoutFor(open.typeName());
        // A different menu can open at this location between refreshes. Its slot IDs
        // may be reused with different positions, scales or billboard settings.
        if (station.layout != null && !station.layout.equals(specs)) station.destroyAll(sender);
        station.layout = specs;
        // Resolve the live block once per shared menu, after grouping openers and before reading any slots.
        Component desiredText = open.statusText();
        if ("CRAFTER".equals(open.typeName())) {
            var crafter = publicCrafter(inv);
            if (crafter == null) {
                station.destroyAll(sender);
                return;
            }
            desiredText = crafterStatus(crafter);
        } else {
            var holder = inv.getHolder(false);
            // Paper also calls the inventory of a chest boat or storage minecart a CHEST.
            if ("CHEST".equals(open.typeName()) && holder instanceof Entity carrier) {
                viewers.values().removeIf(viewer -> !Sightline.tracked(viewer, carrier));
            }
            if (viewers.isEmpty() || !canPreviewStorage(inv, open.typeName(), holder)) {
                station.destroyAll(sender);
                return;
            }
        }

        int size = inv.getSize();
        if (size == 0 && desiredText == null) {
            station.destroyAll(sender);
            return;
        }

        nearby.removeDeparted(station.viewers, viewers, station::activeIds);

        // Read each visible slot once, in layout order (crafting results come last).
        ItemStack[] items = new ItemStack[specs.size()];
        boolean anyItem = false;
        for (int i = 0; i < specs.size(); i++) {
            int slot = specs.get(i).slot();
            ItemStack item = slot < size ? inv.getItem(slot) : null;
            if (item != null && !item.isEmpty()) {
                items[i] = item;
                anyItem = true;
            }
        }
        if (!anyItem && desiredText == null) {
            if (!station.viewers.isEmpty()) station.destroyAll(sender);
            return;
        }
        for (int i = 0; i < specs.size(); i++) {
            syncItem(viewers, station, specs.get(i), items[i], base);
        }
        if (desiredText != null || station.textId != 0) {
            syncText(viewers, station, desiredText, base.clone().add(.5, 1.36, .5));
        }
        station.viewers.addAll(viewers.keySet());
    }

    private void syncItem(Map<UUID, Player> viewers, Station station, SlotSpec spec,
            ItemStack desired, Location base) {
        if (desired == null) {
            SlotDisplay removed = station.displays.remove(spec.slot());
            if (removed != null) {
                for (UUID viewerId : station.viewers) sender.destroy(viewers.get(viewerId), removed.entityId());
            }
            return;
        }
        SlotDisplay slot = station.displays.get(spec.slot());
        boolean created = slot == null;
        boolean changed = created || !slot.matches(desired);
        // Departed viewers have already been removed, so equal sizes mean no arrivals.
        if (!changed && viewers.size() == station.viewers.size()) return;
        if (changed) {
            slot = created ? new SlotDisplay(sender.nextEntityId(), UUID.randomUUID(), desired.clone())
                    : new SlotDisplay(slot.entityId(), slot.uuid(), desired.clone());
            station.displays.put(spec.slot(), slot);
        }
        Location location = null;
        for (Map.Entry<UUID, Player> entry : viewers.entrySet()) {
            Player player = entry.getValue();
            if (created || !station.viewers.contains(entry.getKey())) {
                if (location == null) {
                    location = new Location(base.getWorld(), base.getX() + .5 + spec.dx(),
                            base.getY() + spec.dy(), base.getZ() + .5 + spec.dz(), 0f, spec.flat() ? -90f : 0f);
                }
                sender.spawnItem(player, slot.entityId(), slot.uuid(), location, slot.item(), spec.scale(),
                        spec.flat() ? Display.Billboard.FIXED : Display.Billboard.CENTER);
            } else if (changed) {
                sender.updateItem(player, slot.entityId(), slot.item());
            }
        }
    }

    static org.bukkit.block.Crafter publicCrafter(Inventory inventory) {
        return inventory.getHolder(false) instanceof org.bukkit.block.Crafter crafter
                && InventoryVisibility.canDisplay(inventory, crafter) ? crafter : null;
    }

    static Component crafterStatus(org.bukkit.block.Crafter crafter) {
        int enabled = 0;
        for (int slot = 0; slot < 9; slot++) {
            if (!crafter.isSlotDisabled(slot)) enabled++;
        }
        if (crafter.isTriggered()) return POWERED_COUNTS.get(enabled);
        return enabled == 9 ? null : CRAFTER_COUNTS.get(enabled);
    }

    private void syncText(Map<UUID, Player> viewers, Station station, Component desired, Location location) {
        if (desired == null) {
            if (station.textId != 0) {
                for (UUID viewerId : station.viewers) {
                    Player player = viewers.get(viewerId);
                    if (player != null) sender.destroy(player, station.textId);
                }
                station.textId = 0;
                station.textUuid = null;
                station.text = null;
            }
            return;
        }
        if (station.textId == 0) {
            station.textId = sender.nextEntityId();
            station.textUuid = UUID.randomUUID();
            station.text = desired;
            for (Player player : viewers.values()) {
                sender.spawnText(player, station.textId, station.textUuid, location, desired,
                        BACKGROUND_ARGB, 0f, COST_SCALE, Display.Billboard.CENTER);
            }
            return;
        }
        boolean changed = !Objects.equals(station.text, desired);
        if (!changed && viewers.size() == station.viewers.size()) return;
        if (changed) station.text = desired;
        for (Map.Entry<UUID, Player> entry : viewers.entrySet()) {
            Player player = entry.getValue();
            if (!station.viewers.contains(entry.getKey())) {
                sender.spawnText(player, station.textId, station.textUuid, location, desired,
                        BACKGROUND_ARGB, 0f, COST_SCALE, Display.Billboard.CENTER);
            } else if (changed) {
                sender.updateText(player, station.textId, desired);
            }
        }
    }

    void forgetViewer(UUID id) {
        stations.values().forEach(display -> display.viewers.remove(id));
    }

    void disable() {
        stations.values().forEach(station -> station.destroyAll(sender));
        stations.clear();
    }
}
