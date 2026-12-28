package io.github.saboooor.lumiview;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

/** Saved items are authoritative; tagged display and hitbox entities are disposable models. */
final class PlacedItems implements Listener {
    private static final int VALIDATION_PERIOD = 10;
    private static final int RETRY_DELAY = 10 * 20;

    record Position(UUID world, int x, int y, int z) {
        static Position at(Block block) {
            return new Position(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
        static Position read(ConfigurationSection section) {
            // Typed getters alone silently coerce malformed coordinates to zero or truncate them.
            if (!section.isString("world") || !section.isInt("x") || !section.isInt("y") || !section.isInt("z")) {
                throw new IllegalArgumentException("Missing or invalid placed item position: " + section.getName());
            }
            UUID world = UUID.fromString(section.getString("world"));
            if (!world.toString().equalsIgnoreCase(section.getString("world"))) {
                throw new IllegalArgumentException("Invalid placed item world: " + section.getName());
            }
            return new Position(world, section.getInt("x"), section.getInt("y"), section.getInt("z"));
        }

        Location location() {
            var loadedWorld = Bukkit.getWorld(world);
            return loadedWorld == null ? null : new Location(loadedWorld, x, y, z);
        }
    }

    record Categories(boolean books, boolean bottles, boolean foods, boolean treasures, boolean tools, boolean samples,
                      boolean plants, boolean discs, boolean lanterns, boolean artifacts, boolean dyes, boolean arrows) {
        Categories(ConfigurationSection config) {
            this(config.getBoolean("place-books", true), config.getBoolean("place-bottles", true),
                    config.getBoolean("place-foods", true), config.getBoolean("place-treasures", true),
                    config.getBoolean("place-tools", true), config.getBoolean("place-samples", true),
                    config.getBoolean("place-plants", true), config.getBoolean("place-discs", true),
                    config.getBoolean("place-lanterns", true), config.getBoolean("place-artifacts", true),
                    config.getBoolean("place-dyes", true), config.getBoolean("place-arrows", true));
        }

        boolean allows(ItemStack item) {
            if (BookModel.isBook(item)) return books;
            if (TreasureModel.isTreasure(item)) return treasures;
            if (ToolModel.isTool(item)) return tools;
            if (SampleModel.isSample(item)) return samples;
            if (PlantModel.isPlant(item)) return plants;
            if (LanternModel.isLantern(item)) return lanterns;
            if (FlatItemModel.isDisc(item)) return discs;
            if (FlatItemModel.isArtifact(item)) return artifacts;
            if (FlatItemModel.isDye(item)) return dyes;
            if (FlatItemModel.isArrow(item)) return arrows;
            return isBottle(item) ? bottles : foods && FlatItemModel.isFood(item);
        }
    }

    private final LumiViewPlugin plugin;
    private final Categories categories;
    private final boolean compactModels;
    private final boolean repeatDisplays;
    private final boolean bundleDisplays;
    private final File file;
    private final NamespacedKey modelKey;
    private final PlacementIndex placements = new PlacementIndex();
    private final PlacementWriter writer = new PlacementWriter();
    private final Map<Position, Model> models = new HashMap<>();
    private final Map<Position, Long> retryModelsAt = new HashMap<>();
    private final Map<Position, Long> retryDropsAt = new HashMap<>();
    // Reserve both ends of a move, or the recovery space for undelivered items, across callbacks.
    private final Set<Position> reserved = new HashSet<>();
    private long validationTick;
    private long retrySaveAt;
    private record Hit(Position position, int index) {}
    private record Selection(UUID box, Hit hit, Material modifier, long expiresAt) {}
    private record LinkedPiece(Hit hit, BooleanSupplier visible) {}

    private final Map<UUID, Hit> hitboxes = new HashMap<>();
    private final Map<UUID, Selection> selections = new HashMap<>();

    PlacedItems(LumiViewPlugin plugin) {
        this(plugin, new YamlConfiguration());
    }

    PlacedItems(LumiViewPlugin plugin, ConfigurationSection config) {
        this.plugin = plugin;
        categories = new Categories(config);
        compactModels = config.getBoolean("compact-models", false);
        repeatDisplays = config.getBoolean("repeat-displays", true);
        bundleDisplays = config.getBoolean("bundle-displays", true);
        file = new File(plugin.getDataFolder(), "potions.yml");
        modelKey = new NamespacedKey(plugin, "potion_model");
    }

    void enable() {
        load();
        Bukkit.getWorlds().forEach(world -> {
            for (Chunk chunk : world.getLoadedChunks()) {
                // Reading entities before they are ready can force a synchronous entity load.
                if (chunk.isEntitiesLoaded()) reconcile(chunk, Arrays.asList(chunk.getEntities()));
            }
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::validate, VALIDATION_PERIOD, VALIDATION_PERIOD);
    }

    void disable() {
        selections.clear();
        if (retrySaveAt != 0) persist();
        for (Position position : List.copyOf(models.keySet())) removeModel(position);
        retryModelsAt.clear();
    }

    static boolean isBottle(ItemStack item) {
        return item != null && item.getAmount() > 0 && switch (item.getType()) {
            case POTION, SPLASH_POTION, LINGERING_POTION, DRAGON_BREATH, HONEY_BOTTLE,
                    EXPERIENCE_BOTTLE, OMINOUS_BOTTLE, GLASS_BOTTLE -> true;
            default -> false;
        };
    }

    static boolean isPlacement(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() == null) return false;
        ItemStack item = event.getItem();
        if (!BookModel.isBook(item)) {
            if (!event.getPlayer().isSneaking()) return false;
            if (isBottle(item) || FlatItemModel.isFood(item)) return true;
            if (!TreasureModel.isTreasure(item)
                    && !hasPlacementTool(event.getPlayer(), event.getHand(), placementTool(item))) return false;
        }
        Block clicked = event.getClickedBlock();
        if (clicked != null && clicked.getType() == Material.JUKEBOX && FlatItemModel.isDisc(item)) return false;
        return event.getBlockFace() == BlockFace.UP && clicked != null && supportsModel(clicked);
    }

    private static Material placementTool(ItemStack item) {
        if (ToolModel.isTool(item) || SampleModel.isSample(item) || FlatItemModel.isDisc(item)
                || FlatItemModel.isArtifact(item) || FlatItemModel.isDye(item) || FlatItemModel.isArrow(item)
                || LanternModel.isLantern(item)) return Material.STICK;
        return PlantModel.isPlant(item) ? Material.FLOWER_POT : null;
    }

    private static boolean hasPlacementTool(Player player, EquipmentSlot hand, Material tool) {
        return tool != null && hand == EquipmentSlot.HAND && player.getInventory().getItemInOffHand().getType() == tool;
    }

    private static boolean supportsModel(Block block) {
        return block.getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL);
    }

    static boolean supported(Block block) {
        return supportsModel(block.getRelative(BlockFace.DOWN));
    }

    static boolean clearSpace(Block base, float height) {
        int blocks = (int) Math.ceil(height);
        if (base.getY() < base.getWorld().getMinHeight()
                || base.getY() + blocks > base.getWorld().getMaxHeight()) return false;
        for (int dy = 0; dy < blocks; dy++) {
            Block block = dy == 0 ? base : base.getRelative(0, dy, 0);
            if (!block.isEmpty()) return false;
        }
        return true;
    }

    private static boolean fits(Block target, PlacedStack stack) {
        return stack.items().size() <= PlacedStack.MAX_ITEMS && clearSpace(target, stack.height());
    }

    private static boolean loaded(Location location) {
        return location != null && location.isChunkLoaded();
    }

    private static Block supportedSpace(Location location, PlacedStack stack) {
        if (!loaded(location)) return null;
        Block target = location.getBlock();
        return fits(target, stack) && supported(target) ? target : null;
    }

    boolean handlesPlacement(PlayerInteractEvent event) {
        return unpackGesture(event) || singlePlacement(event);
    }

    private boolean singlePlacement(PlayerInteractEvent event) {
        return isPlacement(event) && categories.allows(event.getItem());
    }

    private boolean unpackGesture(PlayerInteractEvent event) {
        return bundleDisplays && event.getHand() == EquipmentSlot.HAND
                && (event.getAction() == Action.RIGHT_CLICK_BLOCK || event.getAction() == Action.RIGHT_CLICK_AIR)
                && event.getPlayer().isSneaking() && bundleGesture(event.getPlayer(), event.getItem());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void place(PlayerInteractEvent event) {
        boolean unpacking = unpackGesture(event);
        if (!unpacking && !singlePlacement(event)) return;
        if (plugin.isContainerCheck(event)) return;
        boolean denied = event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY;
        // Always suppress ordinary item use for a placement gesture, including failed placement.
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        if (denied || event.getClickedBlock() == null) return;
        Block clicked = event.getClickedBlock();
        if (unpacking) {
            if (event.getBlockFace() == BlockFace.UP) unpack(event.getPlayer(), event.getItem(), clicked.getRelative(BlockFace.UP));
            return;
        }
        Block target = clicked.getRelative(event.getBlockFace());
        placeItem(event.getPlayer(), event.getHand(), event.getItem(), target, clicked);
    }

    private boolean available(Block target, Location location) {
        return loaded(location) && target.getY() > target.getWorld().getMinHeight()
                && target.getY() < target.getWorld().getMaxHeight()
                && target.getWorld().getWorldBorder().isInside(location) && target.isEmpty() && supported(target);
    }

    private static boolean authorized(Event check, Player player, GameMode mode, Location location) {
        // A protection callback can move the player without changing worlds.
        double x = player.getX(), y = player.getY(), z = player.getZ();
        return check.callEvent() && player.isOnline() && !player.isDead() && player.getGameMode() == mode
                && player.getWorld().equals(location.getWorld())
                && player.getX() == x && player.getY() == y && player.getZ() == z;
    }

    private void placeItem(Player player, EquipmentSlot hand, ItemStack offered, Block target, Block against) {
        GameMode mode = player.getGameMode();
        if (mode == GameMode.SPECTATOR || mode == GameMode.ADVENTURE) return;
        Location location = target.getLocation();
        if (!available(target, location)) return;
        Position position = Position.at(target);
        if (reserved.contains(position)) return;
        PlacedStack existing = placements.get(position);
        if (existing != null && !existing.canAdd(offered)) return;

        // Keep a separate snapshot. The event and player inventory may share a mutable stack.
        ItemStack original = offered.clone();
        BlockPlaceEvent placement = new BlockPlaceEvent(target, target.getState(), against, offered, player, true, hand);
        if (!authorized(placement, player, mode, location) || !placement.canBuild()
                || placements.get(position) != existing || !available(target, location)) return;
        ItemStack held = player.getInventory().getItem(hand);
        if (held == null || held.getAmount() <= 0 || !held.isSimilar(original)) return;
        Material tool = placementTool(held);
        if (tool != null && (!player.isSneaking() || !hasPlacementTool(player, hand, tool))) return;
        PlacedStack placed = existing == null
                ? new PlacedStack(List.of(held), BookModel.rotationFor(player.getFacing())) : existing.add(held);
        if (!fits(target, placed) || !store(position, placed)) return;
        if (mode != GameMode.CREATIVE) held.setAmount(held.getAmount() - 1);
        rebuild(position, placed);
        player.swingHand(hand);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        Hit hit = hitboxes.get(event.getRightClicked().getUniqueId());
        if (hit == null) return;
        Position position = hit.position();
        event.setCancelled(true);
        if (reserved.contains(position)) return;
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItem(event.getHand());
        if (bundleDisplays && event.getHand() == EquipmentSlot.HAND && player.isSneaking() && bundleGesture(player, held)) return;
        if (tryRead(event, held)) return;
        if (player.isSneaking() && held != null && !held.isEmpty()
                && hasPlacementTool(player, event.getHand(), Material.BRUSH)) {
            exchange(player, hit, held);
            return;
        }
        // Two-hand placement gestures must never fall through to pickup. Tools need their own space.
        if (player.isSneaking() && hasPlacementTool(player, event.getHand(), placementTool(held))) {
            if (!ToolModel.isTool(held)) addItem(player, position, EquipmentSlot.HAND, held);
            return;
        }
        if (addingGesture(player, held)) {
            addItem(player, position, event.getHand(), held);
        } else if (event.getHand() == EquipmentSlot.HAND) {
            // Interaction entities consume the main-hand click on the client. It may never send another.
            ItemStack offhand = player.getInventory().getItemInOffHand();
            if (addingGesture(player, offhand)) {
                addItem(player, position, EquipmentSlot.OFF_HAND, offhand);
            } else if (player.isSneaking() && held != null
                    && (held.getType() == Material.STICK || held.getType() == Material.FEATHER
                    || held.getType() == Material.BRUSH || moveTool(held.getType()))) {
                rearrange(player, hit, event.getRightClicked(), held, offhand);
            } else {
                retrieve(player, position, hit.index());
            }
        }
    }

    static boolean addingGesture(Player player, ItemStack item) {
        return BookModel.isBook(item) || player.isSneaking()
                && (isBottle(item) || TreasureModel.isTreasure(item) || FlatItemModel.isFood(item));
    }

    private void addItem(Player player, Position position, EquipmentSlot hand, ItemStack held) {
        // A disabled addition must never fall through to a pickup.
        if (!categories.allows(held)) return;
        Location location = position.location();
        if (placements.get(position) == null || !loaded(location)) return;
        Block target = location.getBlock();
        placeItem(player, hand, held, target, target.getRelative(BlockFace.DOWN));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void attack(PrePlayerAttackEntityEvent event) {
        Hit hit = hitboxes.get(event.getAttacked().getUniqueId());
        if (hit == null) return;
        event.setCancelled(true);
        if (reserved.contains(hit.position())) return;
        Player player = event.getPlayer();
        if (bundleDisplays && player.isSneaking()) {
            var held = player.getInventory().getItemInMainHand();
            if (bundleGesture(player, held)) {
                pack(player, hit.position(), held);
                return;
            }
        }
        retrieve(player, hit.position(), hit.index(), collectingGroup(player));
    }

    private static boolean bundleGesture(Player player, ItemStack held) {
        return held != null && !held.isEmpty() && CarriedStorage.bundle(held.getType())
                && player.getInventory().getItemInOffHand().getType() == Material.LEATHER;
    }

    private static boolean holdingBundle(Player player, int slot, ItemStack before) {
        var inventory = player.getInventory();
        return player.isSneaking() && inventory.getHeldItemSlot() == slot
                && inventory.getItemInOffHand().getType() == Material.LEATHER
                && PacketHolograms.sameStack(before, inventory.getItemInMainHand());
    }

    private void pack(Player player, Position position, ItemStack held) {
        var stack = placements.get(position);
        if (player.getGameMode() != GameMode.SURVIVAL || !player.isOnline() || player.isDead()
                || stack == null || !canMove(stack) || !DisplaySupplies.visible(stack)) return;
        var target = editableBlock(player, position, stack, true);
        if (target == null) return;
        int slot = player.getInventory().getHeldItemSlot();
        var before = held.clone();
        var filled = ItemComponents.fillBundle(before, stack.items());
        if (filled == null) {
            String hint = DisplaySupplies.fitsBundle(stack.items()) ? "Use one empty bundle."
                    : "These pieces won't fit in one bundle.";
            player.sendActionBar(Component.text(hint, NamedTextColor.YELLOW));
            return;
        }
        reserved.add(position);
        try {
            var breaking = new BlockBreakEvent(target, player);
            breaking.setDropItems(false);
            if (!authorized(breaking, player, GameMode.SURVIVAL, target.getLocation())
                    || !holdingBundle(player, slot, before) || editableBlock(player, position, stack, true) == null
                    || !store(position, null)) return;
            player.getInventory().setItemInMainHand(filled);
            rebuild(position, null);
            player.sendActionBar(Component.text("Display packed · " + stack.items().size(), NamedTextColor.GREEN));
        } finally {
            reserved.remove(position);
        }
    }

    private void unpack(Player player, ItemStack held, Block target) {
        if (player.getGameMode() != GameMode.SURVIVAL || !player.isOnline() || player.isDead()
                || !player.getWorld().equals(target.getWorld())) return;
        Position to = Position.at(target);
        if (reserved.contains(to) || placements.get(to) != null) return;
        int slot = player.getInventory().getHeldItemSlot();
        var before = held.clone();
        if (!holdingBundle(player, slot, before)) return;
        var facing = player.getFacing();
        var display = DisplaySupplies.unpack(before, BookModel.rotationFor(facing));
        if (display == null || !canMove(display)) {
            player.sendActionBar(Component.text("Use 1–4 pieces of one enabled display kind.", NamedTextColor.YELLOW));
            return;
        }
        var empty = ItemComponents.emptyBundle(before, display.items());
        if (empty == null || destination(player, to, null, display) == null) return;
        reserved.add(to);
        try {
            if (!authorizeGroup(player, GameMode.SURVIVAL, target, display, () -> player.getFacing() == facing
                    && holdingBundle(player, slot, before) && destination(player, to, null, display) != null)) return;
            if (!store(to, display)) return;
            player.getInventory().setItemInMainHand(empty);
            rebuild(to, display);
            player.swingHand(EquipmentSlot.HAND);
        } finally {
            reserved.remove(to);
        }
    }

    private static boolean collectingGroup(Player player) {
        return player.getGameMode() == GameMode.SURVIVAL && player.isSneaking()
                && player.getInventory().getItemInMainHand().isEmpty();
    }

    private static boolean dropNearby(Location location, ItemStack leftover) {
        var drop = location.getWorld().dropItemNaturally(location.clone().add(.5, .2, .5), leftover);
        // Paper returns the discarded entity even if ItemSpawnEvent denied its entry.
        // Explicit removal, pickup or an emptied stack mean a listener handled the item.
        return drop != null && (drop.isValid() || drop.isInWorld() || drop.getRemoveEventCause() != null
                || drop.getItemStack().isEmpty());
    }

    void forgetViewer(UUID id) { selections.remove(id); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) { forgetViewer(event.getEntity().getUniqueId()); }

    private Selection select(Player player, Hit hit, Entity box, Material modifier) {
        UUID id = player.getUniqueId();
        var first = selections.remove(id);
        if (!Sightline.tracked(player, box)) return null;
        boolean linked = modifier == Material.IRON_CHAIN;
        if (first == null || first.modifier() != modifier) {
            selections.put(id, new Selection(box.getUniqueId(), hit, modifier, validationTick + 300));
            player.sendActionBar(Component.text(linked ? "Piece selected · Pick on another display within 15s"
                    : "Piece selected · Pick another within 15s", NamedTextColor.AQUA));
            return null;
        }
        // Even when a rebuild reuses visible displays, it replaces their pickup targets.
        boolean sameDisplay = first.hit().position().equals(hit.position());
        if (first.hit() == hit || (linked ? sameDisplay : !sameDisplay) || hitboxes.get(first.box()) != first.hit()
                || !first.hit().position().world().equals(hit.position().world())) {
            player.sendActionBar(Component.text("Selection cleared", NamedTextColor.GRAY));
            return null;
        }
        return first;
    }

    private static boolean visiblePiece(Player player, Entity box) {
        if (!(box instanceof Interaction) || !box.isValid() || box.isInvisible()
                || !player.getWorld().equals(box.getWorld()) || !Sightline.tracked(player, box)) return false;
        // At a chunk corner the line can cross a third, unavailable chunk between two sent ones.
        var eye = player.getEyeLocation();
        var offset = new Vector(box.getX() - eye.getX(), 0, box.getZ() - eye.getZ());
        return offset.lengthSquared() <= 7 * 7 && Sightline.loadedRange(eye, offset, 1, player) == 1
                && player.hasLineOfSight(box);
    }

    private void rearrange(Player player, Hit hit, Entity box, ItemStack tool, ItemStack offhand) {
        Position position = hit.position();
        PlacedStack stack = placements.get(position);
        GameMode mode = player.getGameMode();
        if (stack == null || mode != GameMode.SURVIVAL && mode != GameMode.CREATIVE
                || !player.isOnline() || player.isDead()) return;
        Material type = tool.getType();
        Material modifier = offhand.isEmpty() ? Material.AIR : offhand.getType();
        boolean linking = type == Material.BRUSH && modifier == Material.IRON_CHAIN;
        boolean selecting = linking || type == Material.BRUSH && modifier == Material.STRING;
        if (moveTool(type) || linking) {
            if (!canMove(stack)) return;
            if (modifier == Material.CRAFTING_TABLE) {
                if (!repeatDisplays || !DisplaySupplies.visible(stack)) return;
            } else if (modifier != Material.AIR && modifier != Material.HOPPER && modifier != Material.SLIME_BALL
                    && modifier != Material.IRON_CHAIN) return;
        } else if (!stack.canEdit(type) || !selecting && modifier != Material.AIR && modifier != Material.PAPER) return;
        Block target = editTarget(player, position, stack, type, modifier);
        if (target == null) return;
        var first = selecting ? select(player, hit, box, modifier) : null;
        if (selecting && first == null) return;
        if (moveTool(type) || linking) {
            LinkedPiece other = null;
            if (linking) {
                var previous = player.getWorld().getEntity(first.box());
                other = new LinkedPiece(first.hit(), () -> hitboxes.get(first.box()) == first.hit()
                        && hitboxes.get(box.getUniqueId()) == hit && visiblePiece(player, previous) && visiblePiece(player, box));
            }
            move(player, mode, hit, stack, target, tool, modifier, other);
            return;
        }
        BlockPlaceEvent change = new BlockPlaceEvent(target, target.getState(), target.getRelative(BlockFace.DOWN),
                tool.clone(), player, true, EquipmentSlot.HAND);
        if (!authorized(change, player, mode, target.getLocation()) || !change.canBuild()
                || editTarget(player, position, stack, type, modifier) == null) return;
        if (first != null && (hitboxes.get(first.box()) != first.hit() || !Sightline.tracked(player, box))) return;
        boolean modified = modifier == Material.PAPER;
        PlacedStack updated = switch (type) {
            case FEATHER -> stack.cycleBooks(modified);
            case BRUSH -> first == null ? stack.brush(hit.index(), modified) : stack.swap(first.hit().index(), hit.index());
            default -> stack.quarterTurn(modified);
        };
        if (updated == stack || !store(position, updated)) return;
        rebuild(position, updated);
        if (type == Material.FEATHER) {
            player.playSound(target.getLocation(), "minecraft:item.book.page_turn", SoundCategory.BLOCKS, .6f, 1f);
        } else if (type == Material.BRUSH) {
            player.playSound(target.getLocation(), "minecraft:item.brush.brushing.generic", SoundCategory.BLOCKS, .6f, 1f);
        }
        player.swingHand(EquipmentSlot.HAND);
    }

    boolean canMove(PlacedStack stack) {
        return stack.items().stream().allMatch(categories::allows);
    }

    private void exchange(Player player, Hit hit, ItemStack held) {
        Position position = hit.position();
        PlacedStack stack = placements.get(position);
        GameMode mode = player.getGameMode();
        if (stack == null || mode != GameMode.SURVIVAL && mode != GameMode.CREATIVE
                || !player.isOnline() || player.isDead() || !canMove(stack)
                || held.getAmount() <= 0 || !categories.allows(held)) return;
        PlacedStack updated = stack.replace(hit.index(), held);
        if (updated == stack) return;
        Block target = editableBlock(player, position, stack, true);
        if (target == null) return;
        int slot = player.getInventory().getHeldItemSlot();
        // Keep the entire offer for revalidation. The display and placement event get one unit.
        ItemStack offered = held.clone();
        reserved.add(position);
        try {
            var breaking = new BlockBreakEvent(target, player);
            breaking.setDropItems(false);
            if (!authorized(breaking, player, mode, target.getLocation())
                    || !stillOffering(player, position, stack, slot, offered)) return;
            var placing = new BlockPlaceEvent(target, target.getState(), target.getRelative(BlockFace.DOWN),
                    updated.items().get(hit.index()).clone(), player, true, EquipmentSlot.HAND);
            if (!authorized(placing, player, mode, target.getLocation()) || !placing.canBuild()
                    || !stillOffering(player, position, stack, slot, offered)) return;
            var inventory = player.getInventory();
            var taken = stack.items().get(hit.index());
            ReturnSlot destination = null;
            if (mode == GameMode.SURVIVAL && offered.getAmount() > 1) {
                destination = returnSlot(inventory, slot, taken);
                if (destination == null) {
                    player.sendActionBar(Component.text("Make room or hold just one replacement.", NamedTextColor.YELLOW));
                    return;
                }
            }
            if (!store(position, updated)) return;
            if (mode == GameMode.SURVIVAL) {
                if (destination == null) {
                    inventory.setItemInMainHand(taken.clone());
                } else {
                    offered.setAmount(offered.getAmount() - 1);
                    inventory.setItemInMainHand(offered);
                    inventory.setItem(destination.index(), destination.stack());
                }
            }
            rebuild(position, updated);
            player.swingHand(EquipmentSlot.HAND);
        } finally {
            reserved.remove(position);
        }
    }

    private record ReturnSlot(int index, ItemStack stack) {}

    // Plan the return after protection callbacks, before saving. Never drop a piece on the floor.
    private static ReturnSlot returnSlot(PlayerInventory inventory, int selected, ItemStack taken) {
        ItemStack[] storage = inventory.getStorageContents();
        int empty = -1;
        int limit = Math.min(taken.getMaxStackSize(), inventory.getMaxStackSize());
        for (int i = 0; i < storage.length; i++) {
            if (i == selected) continue;
            ItemStack pile = storage[i];
            if (pile == null || pile.isEmpty()) {
                if (empty < 0) empty = i;
            } else if (pile.getAmount() < limit && taken.isSimilar(pile)) {
                var combined = pile.clone();
                combined.setAmount(pile.getAmount() + 1);
                return new ReturnSlot(i, combined);
            }
        }
        return empty < 0 ? null : new ReturnSlot(empty, taken.clone());
    }

    private boolean stillOffering(Player player, Position position, PlacedStack stack, int slot, ItemStack offered) {
        var inventory = player.getInventory();
        ItemStack current = inventory.getItem(EquipmentSlot.HAND);
        return inventory.getHeldItemSlot() == slot && current != null && PacketHolograms.sameStack(offered, current)
                && inventory.getItemInOffHand().getType() == Material.BRUSH
                && editableBlock(player, position, stack, true) != null;
    }

    static boolean piston(Material type) {
        return type == Material.PISTON || type == Material.STICKY_PISTON;
    }

    static boolean moveTool(Material type) {
        return type == Material.LEAD || piston(type);
    }

    private record Transfer(PlacedStack remaining, PlacedStack placed, boolean swap) {}

    private static Transfer transfer(PlacedStack stack, int index, PlacedStack neighbor, Material modifier, LinkedPiece chosen) {
        if (modifier == Material.SLIME_BALL) return neighbor == null ? null : new Transfer(neighbor, stack, true);
        if (modifier == Material.IRON_CHAIN) {
            // Without a second pick, match slots on equal layouts or the two exposed books.
            if (neighbor == null || !stack.sameKind(neighbor)
                    || chosen == null && !stack.books() && stack.items().size() != neighbor.items().size()) return null;
            int other = chosen != null ? chosen.hit().index() : stack.books() ? neighbor.items().size() - 1 : index;
            if (index >= stack.items().size() || other >= neighbor.items().size()) return null;
            var remaining = stack.replace(index, neighbor.items().get(other));
            var placed = neighbor.replace(other, stack.items().get(index));
            if (remaining == stack || placed == neighbor) return null;
            return new Transfer(remaining, placed, true);
        }
        if (modifier != Material.HOPPER) return neighbor == null ? new Transfer(null, stack, false) : null;
        var piece = stack.items().get(index);
        if (neighbor != null && !neighbor.canAdd(piece)) return null;
        var remaining = stack.without(index);
        var placed = neighbor == null ? stack : neighbor.add(piece);
        if (neighbor == null && remaining != null) placed = new PlacedStack(List.of(piece), stack.rotation());
        return new Transfer(remaining, placed, false);
    }

    private void move(Player player, GameMode mode, Hit hit, PlacedStack stack, Block source, ItemStack tool,
                      Material modifier, LinkedPiece chosen) {
        Position from = hit.position();
        Material type = tool.getType();
        BlockFace facing = player.getFacing();
        BlockFace step = type == Material.LEAD ? facing.getOppositeFace() : facing;
        Position to = chosen != null ? chosen.hit().position()
                : new Position(from.world(), from.x() + step.getModX(), from.y(), from.z() + step.getModZ());
        if (reserved.contains(to) || chosen != null && !chosen.visible().getAsBoolean()) return;
        PlacedStack neighbor = placements.get(to);
        if (neighbor != null && !canMove(neighbor)) return;
        Transfer change = transfer(stack, hit.index(), neighbor, modifier, chosen);
        if (change == null) {
            if (chosen != null) player.sendActionBar(Component.text("Choose different pieces of the same kind", NamedTextColor.YELLOW));
            return;
        }
        Block site = destination(player, to, neighbor, change.placed());
        if (site == null || change.swap() && !fits(source, change.remaining())) return;
        reserved.add(from);
        reserved.add(to);
        try {
            if (modifier == Material.CRAFTING_TABLE) {
                repeat(player, mode, from, stack, type, facing, to, site);
                return;
            }
            BooleanSupplier ready = () -> (chosen == null ? player.getFacing() == facing : chosen.visible().getAsBoolean())
                    && editTarget(player, from, stack, type, modifier) != null
                    && destination(player, to, neighbor, change.placed()) != null
                    && (!change.swap() || fits(source, change.remaining()));
            if (!authorizeMove(player, mode, source, site, tool, ready)) return;
            if (change.swap() && !authorizeMove(player, mode, site, source, tool, ready)) return;

            // Write both changes in one replacement file. Do not touch either model until it succeeds.
            placements.set(from, change.remaining());
            if (!store(to, change.placed())) {
                placements.set(from, stack);
                return;
            }
            retryDropsAt.remove(from);
            rebuild(from, change.remaining());
            rebuild(to, change.placed());
            player.swingHand(EquipmentSlot.HAND);
        } finally {
            reserved.remove(from);
            reserved.remove(to);
        }
    }

    private static boolean authorizeMove(Player player, GameMode mode, Block source, Block target, ItemStack tool,
                                         BooleanSupplier ready) {
        var breaking = new BlockBreakEvent(source, player);
        breaking.setDropItems(false);
        if (!authorized(breaking, player, mode, source.getLocation()) || !ready.getAsBoolean()) return false;
        var placing = new BlockPlaceEvent(target, target.getState(), target.getRelative(BlockFace.DOWN),
                tool.clone(), player, true, EquipmentSlot.HAND);
        return authorized(placing, player, mode, target.getLocation()) && placing.canBuild() && ready.getAsBoolean();
    }

    private void repeat(Player player, GameMode mode, Position from, PlacedStack pattern, Material tool,
                        BlockFace facing, Position to, Block site) {
        var supplies = DisplaySupplies.plan(pattern, player.getInventory());
        if (supplies == null) {
            player.sendActionBar(Component.text("Carry a matching set to repeat this display.", NamedTextColor.YELLOW));
            return;
        }
        if (!authorizeGroup(player, mode, site, supplies.display(), () -> player.getFacing() == facing
                && editTarget(player, from, pattern, tool, Material.CRAFTING_TABLE) != null
                && destination(player, to, null, supplies.display()) != null && supplies.available(player.getInventory()))) return;
        if (!store(to, supplies.display())) return;
        if (mode == GameMode.SURVIVAL) supplies.spend(player.getInventory());
        rebuild(to, supplies.display());
        player.swingHand(EquipmentSlot.HAND);
    }

    // Every piece needs its own placement check. Revalidate the entire plan after each callback.
    private static boolean authorizeGroup(Player player, GameMode mode, Block site, PlacedStack display, BooleanSupplier ready) {
        for (var item : display.items()) {
            var placing = new BlockPlaceEvent(site, site.getState(), site.getRelative(BlockFace.DOWN),
                    item.clone(), player, true, EquipmentSlot.HAND);
            if (!authorized(placing, player, mode, site.getLocation()) || !placing.canBuild() || !ready.getAsBoolean()) return false;
        }
        return true;
    }

    private static boolean inMoveRange(Player player, Location location) {
        return player.isChunkSent(Chunk.getChunkKey(location))
                && player.getEyeLocation().distanceSquared(location.clone().add(.5, .5, .5)) <= 6 * 6;
    }

    private Block destination(Player player, Position to, PlacedStack expected, PlacedStack stack) {
        Location location = to.location();
        if (placements.get(to) != expected || location == null || !inMoveRange(player, location)
                || !location.getWorld().getWorldBorder().isInside(location)) return null;
        Block site = supportedSpace(location, stack);
        if (site == null || expected == null) return site;
        // A saved group awaiting spawn or drop recovery cannot receive a piece or be swapped.
        var model = models.get(to);
        return model != null && !model.building && fits(site, expected) ? site : null;
    }

    private Block editTarget(Player player, Position position, PlacedStack stack, Material tool, Material modifier) {
        var offhand = player.getInventory().getItemInOffHand();
        if (modifier == Material.AIR ? !offhand.isEmpty() : offhand.getType() != modifier) return null;
        ItemStack held = player.getInventory().getItem(EquipmentSlot.HAND);
        if (held == null || held.isEmpty() || held.getType() != tool) return null;
        return editableBlock(player, position, stack, moveTool(tool) || modifier == Material.STRING || modifier == Material.IRON_CHAIN);
    }

    private Block editableBlock(Player player, Position position, PlacedStack stack, boolean requireReach) {
        if (!player.isSneaking() || placements.get(position) != stack) return null;
        Location location = position.location();
        if (location == null || !player.getWorld().equals(location.getWorld())
                || !location.getWorld().getWorldBorder().isInside(location)) return null;
        if (requireReach && !inMoveRange(player, location)) return null;
        return supportedSpace(location, stack);
    }

    record HoverTarget(Location location, ItemStack item, int books) {}

    boolean hasNearbyHitboxes(Location eye, double range) {
        return !hitboxes.isEmpty() && placements.hasActiveNear(eye, range);
    }

    boolean isHitbox(Entity entity) { return hitboxes.containsKey(entity.getUniqueId()); }

    PlacedStack displayAt(Interaction box) {
        Hit hit = hitboxes.get(box.getUniqueId());
        return hit == null || reserved.contains(hit.position()) ? null : placements.get(hit.position());
    }

    HoverTarget hoverTarget(Entity entity) {
        Hit hit = hitboxes.get(entity.getUniqueId());
        if (hit == null || reserved.contains(hit.position())) return null;
        Position position = hit.position();
        PlacedStack stack = placements.get(position);
        Location location = position.location();
        if (stack == null || supportedSpace(location, stack) == null) return null;
        PotionModel.Offset offset = stack.offset(hit.index());
        return new HoverTarget(location.add(.5 + offset.x(), stack.targetHeight(hit.index()) + .07, .5 + offset.z()),
                stack.items().get(hit.index()), stack.books() ? stack.items().size() : 0);
    }

    private boolean tryReadIndex(Player player, Interaction hitbox) {
        var offhand = player.getInventory().getItemInOffHand();
        if (offhand.getType() != Material.FEATHER) return false;
        var pile = displayAt(hitbox);
        if (pile == null) return true;
        if (!pile.books()) return false;
        // Reserve this gesture even with reading disabled so a failed lookup cannot take the top book.
        int turns = offhand.getAmount();
        if (!BookReading.indexedReading(plugin.getConfig()) || turns < 1 || turns >= pile.items().size()
                || !hitbox.isTrackedBy(player) || !player.canSee(hitbox) || hoverTarget(hitbox) == null
                || !BookReading.aimedAt(player, hitbox, Interaction.class)) return true;
        var selected = pile.items().reversed().get(turns);
        if (selected.getType() == Material.WRITTEN_BOOK) BookReading.open(player, selected);
        return true;
    }

    boolean tryRead(PlayerInteractEntityEvent event, ItemStack held) {
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !player.isSneaking()
                || !(event.getRightClicked() instanceof Interaction hitbox)) return false;
        if (held != null && !held.isEmpty()) return held.getType() == Material.PAPER && tryReadIndex(player, hitbox);
        if (!plugin.getConfig().getBoolean("read-placed-books", false)
                || !player.getInventory().getItemInOffHand().isEmpty()) return false;
        if (!hitbox.isTrackedBy(player) || !player.canSee(hitbox)) return true;
        HoverTarget target = hoverTarget(hitbox);
        if (target == null) return true;
        if (target.item().getType() != Material.WRITTEN_BOOK) return false;
        // A failed read must never fall through to retrieving the book.
        if (BookReading.aimedAt(player, hitbox, Interaction.class)) BookReading.open(player, target.item());
        return true;
    }

    private void retrieve(Player player, Position position, int index) {
        retrieve(player, position, index, false);
    }

    private void retrieve(Player player, Position position, int index, boolean group) {
        PlacedStack stack = placements.get(position);
        Location location = position.location();
        GameMode mode = player.getGameMode();
        if (stack == null || !loaded(location) || mode == GameMode.SPECTATOR || mode == GameMode.ADVENTURE
                || !location.getBlock().isEmpty()) return;
        // Match block-region checks as well as the original entity interaction checks.
        BlockBreakEvent breaking = new BlockBreakEvent(location.getBlock(), player);
        if (!authorized(breaking, player, mode, location)
                || placements.get(position) != stack || !loaded(location) || !location.getBlock().isEmpty()
                || group && !collectingGroup(player)) return;
        PlacedStack remaining = group ? null : stack.without(index);
        if (!store(position, remaining)) return;
        reserved.add(position);
        try {
            if (mode != GameMode.CREATIVE) {
                returnItems(player, new Displaced(position, location, stack), remaining, index, group);
            }
            rebuild(position, placements.get(position));
        } finally {
            reserved.remove(position);
        }
    }

    private void returnItems(Player player, Displaced pickup, PlacedStack remaining, int index, boolean group) {
        Position position = pickup.position();
        Location location = pickup.location();
        // Every placed item has count one. Remove it from the recovery list only after
        // delivery, starting with the target and then working down from the top.
        List<ItemStack> pending = new ArrayList<>(pickup.stack().items());
        try {
            while (player.isOnline() && !player.isDead()) {
                var leftover = player.getInventory().addItem(pending.get(index).clone()).get(0);
                if (leftover != null && (!loaded(location) || !dropNearby(location, leftover))) break;
                pending.remove(index);
                if (!group || pending.isEmpty()) return;
                index = pending.size() - 1;
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().severe("Cannot return placed items at " + position + ": " + exception.getMessage());
        }
        // A spawn callback can replace this pile. Never overwrite a newer placement.
        if (placements.get(position) != remaining) return;
        PlacedStack restored = new PlacedStack(pending, pickup.stack().rotation());
        placements.set(position, restored);
        saveRecoveredItems();
    }

    boolean store(Position position, PlacedStack stack) {
        PlacedStack previous = placements.set(position, stack);
        if (persist()) {
            retryDropsAt.remove(position);
            return true;
        }
        placements.set(position, previous);
        return false;
    }

    // A rejected drop can follow a successful removal on disk. The undelivered
    // items must survive even if this chunk never loads again before shutdown.
    private void saveRecoveredItems() {
        if (!persist()) retrySaveAt = validationTick + VALIDATION_PERIOD;
    }

    private boolean persist() {
        try {
            writer.save(file.toPath(), placements);
            retrySaveAt = 0;
            return true;
        } catch (IOException | RuntimeException exception) {
            // Building the YAML snapshot can fail before the first file operation.
            plugin.getLogger().severe("Cannot save placed items: " + exception.getMessage());
            return false;
        }
    }

    private PlacedStack normalize(Position position, Location base, PlacedStack stack) {
        PlacedStack limited = stack.limited();
        if (limited == stack) return stack;
        if (!store(position, limited)) return null;
        reserved.add(position);
        try {
            if (dropSavedItems(new Displaced(position, base, stack), limited)) saveRecoveredItems();
        } finally {
            reserved.remove(position);
        }
        return placements.get(position) == limited && loaded(base) ? limited : null;
    }

    private record Displaced(Position position, Location location, PlacedStack stack) {}

    void validate() {
        validationTick += VALIDATION_PERIOD;
        if (!selections.isEmpty()) selections.values().removeIf(selection -> selection.expiresAt() <= validationTick);
        if (retrySaveAt != 0 && retrySaveAt <= validationTick && !persist()) retrySaveAt = validationTick + RETRY_DELAY;
        if (!retryDropsAt.isEmpty()) retryDropsAt.values().removeIf(at -> at <= validationTick);
        var positions = placements.loadedPositions();
        if (positions.isEmpty()) return;
        List<Displaced> displaced = new ArrayList<>();
        List<Position> repairs = new ArrayList<>();
        for (Position position : positions) {
            if (reserved.contains(position)) continue;
            PlacedStack stack = placements.get(position);
            Location location = position.location();
            if (stack == null || !loaded(location)) continue;
            Block block = location.getBlock();
            PlacedStack limited = stack.limited();
            if (!clearSpace(block, limited.height()) || !supported(block)) {
                if (!retryDropsAt.containsKey(position)) displaced.add(new Displaced(position, location, stack));
            } else {
                // Repaired supports can show the saved items immediately.
                if (!retryDropsAt.isEmpty() && limited == stack) retryDropsAt.remove(position);
                Model model = models.get(position);
                // Delay only automatic entity retries. Still recover items when a support breaks.
                if (model == null && retryModelsAt.getOrDefault(position, 0L) > validationTick) continue;
                if (limited != stack || model == null || !model.valid()) repairs.add(position);
            }
        }
        // Entity callbacks can change other placements. Finish the scan and save first.
        if (!displaced.isEmpty()) dropDisplaced(displaced);
        for (Position position : repairs) {
            PlacedStack current = placements.get(position);
            if (current != null) rebuild(position, current);
        }
    }

    private void dropDisplaced(List<Displaced> displaced) {
        for (Displaced entry : displaced) placements.set(entry.position(), null);
        if (!persist()) {
            for (Displaced entry : displaced) placements.set(entry.position(), entry.stack());
            return;
        }
        // A callback on the first drop can target any other support in this batch.
        for (Displaced entry : displaced) reserved.add(entry.position());
        try {
            boolean restored = false;
            for (Displaced entry : displaced) {
                if (dropSavedItems(entry, null)) restored = true;
            }
            if (restored) saveRecoveredItems();
        } finally {
            for (Displaced entry : displaced) reserved.remove(entry.position());
        }
    }

    // The saved pile is empty after displacement, or contains the bottom four books after an upgrade.
    // Return true only when a recovery write is needed.
    private boolean dropSavedItems(Displaced entry, PlacedStack kept) {
        List<ItemStack> drops = kept == null ? entry.stack().items() : entry.stack().overflow();
        int next = 0;
        boolean rejected = false;
        try {
            if (placements.get(entry.position()) == kept) removeModel(entry.position());
            for (; next < drops.size() && loaded(entry.location()); next++) {
                if (!dropNearby(entry.location(), drops.get(next).clone())) {
                    rejected = true;
                    break;
                }
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().severe("Cannot drop placed items at " + entry.position() + ": " + exception.getMessage());
        }
        // Spawn callbacks can unload the chunk or replace the pile. Never overwrite a newer placement.
        if (next == drops.size() || placements.get(entry.position()) != kept) return false;
        // A protection rule can remain in effect for hours. Avoid saving the entire file twice per pass.
        if (rejected) retryDropsAt.put(entry.position(), validationTick + RETRY_DELAY);
        PlacedStack pending = entry.stack();
        if (next > 0) {
            List<ItemStack> remaining = new ArrayList<>();
            if (kept != null) remaining.addAll(kept.items());
            remaining.addAll(drops.subList(next, drops.size()));
            pending = new PlacedStack(remaining, entry.stack().rotation());
        }
        placements.set(entry.position(), pending);
        return true;
    }

    @EventHandler
    public void loadEntities(EntitiesLoadEvent event) {
        reconcile(event.getChunk(), event.getEntities());
    }

    @EventHandler
    public void unloadEntities(EntitiesUnloadEvent event) {
        placements.deactivate(event.getChunk());
        placements.in(event.getChunk()).forEach(this::removeModel);
    }

    private void reconcile(Chunk chunk, List<Entity> loadedEntities) {
        List<Position> positions = placements.in(chunk);
        if (!positions.isEmpty()) placements.activate(chunk);
        positions.forEach(this::removeModel);
        // Clean up only our models, including remnants from a previous reload.
        for (Entity entity : loadedEntities) {
            if (entity.getPersistentDataContainer().has(modelKey, PersistentDataType.BYTE)) entity.remove();
        }
        for (Position position : positions) {
            PlacedStack stack = placements.get(position);
            if (stack == null || models.containsKey(position) || reserved.contains(position)) continue;
            // The terrain may have changed offline. Leave invalid piles intact for the recovery pass.
            if (supportedSpace(position.location(), stack.limited()) != null) rebuild(position, stack);
        }
    }

    private void tag(Entity entity) {
        entity.setPersistent(false);
        entity.setGravity(false);
        entity.getPersistentDataContainer().set(modelKey, PersistentDataType.BYTE, (byte) 1);
    }

    private record BookLayer(Material type, float rotation, int end) {}

    private final class Model {
        final List<Entity> entities = new ArrayList<>();
        final List<BookLayer> books = new ArrayList<>();
        PlacedStack cluster;
        boolean building;

        boolean add(Position position, Entity entity) {
            // Paper can return a discarded entity after a cancelled spawn. A synchronous
            // spawn listener can also replace this entire model or unload its chunk.
            entities.add(entity);
            return !entity.isDead() && models.get(position) == this;
        }

        boolean valid() {
            for (Entity entity : entities) {
                if (!entity.isValid()) return false;
            }
            return true;
        }

        // Cluster visuals all share the same origin. Their transforms position the individual pieces.
        // Retire every pickup target so a late click cannot act on the replacement item.
        int prepare(PlacedStack next) {
            boolean reuse = cluster != null && next.sameKind(cluster) && valid();
            cluster = next.books() ? null : next;
            if (!reuse) {
                if (!entities.isEmpty()) trimToLayers(next.books() ? matchingLayers(next) : 0);
                return 0;
            }
            entities.removeIf(entity -> {
                if (!(entity instanceof Interaction)) return false;
                hitboxes.remove(entity.getUniqueId());
                entity.remove();
                return true;
            });
            return entities.size();
        }

        // Lower books do not move when the pile changes. Cluster offsets and hitboxes do.
        int matchingLayers(PlacedStack next) {
            if (books.isEmpty() || !valid()) return 0;
            int keep = 0;
            while (keep < books.size() && keep < next.items().size()) {
                BookLayer layer = books.get(keep);
                if (layer.type() != next.items().get(keep).getType()
                        || layer.rotation() != BookModel.rotation(keep, next.rotation())) break;
                keep++;
            }
            return keep;
        }

        void trimToLayers(int keep) {
            int end = keep == 0 ? 0 : books.get(keep - 1).end();
            books.subList(keep, books.size()).clear();
            while (entities.size() > end) {
                Entity entity = entities.removeLast();
                hitboxes.remove(entity.getUniqueId());
                entity.remove();
            }
        }
    }

    private static void renderItem(ItemDisplay display, ItemStack item, ItemStack previous, Matrix4f transform) {
        // A turn or a change of spacing can leave the same item in this slot.
        if (!item.equals(previous)) display.setItemStack(PacketHolograms.modelItem(item));
        display.setTransformationMatrix(transform);
    }

    private static void renderPart(BlockDisplay display, PotionModel.Part part, PotionModel.Offset offset, float height,
                                   float rotation, boolean lantern) {
        var data = part.material().createBlockData();
        display.setBlock(data);
        // A brightness override affects only this display, never the surrounding blocks.
        if (lantern) display.setBrightness(new Display.Brightness(data.getLightEmission(), 0));
        display.setTransformationMatrix(new Matrix4f().translation(offset.x(), height, offset.z()).rotateY(rotation)
                .translate(part.x(), part.y(), part.z()).scale(part.width(), part.height(), part.depth()));
    }

    void rebuild(Position position, PlacedStack stack) {
        Location base = position.location();
        if (stack == null || !loaded(base)) {
            removeModel(position);
            return;
        }
        // Chunk reload can arrive before validation checks a previously obstructed space.
        if (retryDropsAt.containsKey(position)) return;
        PlacedStack effective = normalize(position, base, stack);
        if (effective == null) return;
        retryModelsAt.remove(position);
        base.add(.5, 0, .5);
        Model model = models.get(position);
        if (model == null || model.building) {
            model = new Model();
            models.put(position, model);
        }
        model.building = true;
        try {
            boolean books = effective.books();
            boolean flat = effective.usesItemDisplay();
            PlacedStack previous = model.cluster;
            int retained = model.prepare(effective);
            if (models.get(position) != model) return;
            int reused = 0;
            for (int layer = 0; layer < effective.items().size(); layer++) {
                ItemStack item = effective.items().get(layer);
                PotionModel.Offset offset = effective.offset(layer);
                if (flat) {
                    Matrix4f transform = effective.tool() ? ToolModel.transform(effective.rotation())
                            : FlatItemModel.transform(offset.x(), offset.z(), effective.rotation(), layer);
                    if (reused < retained) {
                        renderItem((ItemDisplay) model.entities.get(reused++), item, previous.items().get(layer), transform);
                    } else {
                        ItemDisplay display = base.getWorld().spawn(base, ItemDisplay.class, entity -> {
                            tag(entity);
                            entity.setInvulnerable(true);
                            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                            renderItem(entity, item, null, transform);
                            entity.setShadowRadius(0);
                        });
                        if (!model.add(position, display)) return;
                    }
                } else if (layer >= model.books.size()) {
                    List<PotionModel.Part> parts = effective.blockParts(layer, compactModels);
                    float height = books ? layer * BookModel.THICKNESS : 0;
                    float rotation = books ? BookModel.rotation(layer, effective.rotation())
                            : effective.rotatable() ? (float) Math.toRadians(effective.rotation()) : 0;
                    for (PotionModel.Part part : parts) {
                        if (reused < retained) {
                            var display = (BlockDisplay) model.entities.get(reused++);
                            renderPart(display, part, offset, height, rotation, effective.lanterns());
                            continue;
                        }
                        BlockDisplay display = base.getWorld().spawn(base, BlockDisplay.class, entity -> {
                            tag(entity);
                            entity.setInvulnerable(true);
                            renderPart(entity, part, offset, height, rotation, effective.lanterns());
                            entity.setShadowRadius(0);
                        });
                        if (!model.add(position, display)) return;
                    }
                    if (books) model.books.add(new BookLayer(item.getType(), rotation, model.entities.size()));
                }
                if (!books || layer == effective.items().size() - 1) {
                    float targetHeight = effective.targetHeight(layer);
                    Interaction hitbox = base.getWorld().spawn(base.clone().add(offset.x(), 0, offset.z()), Interaction.class, entity -> {
                        tag(entity);
                        entity.setInteractionWidth(effective.width());
                        entity.setInteractionHeight(targetHeight);
                        entity.setResponsive(true);
                    });
                    if (!model.add(position, hitbox)) return;
                }
            }
            if (reused < retained) {
                var surplus = model.entities.subList(reused, retained);
                surplus.forEach(Entity::remove);
                surplus.clear();
                if (models.get(position) != model) return;
            }
            // Only complete models can be clicked. A book pile has a single top hitbox.
            int index = books ? effective.items().size() - 1 : 0;
            for (Entity entity : model.entities) {
                if (entity instanceof Interaction) hitboxes.put(entity.getUniqueId(), new Hit(position, index++));
            }
            model.building = false;
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Cannot build placed item model: " + exception.getMessage());
        } finally {
            if (model.building) {
                // A nested rebuild or unload owns the new state and must not inherit this failure.
                if (models.remove(position, model) && placements.get(position) == effective) {
                    retryModelsAt.put(position, validationTick + RETRY_DELAY);
                }
                model.trimToLayers(0);
            }
        }
    }

    private void removeModel(Position position) {
        retryModelsAt.remove(position);
        Model model = models.remove(position);
        // An in-progress build owns its partial entities until spawn returns.
        if (model != null && !model.building) model.trimToLayers(0);
    }

    static PlacedStack readStack(ConfigurationSection section) {
        String key = section.getName();
        if (!(section.get("rotation", 90) instanceof Number rotation) || !Float.isFinite(rotation.floatValue())) {
            throw new IllegalArgumentException("Invalid rotation: " + key);
        }
        List<?> saved;
        if (section.contains("items")) {
            if (section.contains("item")) throw new IllegalArgumentException("Conflicting item records: " + key);
            saved = section.getList("items");
            if (saved == null) throw new IllegalArgumentException("Invalid item list: " + key);
        } else {
            ItemStack item = section.getItemStack("item"); // Legacy bottle records.
            if (item == null) throw new IllegalArgumentException("Missing item: " + key);
            saved = List.of(item);
        }
        List<ItemStack> items = new ArrayList<>();
        for (Object value : saved) {
            // Placing from a player's hand takes one unit. Loading must never trim a saved stack.
            if (!(value instanceof ItemStack item) || item.getAmount() != 1) {
                throw new IllegalArgumentException("Expected one item per display slot: " + key);
            }
            items.add(item);
        }
        return new PlacedStack(items, rotation.floatValue());
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration data = new YamlConfiguration();
        try {
            data.load(file);
            for (String key : data.getKeys(false)) {
                var section = data.getConfigurationSection(key);
                if (section == null) throw new IllegalArgumentException("Invalid placed item record: " + key);
                Position position = Position.read(section);
                if (placements.get(position) != null) throw new IllegalArgumentException("Duplicate placed stack: " + key);
                placements.restore(position, readStack(section));
            }
            writer.prepare(placements);
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException exception) {
            throw new IllegalStateException("Cannot load potions.yml; refusing to overwrite placed items", exception);
        }
    }
}
