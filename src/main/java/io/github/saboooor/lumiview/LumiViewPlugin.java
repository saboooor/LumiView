package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.loot.Lootable;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Furnace;
import org.bukkit.block.Shelf;
import org.bukkit.block.data.type.Chest.Type;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Shelf items exist only in outgoing block-entity packets, never in world storage. */
public final class LumiViewPlugin extends JavaPlugin implements Listener {
    private static final List<String> VISIBILITY_ACTIONS = List.of("toggle", "show", "hide", "status");
    private static final NamespacedKey HIDDEN = NamespacedKey.fromString("lumiview:hidden_holograms");
    private final Set<Location> shelves = new HashSet<>();
    private PlacedItems placedItems;
    private HoverLabels hoverLabels;
    private DroppedItemLabels droppedItemLabels;
    private FurnaceLabels furnaceLabels;
    private BrewingStandLabels brewingStandLabels;
    private WorkstationLabels workstationLabels;
    private AnimalLabels animalLabels;
    private TileDisplayLabels tileDisplayLabels;
    private ActivityLabels activityLabels;
    private boolean shelvesEnabled = true;
    private boolean shelfStockCounts;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        var config = getConfig();
        shelvesEnabled = config.getBoolean("shelves", true);
        shelfStockCounts = config.getBoolean("shelf-stock-counts", false);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getOnlinePlayers().forEach(this::restoreVisibility);
        if (config.getBoolean("placed-items", true)) {
            placedItems = new PlacedItems(this, new PlacedItems.Categories(config));
            Bukkit.getPluginManager().registerEvents(placedItems, this);
            placedItems.enable();
        }
        if (config.getBoolean("hover-labels", true)) {
            hoverLabels = new HoverLabels(this, placedItems);
            Bukkit.getPluginManager().registerEvents(hoverLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, hoverLabels::refresh, 2L, 2L);
        }
        if (config.getBoolean("dropped-items", true)) {
            droppedItemLabels = new DroppedItemLabels(config.getInt("dropped-item-timer-window-seconds", -1));
            Bukkit.getPluginManager().registerEvents(droppedItemLabels, this);
            droppedItemLabels.enable();
            Bukkit.getScheduler().runTaskTimer(this, droppedItemLabels::refresh, 2L, 2L);
        }
        if (config.getBoolean("furnaces", true)) {
            furnaceLabels = new FurnaceLabels();
            Bukkit.getPluginManager().registerEvents(furnaceLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, furnaceLabels::refresh, 4L, 4L);
        }
        if (config.getBoolean("brewing-stands", true)) {
            brewingStandLabels = new BrewingStandLabels();
            Bukkit.getPluginManager().registerEvents(brewingStandLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, brewingStandLabels::refresh, 4L, 4L);
        }
        if (config.getBoolean("workstations", true)) {
            workstationLabels = new WorkstationLabels();
            Bukkit.getScheduler().runTaskTimer(this, () -> workstationLabels.refresh(), 2L, 2L);
        }
        if (config.getBoolean("world-displays", true)) {
            if (config.getBoolean("animal-inspection", true)) {
                animalLabels = new AnimalLabels(PacketHolograms.INSTANCE);
                Bukkit.getPluginManager().registerEvents(animalLabels, this);
                Bukkit.getScheduler().runTaskTimer(this, animalLabels::refresh, 2L, 2L);
            }
            tileDisplayLabels = new TileDisplayLabels();
            Bukkit.getPluginManager().registerEvents(tileDisplayLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, tileDisplayLabels::refresh, 10L, 10L);
            activityLabels = new ActivityLabels(this);
            if (config.getBoolean("pot-fill-hints", true)) {
                Bukkit.getPluginManager().registerEvents(new PotDeposits(this, activityLabels), this);
            }
            Bukkit.getPluginManager().registerEvents(activityLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, activityLabels::refresh, 2L, 2L);
            if (config.getBoolean("redstone-labels", true)) {
                Bukkit.getPluginManager().registerEvents(new RedstoneLabels(this, activityLabels), this);
            }
        }
        if (tracksBlockEntities()) {
            Bukkit.getWorlds().forEach(world -> {
                for (Chunk chunk : world.getLoadedChunks()) scan(chunk);
            });
        }
        if (shelvesEnabled) {
            Bukkit.getScheduler().runTaskTimer(this, () -> sendShelves(shelves, true), 1L, 10L);
        }
    }

    @Override
    public void onDisable() {
        if (activityLabels != null) activityLabels.disable();
        if (tileDisplayLabels != null) tileDisplayLabels.disable();
        if (animalLabels != null) animalLabels.disable();
        if (workstationLabels != null) workstationLabels.disable();
        if (brewingStandLabels != null) brewingStandLabels.disable();
        if (furnaceLabels != null) furnaceLabels.disable();
        if (droppedItemLabels != null) droppedItemLabels.disable();
        if (hoverLabels != null) hoverLabels.disable();
        if (placedItems != null) placedItems.disable();
        PacketHolograms.clearHidden();
        // Restore real shelf inventories on clients when disabling or reloading.
        sendShelves(shelves, false);
        shelves.clear();
    }

    private void restoreVisibility(Player player) {
        boolean hidden = player.getPersistentDataContainer().has(HIDDEN, PersistentDataType.BYTE);
        PacketHolograms.setHidden(player, hidden);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        restoreVisibility(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        forgetDisplays(event.getPlayer());
        PacketHolograms.setHidden(event.getPlayer(), false);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        forgetDisplays(event.getPlayer());
    }

    // The client discards its entities even if this UUID is back before the next refresh.
    private void forgetDisplays(Player player) {
        var id = player.getUniqueId();
        if (droppedItemLabels != null) droppedItemLabels.forgetViewer(id);
        if (furnaceLabels != null) furnaceLabels.forgetViewer(id);
        if (brewingStandLabels != null) brewingStandLabels.forgetViewer(id);
        if (workstationLabels != null) workstationLabels.forgetViewer(id);
        if (tileDisplayLabels != null) tileDisplayLabels.forgetViewer(id);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("lumiview")) return false;
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can manage personal holograms.", NamedTextColor.RED));
            return true;
        }
        String action = args.length == 1 ? args[0] : "";
        boolean wasHidden = !PacketHolograms.isVisible(player);
        boolean hidden;
        if (action.equalsIgnoreCase("toggle")) hidden = !wasHidden;
        else if (action.equalsIgnoreCase("show")) hidden = false;
        else if (action.equalsIgnoreCase("hide")) hidden = true;
        else if (action.equalsIgnoreCase("status")) hidden = wasHidden;
        else {
            sender.sendMessage(Component.text("Use /" + label + " <" + String.join("|", VISIBILITY_ACTIONS) + ">",
                    NamedTextColor.GRAY));
            return true;
        }
        if (hidden != wasHidden) {
            if (hidden) player.getPersistentDataContainer().set(HIDDEN, PersistentDataType.BYTE, (byte) 1);
            else player.getPersistentDataContainer().remove(HIDDEN);
            PacketHolograms.setHidden(player, hidden);
        }
        player.sendMessage(Component.text(hidden ? "LumiView holograms hidden." : "LumiView holograms shown.",
                hidden ? NamedTextColor.GRAY : NamedTextColor.GREEN));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("lumiview") || args.length != 1) return List.of();
        String prefix = args[0];
        return VISIBILITY_ACTIONS.stream()
                .filter(action -> action.regionMatches(true, 0, prefix, 0, prefix.length())).toList();
    }

    private boolean tracksBlockEntities() {
        return shelvesEnabled || furnaceLabels != null || brewingStandLabels != null || tileDisplayLabels != null;
    }

    private void scan(Chunk chunk) {
        if (!tracksBlockEntities()) return;
        // Discovery only needs types and locations. Refresh reads current state later.
        for (BlockState state : chunk.getTileEntities(false)) track(state);
    }

    private void track(BlockState state) {
        if (shelvesEnabled && state instanceof Shelf) shelves.add(state.getLocation());
        else if (furnaceLabels != null && state instanceof Furnace) furnaceLabels.track(state.getLocation());
        else if (brewingStandLabels != null && state instanceof BrewingStand) brewingStandLabels.track(state.getLocation());
        else if (tileDisplayLabels != null && TileDisplayLabels.isSupported(state)) tileDisplayLabels.track(state.getLocation());
    }

    @EventHandler
    public void onLoad(ChunkLoadEvent event) { scan(event.getChunk()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        shelves.removeIf(loc -> loc.getWorld().equals(chunk.getWorld())
                && loc.getBlockX() >> 4 == chunk.getX() && loc.getBlockZ() >> 4 == chunk.getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldUnload(WorldUnloadEvent event) {
        shelves.removeIf(loc -> loc.getWorld().equals(event.getWorld()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (tracksBlockEntities()) track(event.getBlockPlaced().getState(false));
    }

    static Container containerBehind(Shelf shelf) {
        if (!(shelf.getBlockData() instanceof org.bukkit.block.data.type.Shelf data)) return null;
        Block behind = shelf.getBlock().getRelative(data.getFacing().getOppositeFace());
        // Do not load adjacent chunks just to show a preview.
        if (!behind.getWorld().isChunkLoaded(behind.getX() >> 4, behind.getZ() >> 4)) return null;
        if (!(behind.getState() instanceof Container container) || container instanceof Shelf) return null;
        // Chests retain their front-facing rule; other containers can have a shelf on any side.
        if (container instanceof Chest chest
                && (!(chest.getBlockData() instanceof org.bukkit.block.data.type.Chest chestData)
                || chestData.getFacing() != data.getFacing())) return null;
        return container;
    }

    private boolean empty(Shelf shelf) { return shelf.getInventory().isEmpty(); }

    private record ShelfChunk(World world, int x, int z) {
        List<Player> viewers() {
            long key = Chunk.getChunkKey(x, z);
            return world.getPlayersSeeingChunk(x, z).stream().filter(player -> player.isChunkSent(key)).toList();
        }
    }

    void sendShelves(Set<Location> locations, boolean includePreviews) {
        Map<ShelfChunk, List<Player>> audiences = new HashMap<>();
        Iterator<Location> iterator = locations.iterator();
        while (iterator.hasNext()) {
            Location location = iterator.next();
            if (!location.isWorldLoaded() || !location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) {
                iterator.remove();
                continue;
            }
            ShelfChunk chunk = new ShelfChunk(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
            List<Player> viewers = audiences.computeIfAbsent(chunk, ShelfChunk::viewers);
            Block block = location.getBlock();
            if (viewers.isEmpty()) {
                // Still prune replaced shelves in permanently loaded chunks.
                if (!(block.getBlockData() instanceof org.bukkit.block.data.type.Shelf)) iterator.remove();
                continue;
            }
            if (!(block.getState() instanceof Shelf shelf)) {
                iterator.remove();
                continue;
            }
            if (includePreviews && empty(shelf)) {
                ItemStack[] items = shelfItems(shelf);
                if (items.length > 0) {
                    var snapshot = shelf.getSnapshotInventory();
                    for (int slot = 0; slot < items.length; slot++) snapshot.setItem(slot, items[slot]);
                }
            }
            // Sending the actual snapshot also clears a previous preview after unlinking.
            for (Player viewer : viewers) viewer.sendBlockUpdate(location, shelf);
        }
    }

    ItemStack[] shelfItems(Shelf shelf) {
        if (!empty(shelf)) return shelf.getInventory().getContents();
        PreviewSource source = previewSource(shelf);
        return source == null ? new ItemStack[0]
                : PreviewItems.select(source.contents(), source.offset()).toArray(ItemStack[]::new);
    }

    PreviewItems.Stock shelfStock(Shelf shelf, int slot) {
        if (slot < 0 || slot >= 3) return null;
        if (!empty(shelf)) {
            ItemStack item = shelf.getInventory().getItem(slot);
            return item == null || item.isEmpty() ? null : new PreviewItems.Stock(item, 0);
        }
        PreviewSource source = previewSource(shelf);
        return source == null ? null : PreviewItems.stock(source.contents(), source.offset() + slot, shelfStockCounts);
    }

    private record PreviewSource(Inventory contents, int offset) {}

    private PreviewSource previewSource(Shelf shelf) {
        if (!shelvesEnabled) return null;
        Container container = containerBehind(shelf);
        if (container == null || !safeToPreview(container)) return null;
        return new PreviewSource(container.getInventory(),
                container instanceof Chest chest ? previewOffset(chest) : 0);
    }

    private int previewOffset(Chest chest) {
        if (!(chest.getInventory().getHolder() instanceof DoubleChest pair)
                || !(pair.getLeftSide() instanceof Chest left)
                || !(pair.getRightSide() instanceof Chest right)) return 0;
        boolean isLeft = chest.getLocation().equals(left.getLocation());
        Chest partner = isLeft ? right : left;
        var data = (org.bukkit.block.data.type.Chest) partner.getBlockData();
        Block partnerBlock = partner.getBlock().getRelative(data.getFacing());
        if (!partnerBlock.getWorld().isChunkLoaded(partnerBlock.getX() >> 4, partnerBlock.getZ() >> 4)
                || !(partnerBlock.getState() instanceof Shelf partnerShelf)
                || !empty(partnerShelf)) return 0;
        Container partnerBehind = containerBehind(partnerShelf);
        if (partnerBehind == null || !partnerBehind.getLocation().equals(partner.getLocation())) return 0;
        // Bukkit's double-chest half order is stable, regardless of which shelf refreshes first.
        return isLeft ? 0 : 3;
    }

    static boolean safeToPreview(Container container) {
        if (container.isLocked() || container instanceof Lootable lootable && lootable.getLootTable() != null) return false;
        if (!(container instanceof Chest chest)) return true;
        if (!(chest.getBlockData() instanceof org.bukkit.block.data.type.Chest data)) return false;
        if (data.getType() == Type.SINGLE) return true;
        DoubleChest pair = loadedPair(chest, data);
        return pair != null && pair.getLeftSide() instanceof Chest left && pair.getRightSide() instanceof Chest right
                && !left.isLocked() && !right.isLocked()
                && left.getLootTable() == null && right.getLootTable() == null;
    }

    private static DoubleChest loadedPair(Chest chest, org.bukkit.block.data.type.Chest data) {
        // Left and right are relative to the chest. A left half connects clockwise from its facing.
        int side = data.getType() == Type.LEFT ? 1 : -1;
        int x = chest.getX() - side * data.getFacing().getModZ();
        int z = chest.getZ() + side * data.getFacing().getModX();
        if (!chest.getWorld().isChunkLoaded(x >> 4, z >> 4)) return null;
        return chest.getInventory().getHolder() instanceof DoubleChest pair ? pair : null;
    }

    static boolean blocked(Container container) {
        if (!(container instanceof Chest chest)) {
            if (container instanceof org.bukkit.block.ShulkerBox box
                    && box.getBlockData() instanceof org.bukkit.block.data.Directional data) {
                Block front = box.getBlock().getRelative(data.getFacing());
                return !front.getWorld().isChunkLoaded(front.getX() >> 4, front.getZ() >> 4)
                        || !front.getCollisionShape().getBoundingBoxes().isEmpty();
            }
            return false;
        }
        if (!(chest.getBlockData() instanceof org.bukkit.block.data.type.Chest data)) return true;
        if (data.getType() == Type.SINGLE) return chest.isBlocked();
        DoubleChest pair = loadedPair(chest, data);
        return pair == null || !(pair.getLeftSide() instanceof Chest left) || !(pair.getRightSide() instanceof Chest right)
                || left.isBlocked() || right.isBlocked();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!shelvesEnabled || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null
                || !(event.getClickedBlock().getState() instanceof Shelf shelf)) return;
        Container container = containerBehind(shelf);
        if (container == null || !empty(shelf)) return;
        if (placedItems != null && placedItems.handlesPlacement(event)) return;
        boolean denied = event.useInteractedBlock() == Event.Result.DENY;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        if (denied || event.getHand() != EquipmentSlot.HAND) return;

        // Give protection plugins the linked container interaction to authorize before opening.
        Player player = event.getPlayer();
        double x = player.getX(), y = player.getY(), z = player.getZ();
        PlayerInteractEvent containerEvent = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                event.getItem(), container.getBlock(), event.getBlockFace(), EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(containerEvent);
        if (containerEvent.useInteractedBlock() == Event.Result.DENY) return;

        // A listener can move the player within this world or change either block.
        Block clicked = event.getClickedBlock();
        if (!player.isOnline() || player.isDead() || !clicked.getWorld().equals(player.getWorld())
                || player.getX() != x || player.getY() != y || player.getZ() != z
                || !clicked.getWorld().isChunkLoaded(clicked.getX() >> 4, clicked.getZ() >> 4)
                || !(clicked.getState() instanceof Shelf currentShelf) || !empty(currentShelf)) return;
        Container current = containerBehind(currentShelf);
        if (current == null || container.getType() != current.getType()
                || !container.getBlock().equals(current.getBlock())
                || !safeToPreview(current) || blocked(current)) return;
        player.openInventory(current.getInventory());
    }
}
