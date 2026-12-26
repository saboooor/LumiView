package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Instrument;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Note;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.NotePlayEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Transient client-side holograms and item in/out animations for block and workstation activity. */
final class ActivityLabels implements Listener {
    static final double RANGE = 12;
    static final int BACKGROUND_ARGB = Color.fromARGB(75, 0, 0, 0).asARGB();
    static final float TEXT_SCALE = .26f;
    static final float ITEM_SCALE = .24f;
    static final float ANIMATION_SCALE = .26f;
    static final int ANIMATION_TICKS = 6;

    private final boolean inventoryAnimationsDisabled;
    private final boolean transferLabelsDisabled;
    private final LumiViewPlugin plugin;
    private final PacketHolograms.Sender sender;
    private final Map<Location, Transient> active = new HashMap<>();
    private final List<Transient> animations = new ArrayList<>();
    private final Map<UUID, Transient> inspections = new HashMap<>();
    private static final int TRANSFER_COOLDOWN_TICKS = 10;
    private final LinkedHashMap<Location, Long> transferCooldowns = new LinkedHashMap<>();
    private long tick;

    private static final class Transient {
        final Set<UUID> viewers = new HashSet<>();
        int entityId;
        long expiresAt;

        Transient(int entityId, long expiresAt) {
            this.entityId = entityId;
            this.expiresAt = expiresAt;
        }

        void destroy(PacketHolograms.Sender sender) {
            if (entityId != 0) {
                for (UUID id : viewers) {
                    Player player = Bukkit.getPlayer(id);
                    if (player != null) sender.destroy(player, entityId);
                }
            }
            viewers.clear();
            entityId = 0;
        }
    }

    ActivityLabels(LumiViewPlugin plugin) { this(plugin, PacketHolograms.INSTANCE); }

    ActivityLabels(LumiViewPlugin plugin, PacketHolograms.Sender sender) {
        inventoryAnimationsDisabled = plugin != null && !plugin.getConfig().getBoolean("inventory-animations", true);
        transferLabelsDisabled = plugin != null && !plugin.getConfig().getBoolean("transfer-labels", true);
        this.plugin = plugin;
        this.sender = sender;
    }

    static Component noteText(Instrument instrument, Note note) {
        return noteText(instrument.name(), note);
    }

    static Component noteText(String instrumentName, Note note) {
        String tone = note.getTone().name() + (note.isSharped() ? "#" : "");
        String inst = switch (instrumentName) {
            case "PIANO" -> "Harp";
            case "BASS_DRUM" -> "Bass Drum";
            case "SNARE_DRUM" -> "Snare";
            case "STICKS" -> "Hat";
            case "BASS_GUITAR" -> "Bass";
            case "FLUTE" -> "Flute";
            case "BELL" -> "Bell";
            case "GUITAR" -> "Guitar";
            case "CHIME" -> "Chime";
            case "XYLOPHONE" -> "Xylophone";
            case "IRON_XYLOPHONE" -> "Iron Xylophone";
            case "COW_BELL" -> "Cow Bell";
            case "DIDGERIDOO" -> "Didgeridoo";
            case "BIT" -> "Bit";
            case "BANJO" -> "Banjo";
            case "PLING" -> "Pling";
            default -> "Note";
        };
        return Component.text("♪ " + tone + " · " + inst, NamedTextColor.LIGHT_PURPLE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFarmInspect(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.hasItem()) return;
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (block == null || !player.isSneaking() || !PacketHolograms.isVisible(player)
                || !player.getInventory().getItemInOffHand().isEmpty()
                || !player.isChunkSent(Chunk.getChunkKey(block.getX() >> 4, block.getZ() >> 4))) return;
        Component text = farmText(block);
        if (text == null) return;
        UUID id = player.getUniqueId();
        Transient hint = new Transient(sender.nextEntityId(), tick + 40);
        hint.viewers.add(id);
        Transient previous = inspections.put(id, hint);
        if (previous != null) previous.destroy(sender);
        sender.spawnText(player, hint.entityId, UUID.randomUUID(), block.getLocation().add(.5, 1.1, .5),
                text, BACKGROUND_ARGB, 0f, TEXT_SCALE, Display.Billboard.CENTER);
    }

    static Component farmText(Block block) {
        return switch (block.getType()) {
            case FARMLAND -> moisture(block);
            case WHEAT, CARROTS, POTATOES, BEETROOTS, MELON_STEM, PUMPKIN_STEM, NETHER_WART, COCOA -> {
                if (!(block.getBlockData() instanceof org.bukkit.block.data.Ageable crop)) yield null;
                int age = crop.getAge(), maximum = crop.getMaximumAge();
                Component growth = age == maximum
                        ? Component.text("Fully grown", NamedTextColor.GREEN)
                        : Component.text("Growth " + age + "/" + maximum, NamedTextColor.GOLD);
                if (block.getType() == Material.COCOA || block.getType() == Material.NETHER_WART
                        || block.getY() <= block.getWorld().getMinHeight()) yield growth;
                Component soil = moisture(block.getRelative(BlockFace.DOWN));
                yield soil == null ? growth : growth.append(Component.text(" · ", NamedTextColor.GRAY)).append(soil);
            }
            default -> null;
        };
    }

    private static Component moisture(Block block) {
        if (!(block.getBlockData() instanceof Farmland soil)) return null;
        int level = soil.getMoisture();
        return Component.text("Moisture " + level + "/" + soil.getMaximumMoisture(),
                level == 0 ? NamedTextColor.RED : NamedTextColor.AQUA);
    }

    static Component composterText(int level, int maxLevel) {
        return level >= maxLevel
                ? Component.text("Compost Ready ✓", NamedTextColor.GREEN)
                : Component.text("Compost " + level + "/" + maxLevel, NamedTextColor.GOLD);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNote(NotePlayEvent event) {
        Block block = event.getBlock();
        Location loc = block.getLocation().add(.5, 1.25, .5);
        showText(block.getLocation().toBlockLocation(), loc, noteText(event.getInstrument(), event.getNote()), 30);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onComposterInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null
                || event.getClickedBlock().getType() != Material.COMPOSTER || plugin == null) return;
        Block block = event.getClickedBlock();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (block.getBlockData() instanceof Levelled levelled && levelled.getLevel() > 0) {
                showText(block.getLocation().toBlockLocation(),
                        block.getLocation().add(.5, 1.15, .5),
                        composterText(levelled.getLevel(), levelled.getMaximumLevel()), 40);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        Block block = event.getBlock();
        ItemStack item = event.getItem();
        if (item.isEmpty()) return;
        Location spawnLoc = block.getLocation().add(.5, .5, .5);
        if (block.getBlockData() instanceof Directional dir) {
            BlockFace facing = dir.getFacing();
            spawnLoc.add(facing.getModX() * .58, facing.getModY() * .58, facing.getModZ() * .58);
        }
        showItem(block.getLocation().toBlockLocation(), spawnLoc, item, ITEM_SCALE, 16);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent event) {
        if (transferLabelsDisabled) return;
        ItemStack item = event.getItem();
        if (item.isEmpty()) return;
        Location dest = event.getDestination().getLocation();
        if (dest == null || dest.getWorld() == null) return;
        Location key = dest.toBlockLocation();
        if (transferCooldowns.putIfAbsent(key, tick + TRANSFER_COOLDOWN_TICKS) != null) return;
        showItem(key, key.clone().add(.5, 1.12, .5), item, ITEM_SCALE, 14);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (inventoryAnimationsDisabled || !(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        Location loc = top.getLocation();
        if (loc == null || loc.getWorld() == null) return;
        Location blockCenter = loc.toBlockLocation().add(.5, 1.0, .5);
        Location playerHand = player.getLocation().add(0, 1.1, 0);
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) return;

        boolean inTop = clicked.equals(top);
        InventoryAction action = event.getAction();
        if (action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            transfer(loc, inTop ? blockCenter : playerHand, inTop ? playerHand : blockCenter, event.getCurrentItem());
        } else if (inTop) {
            switch (action) {
                case PICKUP_ALL, PICKUP_SOME, PICKUP_HALF, PICKUP_ONE ->
                        transfer(loc, blockCenter, playerHand, event.getCurrentItem());
                case PLACE_ALL, PLACE_SOME, PLACE_ONE ->
                        transfer(loc, playerHand, blockCenter, event.getCursor());
                case SWAP_WITH_CURSOR -> {
                    transfer(loc, blockCenter, playerHand, event.getCurrentItem());
                    transfer(loc, playerHand, blockCenter, event.getCursor());
                }
                default -> { } // No definite transfer between this slot and the player.
            }
        }
    }

    private void transfer(Location loc, Location from, Location to, ItemStack item) {
        if (item != null && !item.isEmpty()) {
            animateItem(loc.toBlockLocation(), from, to, item, ANIMATION_SCALE, ANIMATION_TICKS);
        }
    }

    void animateItem(Location key, Location from, Location to, ItemStack item, float scale, int interpolationTicks) {
        if (key.getWorld() == null || !key.getWorld().isChunkLoaded(key.getBlockX() >> 4, key.getBlockZ() >> 4)) return;
        ItemStack snapshot = item.clone();
        int entityId = sender.nextEntityId();
        UUID uuid = UUID.randomUUID();
        Transient entry = new Transient(entityId, tick + interpolationTicks + 2);
        long chunkKey = Chunk.getChunkKey(key.getBlockX() >> 4, key.getBlockZ() >> 4);
        Location center = key.clone().add(.5, 1.0, .5);
        for (Player player : key.getWorld().getPlayers()) {
            if (PacketHolograms.isVisible(player) && player.isChunkSent(chunkKey)
                    && player.getEyeLocation().distanceSquared(center) <= RANGE * RANGE) {
                entry.viewers.add(player.getUniqueId());
                sender.animateItem(player, entityId, uuid, from, to, snapshot, scale, interpolationTicks);
            }
        }
        if (!entry.viewers.isEmpty()) animations.add(entry);
    }

    void showText(Location key, Location location, Component text, int durationTicks) {
        if (location.getWorld() == null) return;
        replace(key, durationTicks, (player, entityId, uuid) ->
                sender.spawnText(player, entityId, uuid, location, text, BACKGROUND_ARGB, 0f, TEXT_SCALE, Display.Billboard.CENTER));
    }

    void showItem(Location key, Location location, ItemStack item, float scale, int durationTicks) {
        if (location.getWorld() == null) return;
        ItemStack snapshot = item.clone();
        replace(key, durationTicks, (player, entityId, uuid) ->
                sender.spawnItem(player, entityId, uuid, location, snapshot, scale, Display.Billboard.CENTER));
    }

    @FunctionalInterface
    private interface Spawner {
        void spawn(Player player, int entityId, UUID uuid);
    }

    private void replace(Location key, int durationTicks, Spawner spawner) {
        Transient existing = active.remove(key);
        if (existing != null) existing.destroy(sender);
        if (!key.getWorld().isChunkLoaded(key.getBlockX() >> 4, key.getBlockZ() >> 4)) return;
        int entityId = sender.nextEntityId();
        UUID uuid = UUID.randomUUID();
        Transient entry = new Transient(entityId, tick + durationTicks);
        long chunkKey = Chunk.getChunkKey(key.getBlockX() >> 4, key.getBlockZ() >> 4);
        for (Player player : key.getWorld().getPlayers()) {
            if (PacketHolograms.isVisible(player) && player.isChunkSent(chunkKey)
                    && player.getEyeLocation().distanceSquared(key.clone().add(.5, 1.0, .5)) <= RANGE * RANGE) {
                entry.viewers.add(player.getUniqueId());
                spawner.spawn(player, entityId, uuid);
            }
        }
        if (!entry.viewers.isEmpty()) active.put(key, entry);
    }

    void refresh() {
        tick += 2;
        // Fixed durations keep expiry in insertion order. Suppressed transfers never extend it.
        while (!transferCooldowns.isEmpty() && transferCooldowns.firstEntry().getValue() <= tick) {
            transferCooldowns.pollFirstEntry();
        }
        tickList(active.values().iterator());
        tickList(animations.iterator());
        tickList(inspections.values().iterator());
    }

    private void tickList(Iterator<Transient> iterator) {
        while (iterator.hasNext()) {
            Transient entry = iterator.next();
            if (tick >= entry.expiresAt) {
                entry.destroy(sender);
                iterator.remove();
            } else {
                Iterator<UUID> viewerIter = entry.viewers.iterator();
                while (viewerIter.hasNext()) {
                    Player player = Bukkit.getPlayer(viewerIter.next());
                    if (player == null || !PacketHolograms.isVisible(player)) {
                        if (player != null) sender.destroy(player, entry.entityId);
                        viewerIter.remove();
                    }
                }
            }
        }
    }

    void disable() {
        active.values().forEach(entry -> entry.destroy(sender));
        active.clear();
        animations.forEach(entry -> entry.destroy(sender));
        animations.clear();
        inspections.values().forEach(entry -> entry.destroy(sender));
        inspections.clear();
        transferCooldowns.clear();
    }
}
