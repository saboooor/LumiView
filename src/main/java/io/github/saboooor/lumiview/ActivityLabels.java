package io.github.saboooor.lumiview;

import io.papermc.paper.event.player.PlayerInsertLecternBookEvent;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
import org.bukkit.entity.Display;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.block.NotePlayEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Transient client-side holograms and item animations for player and block activity. */
final class ActivityLabels implements Listener {
    static final double RANGE = 12;
    static final int BACKGROUND_ARGB = Color.fromARGB(75, 0, 0, 0).asARGB();
    static final float TEXT_SCALE = .26f;
    static final float ITEM_SCALE = .24f;
    static final float ANIMATION_SCALE = .26f;
    static final int ANIMATION_TICKS = 6;
    private static final Pattern CAPTION_BREAKS = Pattern.compile("[\\p{Z}\\p{C}§]+");
    private static final Map<Note, String> TUNING = tuningSteps();

    private final boolean inventoryAnimationsDisabled;
    private final boolean transferLabelsDisabled;
    private final boolean fishingHintsDisabled;
    private final LumiViewPlugin plugin;
    private final PacketHolograms.Sender sender;
    final TargetScores targetScores = new TargetScores();
    final HandGame handGame = new HandGame();
    final ReactionGame reactions = new ReactionGame();
    final TrialComparisons comparisons = new TrialComparisons(this::mayContinue);
    private final Map<UUID, Transient> privateLabels = new HashMap<>();
    private final Map<Location, Transient> active = new HashMap<>();
    private final Map<UUID, Transient> bites = new HashMap<>();
    private final List<Transient> animations = new ArrayList<>();
    private final Map<UUID, Transient> inspections = new HashMap<>();
    private final Map<UUID, Transient> measurements = new HashMap<>();
    private final LinkedHashMap<UUID, Survey> surveys = new LinkedHashMap<>();
    private final Map<UUID, TimeTrial> trials = new HashMap<>();
    private final Map<UUID, Guide> guides = new HashMap<>();
    private static final int TRANSFER_COOLDOWN_TICKS = 10;
    private final LinkedHashMap<Location, Long> transferCooldowns = new LinkedHashMap<>();
    private long tick;
    private long checkedHides = HologramGroup.activityHides();

    private static class Transient {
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

    record Survey(UUID owner, Location first, Location last, long expiresAt, boolean shared,
                  List<Location> checkpoints, Map<TimeTrial.BestKey, TrialTime> bests) {
        Survey(UUID owner, Location first, Location last, long expiresAt) {
            this(owner, first, last, expiresAt, false, List.of(), new HashMap<>());
        }

        Survey sharing(boolean value) {
            return shared == value ? this : new Survey(owner, first, last, expiresAt, value, checkpoints, bests);
        }

        Survey transform(UnaryOperator<Location> place) {
            return new Survey(owner, place.apply(first), place.apply(last), expiresAt, false,
                    checkpoints.stream().map(place).toList(), new HashMap<>());
        }

        boolean fits(Player builder) {
            var world = builder.getWorld();
            var border = world.getWorldBorder();
            var personal = builder.getWorldBorder();
            Predicate<Location> inside = p -> p.getY() >= world.getMinHeight() && p.getY() < world.getMaxHeight()
                    && border.isInside(p) && (personal == null || personal.isInside(p));
            return inside.test(first) && inside.test(last) && checkpoints.stream().allMatch(inside);
        }
    }

    // Keep selections and tallies on their displays so they share the same lifetime.
    private static final class Corner extends Transient {
        final Location start;

        Corner(int id, long expiresAt, Location start) {
            super(id, expiresAt);
            this.start = start;
        }
    }

    private static final class Harvest extends Transient {
        final ItemStack sample;
        long count;

        Harvest(int id, long expiresAt, ItemStack sample, long count) {
            super(id, expiresAt);
            this.sample = sample.clone();
            this.count = count;
        }

        Component text() {
            return Component.text("Harvest · ", NamedTextColor.GREEN).append(BookReading.sharedCover(sample))
                    .append(Component.text(" × " + count, NamedTextColor.GRAY));
        }
    }

    private static final class Brushing extends Transient {
        final Block block;
        final Material type;
        Component text;

        Brushing(int id, long expiresAt, Block block, Component text) {
            super(id, expiresAt);
            this.block = block;
            this.type = block.getType();
            this.text = text;
        }

        boolean follow(Player viewer, PacketHolograms.Sender sender) {
            if (viewer.isDead() || viewer.getInventory().getItemInMainHand().getType() != Material.BRUSH) return false;
            var hit = Sightline.block(viewer, viewer.getEyeLocation(), 6);
            if (hit == null || !block.equals(hit.getHitBlock()) || block.getType() != type) return false;
            var next = BrushInspection.progress(block);
            if (next == null) return false;
            if (!next.equals(text)) {
                text = next;
                sender.updateText(viewer, entityId, text);
            }
            return true;
        }
    }

    ActivityLabels(LumiViewPlugin plugin) { this(plugin, PacketHolograms.INSTANCE); }

    ActivityLabels(LumiViewPlugin plugin, PacketHolograms.Sender sender) {
        inventoryAnimationsDisabled = plugin != null && !plugin.getConfig().getBoolean("inventory-animations", true);
        transferLabelsDisabled = plugin != null && !plugin.getConfig().getBoolean("transfer-labels", true);
        fishingHintsDisabled = plugin != null && !plugin.getConfig().getBoolean("fishing-hints", true);
        this.plugin = plugin;
        this.sender = sender;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (fishingHintsDisabled) return;
        var hook = event.getHook();
        UUID hookId = hook.getUniqueId();
        Transient previous = bites.remove(hookId);
        if (previous != null) previous.destroy(sender);
        var state = event.getState();
        if (state != PlayerFishEvent.State.BITE && state != PlayerFishEvent.State.CAUGHT_FISH) return;
        Player angler = event.getPlayer();
        if (!HologramGroup.ACTIVITY.visibleTo(angler) || hook.isInvisible()
                || !hook.isTrackedBy(angler) || !angler.canSee(hook)) return;
        Location point = hook.getLocation();
        if (!angler.isChunkSent(Chunk.getChunkKey(point.getBlockX() >> 4, point.getBlockZ() >> 4))) return;
        point.add(0, .55, 0);
        if (state == PlayerFishEvent.State.CAUGHT_FISH) {
            // Paper fires this event before spawning the loot. Only the bobber is tracked yet.
            if (!(event.getCaught() instanceof Item caught) || !angler.canSee(caught) || caught.isInvisible()) return;
            ItemStack stack = caught.getItemStack();
            if (stack == null || stack.isEmpty()) return;
            Component text = DroppedItemLabels.text(stack);
            if (text == null) return;
            int xp = event.getExpToDrop();
            if (xp > 0) text = text.append(Component.text(" · +" + xp + " XP", NamedTextColor.GREEN));
            showPrivateText(angler, point, text, 30);
            return;
        }
        Transient hint = new Transient(sender.nextEntityId(), tick + 20);
        hint.viewers.add(angler.getUniqueId());
        bites.put(hookId, hint);
        sender.spawnText(angler, hint.entityId, UUID.randomUUID(), point,
                Component.text("Bite!", NamedTextColor.GOLD), BACKGROUND_ARGB, 0f, .4f, Display.Billboard.CENTER);
    }

    static Component noteText(Instrument instrument, Note note) {
        return noteText(instrument.name(), note);
    }

    private static Map<Note, String> tuningSteps() {
        // Use the public Note constructor instead of relying on Paper's internal numeric getter.
        Map<Note, String> steps = new HashMap<>();
        for (int step = 0; step <= 24; step++) {
            Note note = new Note(step);
            String tone = note.getTone().name() + (note.isSharped() ? "#" : "");
            steps.put(note, tone + " · " + step + "/24");
        }
        return Map.copyOf(steps);
    }

    static Component noteText(String instrumentName, Note note) {
        String label = switch (instrumentName) {
            case "ZOMBIE" -> "Zombie Head";
            case "SKELETON" -> "Skeleton Skull";
            case "CREEPER" -> "Creeper Head";
            case "DRAGON" -> "Dragon Head";
            case "WITHER_SKELETON" -> "Wither Skeleton Skull";
            case "PIGLIN" -> "Piglin Head";
            case "CUSTOM_HEAD" -> "Player Head";
            default -> TUNING.getOrDefault(note, "Note") + " · " + instrumentLabel(instrumentName);
        };
        return Component.text("♪ " + label, NamedTextColor.LIGHT_PURPLE);
    }

    private static String instrumentLabel(String instrumentName) {
        return switch (instrumentName) {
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
            case "TRUMPET" -> "Trumpet";
            case "TRUMPET_EXPOSED" -> "Exposed Trumpet";
            case "TRUMPET_WEATHERED" -> "Weathered Trumpet";
            case "TRUMPET_OXIDIZED" -> "Oxidized Trumpet";
            default -> "Note";
        };
    }

    void showInspection(Player player, Location point, Component text) {
        showPrivate(inspections, player, point, text, new Transient(sender.nextEntityId(), tick + 40));
    }

    static Component composterText(int level, int maxLevel) {
        return level >= maxLevel
                ? Component.text("Compost Ready ✓", NamedTextColor.GREEN)
                : Component.text("Compost " + level + "/" + maxLevel, NamedTextColor.GOLD);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCauldronChange(CauldronLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        var state = event.getNewState();
        Component text;
        switch (state.getType()) {
            case CAULDRON -> text = Component.text("Empty", NamedTextColor.GRAY);
            case LAVA_CAULDRON -> text = Component.text("Lava · Full", NamedTextColor.GOLD);
            case WATER_CAULDRON, POWDER_SNOW_CAULDRON -> {
                if (!(state.getBlockData() instanceof Levelled data)) return;
                boolean water = state.getType() == Material.WATER_CAULDRON;
                String level = data.getLevel() + "/" + data.getMaximumLevel();
                text = Component.text((water ? "Water " : "Powder snow ") + level,
                        water ? NamedTextColor.AQUA : NamedTextColor.WHITE);
            }
            default -> { return; }
        }
        Location key = event.getBlock().getLocation();
        showText(key, key.clone().add(.5, 1.15, .5), text, 30);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNote(NotePlayEvent event) {
        Block block = event.getBlock();
        Location loc = block.getLocation().add(.5, 1.25, .5);
        showText(block.getLocation().toBlockLocation(), loc, noteText(event.getInstrument(), event.getNote()), 30);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInsertBook(PlayerInsertLecternBookEvent event) {
        if (inventoryAnimationsDisabled) return;
        animateBook(event.getPlayer(), event.getBlock().getLocation(), event::getBook, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTakeBook(org.bukkit.event.player.PlayerTakeLecternBookEvent event) {
        if (inventoryAnimationsDisabled || !event.getLectern().isPlaced()) return;
        animateBook(event.getPlayer(), event.getLectern().getLocation(), event::getBook, false);
    }

    private void animateBook(Player player, Location base, Supplier<ItemStack> source, boolean inserting) {
        if (!canAnimate(player) || player.getWorld() != base.getWorld()
                || !base.isChunkLoaded() || !player.isChunkSent(Chunk.getChunkKey(base))) return;
        Location top = base.clone().add(.5, 1.1, .5);
        Location hand = player.getLocation().add(0, player.getHeight() * .6, 0);
        if (hand.distanceSquared(top) > RANGE * RANGE || base.getBlock().getType() != Material.LECTERN) return;
        // Taking a book reads the live inventory. Only look it up after checking the lectern.
        ItemStack book = source.get();
        if (book == null || book.isEmpty()) return;
        Material type = book.getType();
        if (type != Material.WRITTEN_BOOK && type != Material.WRITABLE_BOOK) return;
        if (ItemComponents.hidesName(book)) return;

        animatePrivate(player, inserting ? hand : top, inserting ? top : hand, book);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onComposterInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null
                || event.getClickedBlock().getType() != Material.COMPOSTER || plugin == null) return;
        Block block = event.getClickedBlock();
        Location key = block.getLocation().toBlockLocation();
        Bukkit.getScheduler().runTask(plugin, () -> {
            // The interaction takes effect after the event. Never load a chunk to read the result.
            if (!key.isWorldLoaded() || !key.isChunkLoaded() || block.getType() != Material.COMPOSTER
                    || !(block.getBlockData() instanceof Levelled levelled)) return;
            if (levelled.getLevel() == 0) {
                clear(key);
                return;
            }
            showText(key, key.clone().add(.5, 1.15, .5),
                    composterText(levelled.getLevel(), levelled.getMaximumLevel()), 40);
            // The final layer matures one second later without another interaction.
            Transient hint = active.get(key);
            if (hint != null && levelled.getLevel() == levelled.getMaximumLevel() - 1) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> checkCompost(key, block, hint), 20L);
            }
        });
    }

    private void checkCompost(Location key, Block block, Transient hint) {
        if (active.get(key) != hint || !key.isWorldLoaded() || !key.isChunkLoaded()) return;
        if (block.getType() != Material.COMPOSTER || !(block.getBlockData() instanceof Levelled data)
                || data.getLevel() == 0) {
            clear(key);
            return;
        }
        if (data.getLevel() != data.getMaximumLevel()) return;
        Component ready = composterText(data.getLevel(), data.getMaximumLevel());
        for (UUID id : hint.viewers) {
            Player player = Bukkit.getPlayer(id);
            if (HologramGroup.ACTIVITY.visibleTo(player) && player.getWorld() == key.getWorld()
                    && player.isChunkSent(Chunk.getChunkKey(key))) {
                sender.updateText(player, hint.entityId, ready);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        Block block = event.getBlock();
        ItemStack item = event.getItem();
        if (item.isEmpty()) return;
        if (block.getState(false) instanceof InventoryHolder holder && !InventoryVisibility.canDisplay(holder)) return;
        Location spawnLoc = block.getLocation().add(.5, .5, .5);
        if (block.getBlockData() instanceof Directional dir) {
            BlockFace facing = dir.getFacing();
            spawnLoc.add(facing.getModX() * .58, facing.getModY() * .58, facing.getModZ() * .58);
        }
        showItem(block.getLocation().toBlockLocation(), spawnLoc, item, ITEM_SCALE, 16);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArmorStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent event) {
        if (inventoryAnimationsDisabled || plugin == null) return;
        Player player = event.getPlayer();
        var stand = event.getRightClicked();
        if (!canSeeStand(player, stand)) return;
        var slot = event.getSlot();
        double height = switch (slot) {
            case HEAD -> .9;
            case CHEST -> .65;
            case HAND, OFF_HAND -> .5;
            case LEGS -> .35;
            case FEET -> .1;
            default -> 0;
        };
        if (height == 0) return;
        ItemStack before = event.getArmorStandItem().clone();
        ItemStack offered = event.getPlayerItem().clone();
        if (before.isEmpty() ? offered.isEmpty() : before.isSimilar(offered)) return;
        // A manipulation can leave the slot unchanged. Confirm the exchange before animating it.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!canSeeStand(player, stand)) return;
            Location target = stand.getLocation().add(0, stand.getHeight() * height, 0);
            Location hand = player.getLocation().add(0, player.getHeight() * .6, 0);
            if (target.distanceSquared(hand) > RANGE * RANGE) return;
            ItemStack after = stand.getEquipment().getItem(slot);
            if (offered.isEmpty() ? !after.isEmpty() : !offered.isSimilar(after)) return;
            if (!before.isEmpty()) animatePrivate(player, target, hand, before);
            if (!after.isEmpty()) animatePrivate(player, hand, target, after.clone());
        });
    }

    private static boolean canAnimate(Player player) {
        return player.isOnline() && !player.isDead() && HologramGroup.ANIMATIONS.visibleTo(player);
    }

    private static boolean canSeeStand(Player player, org.bukkit.entity.ArmorStand stand) {
        return canAnimate(player) && stand.isValid()
                && !stand.isMarker() && stand.isVisible() && player.getWorld() == stand.getWorld()
                && player.canSee(stand) && stand.isTrackedBy(player);
    }

    private void animatePrivate(Player player, Location from, Location to, ItemStack item) {
        int id = sender.nextEntityId();
        Transient entry = new Transient(id, tick + ANIMATION_TICKS + 2);
        entry.viewers.add(player.getUniqueId());
        animations.add(entry);
        sender.animateItem(player, id, UUID.randomUUID(), from, to, item, ANIMATION_SCALE, ANIMATION_TICKS);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent event) {
        if (transferLabelsDisabled) return;
        ItemStack item = event.getItem();
        if (item.isEmpty()) return;
        var source = event.getSource();
        var destination = event.getDestination();
        if (personal(source) || personal(destination)) return;
        Location dest = destination.getLocation();
        if (dest == null || dest.getWorld() == null) return;
        Location key = dest.toBlockLocation();
        if (transferCooldowns.containsKey(key)) return;
        var from = source.getHolder(false);
        if (!InventoryVisibility.canDisplay(source, from)) return;
        var to = destination.getHolder(false);
        if (!InventoryVisibility.canDisplay(destination, to)) return;
        transferCooldowns.put(key, tick + TRANSFER_COOLDOWN_TICKS);
        var point = key.clone().add(.5, 1.12, .5);
        if (from instanceof Vehicle || to instanceof Vehicle) {
            showItem(key, point, item, ITEM_SCALE, 14, viewer ->
                    InventoryVisibility.visibleTo(from, viewer) && InventoryVisibility.visibleTo(to, viewer));
        } else showItem(key, point, item, ITEM_SCALE, 14);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (inventoryAnimationsDisabled || plugin == null || !(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        ContainerDrag drag = ContainerDrag.capture(event.getNewItems(), top.getSize());
        if (drag == null) return;
        Location origin = top.getLocation();
        if (origin == null || origin.getWorld() == null || !origin.isChunkLoaded()) return;
        Location center = origin.toBlockLocation().add(.5, 1, .5);
        Location hand = player.getLocation().add(0, 1.1, 0);
        if (!center.getWorld().equals(hand.getWorld()) || center.distanceSquared(hand) > RANGE * RANGE
                || !InventoryVisibility.isPublicStorage(top)) return;
        int moved = drag.addedTo(top);
        if (moved <= 0) return;
        afterClick(player, center, currentHand -> {
            if (!top.equals(player.getOpenInventory().getTopInventory()) || !InventoryVisibility.isPublicStorage(top)) return;
            transfer(player, null, origin, currentHand, center, drag.confirmed(top, moved));
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (inventoryAnimationsDisabled || !(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        // Click animations are broadcast to nearby players. Keep personal inventory contents private.
        if (personal(top)) return;
        Location loc = top.getLocation();
        if (loc == null || loc.getWorld() == null) return;
        Location blockCenter = loc.toBlockLocation().add(.5, 1.0, .5);
        Location playerHand = player.getLocation().add(0, 1.1, 0);
        // Plugins can open inventories remotely. Only animate a local exchange.
        if (!blockCenter.getWorld().equals(playerHand.getWorld())
                || blockCenter.distanceSquared(playerHand) > RANGE * RANGE) return;
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) return;

        boolean inTop = clicked.equals(top);
        InventoryAction action = event.getAction();
        if (action == InventoryAction.COLLECT_TO_CURSOR) {
            if (plugin == null || !blockCenter.isChunkLoaded()) return;
            var collection = ContainerCollection.capture(top, event.getCursor());
            if (collection == null) return;
            afterClick(player, blockCenter, hand ->
                    transfer(player, null, loc, blockCenter, hand, collection.collectedBy(player)));
            return;
        }
        if (action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            animateShiftClick(event, top, clicked, player, loc, blockCenter);
        } else if (inTop) {
            // A recipe result can immediately refill with another identical stack.
            if (action == InventoryAction.PICKUP_ALL && event.getSlotType() == SlotType.RESULT) {
                if (!blockCenter.isChunkLoaded()) return;
                var holder = top.getHolder(false);
                if (InventoryVisibility.canDisplay(top, holder)) {
                    transfer(player, holder, loc, blockCenter, playerHand, event.getCurrentItem());
                }
                return;
            }
            switch (action) {
                case PICKUP_ALL, PICKUP_SOME, PICKUP_HALF, PICKUP_ONE, PLACE_ALL, PLACE_SOME, PLACE_ONE,
                        PICKUP_ALL_INTO_BUNDLE, PICKUP_SOME_INTO_BUNDLE, PLACE_FROM_BUNDLE,
                        SWAP_WITH_CURSOR, HOTBAR_SWAP -> animateSlotClick(event, top, player, loc, blockCenter);
                default -> { } // No definite transfer between this slot and the player.
            }
        }
    }

    private static boolean personal(Inventory inventory) {
        var type = inventory.getType();
        return type != null && WorkstationLabels.personal(type.name());
    }

    private void transfer(Player actor, InventoryHolder holder, Location loc, Location from, Location to, ItemStack item) {
        if (item == null || item.isEmpty()) return;
        var key = loc.toBlockLocation();
        if (holder instanceof Vehicle) {
            animateItem(actor, key, from, to, item, ANIMATION_SCALE, ANIMATION_TICKS,
                    viewer -> InventoryVisibility.visibleTo(holder, viewer));
        } else animateItem(actor, key, from, to, item, ANIMATION_SCALE, ANIMATION_TICKS);
    }

    private static boolean stillVisible(Player player, Inventory top, InventoryHolder original,
                                        BiPredicate<Inventory, InventoryHolder> visible) {
        if (!top.equals(player.getOpenInventory().getTopInventory())) return false;
        var current = top.getHolder(false);
        // Block holders can be fresh wrappers. A moving inventory must still belong to the same vehicle.
        if ((original instanceof Vehicle || current instanceof Vehicle) && original != current) return false;
        return visible.test(top, current);
    }

    private void afterClick(Player player, Location center, Consumer<Location> action) {
        boolean privateAtClick = HologramGroup.privateInventory(player);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead() || !center.isWorldLoaded() || !center.isChunkLoaded()) return;
            // Turning privacy off must never publish the previous tick's private action.
            if (privateAtClick && !HologramGroup.privateInventory(player)) return;
            Location hand = player.getLocation().add(0, 1.1, 0);
            if (center.getWorld().equals(hand.getWorld()) && center.distanceSquared(hand) <= RANGE * RANGE) {
                action.accept(hand);
            }
        });
    }

    private void animateShiftClick(InventoryClickEvent event, Inventory top, Inventory source,
            Player player, Location origin, Location center) {
        int slot = event.getSlot();
        if (plugin == null || slot < 0 || slot >= source.getSize() || !center.isChunkLoaded()) return;
        var holder = top.getHolder(false);
        if (!InventoryVisibility.canDisplay(top, holder)) return;
        ItemStack current = event.getCurrentItem();
        if (current == null || current.isEmpty()) return;
        ItemStack before = current.clone();
        boolean outgoing = source.equals(top);
        Inventory bottom = event.getView().getBottomInventory();
        long carried = MatchingStacks.in(bottom, before).total();
        long total = outgoing ? 0 : MatchingStacks.in(top, before).total();
        afterClick(player, center, hand -> {
            if (!stillVisible(player, top, holder, InventoryVisibility::canDisplay)) return;
            // The event describes an attempt. Full inventories and incompatible slots can reject it.
            ItemStack remaining = source.getItem(slot);
            int moved = before.getAmount();
            if (remaining != null && !remaining.isEmpty()) {
                if (!before.isSimilar(remaining)) return;
                moved -= remaining.getAmount();
            }
            if (moved <= 0) return;
            // A hopper or another viewer can change the container before this check.
            // Confirm the matching count on the player's side without displaying their stacks.
            long change = MatchingStacks.in(bottom, before).total() - carried;
            if (change != (outgoing ? moved : -moved)) return;
            if (outgoing) {
                before.setAmount(moved);
                transfer(player, holder, origin, center, hand, before);
            } else {
                // A shift-click can also just move between the player's main inventory and hotbar.
                MatchingStacks after = MatchingStacks.in(top, before);
                if (after.first() == null || after.total() - total != moved) return;
                ItemStack deposited = after.first().clone();
                deposited.setAmount(moved);
                transfer(player, holder, origin, hand, center, deposited);
            }
        });
    }

    private void animateSlotClick(InventoryClickEvent event, Inventory top, Player player,
            Location origin, Location center) {
        int slot = event.getSlot();
        InventoryAction action = event.getAction();
        BiPredicate<Inventory, InventoryHolder> visible = switch (action) {
            case HOTBAR_SWAP, PICKUP_ALL_INTO_BUNDLE, PICKUP_SOME_INTO_BUNDLE, PLACE_FROM_BUNDLE ->
                    InventoryVisibility::isPublicStorage;
            default -> InventoryVisibility::canDisplay;
        };
        if (plugin == null || slot < 0 || slot >= top.getSize() || !center.isChunkLoaded()) return;
        var holder = top.getHolder(false);
        if (!visible.test(top, holder)) return;
        ItemStack current = event.getCurrentItem();
        ItemStack before = current == null || current.isEmpty() ? null : current.clone();
        // Paper estimates PLACE actions even for empty slots that reject the offered item.
        // Only animate the public slot's contents, never the cursor, hotbar or offhand.
        afterClick(player, center, hand -> {
            if (!stillVisible(player, top, holder, visible)) return;
            ItemStack after = top.getItem(slot);
            if (after != null && after.isEmpty()) after = null;
            if (action == InventoryAction.HOTBAR_SWAP || action == InventoryAction.SWAP_WITH_CURSOR) {
                boolean similar = before != null && after != null && before.isSimilar(after);
                if (!similar || before.getAmount() > after.getAmount()) transfer(player, holder, origin, center, hand, before);
                if (!similar || before.getAmount() < after.getAmount()) transfer(player, holder, origin, hand, center, after);
                return;
            }
            switch (action) {
                case PICKUP_ALL, PICKUP_ALL_INTO_BUNDLE -> {
                    if (after == null) transfer(player, holder, origin, center, hand, before);
                }
                case PICKUP_SOME_INTO_BUNDLE -> {
                    if (after != null) transfer(player, holder, origin, center, hand, difference(before, after, action));
                }
                case PLACE_FROM_BUNDLE -> {
                    if (before == null) transfer(player, holder, origin, hand, center, after);
                }
                case PLACE_ALL, PLACE_SOME, PLACE_ONE ->
                        transfer(player, holder, origin, hand, center, difference(after, before, action));
                case PICKUP_SOME, PICKUP_HALF, PICKUP_ONE ->
                        transfer(player, holder, origin, center, hand, difference(before, after, action));
                default -> { }
            }
        });
    }

    private static ItemStack difference(ItemStack larger, ItemStack smaller, InventoryAction action) {
        if (larger == null || (smaller != null && !larger.isSimilar(smaller))) return null;
        int moved = larger.getAmount() - (smaller == null ? 0 : smaller.getAmount());
        if (moved <= 0) return null;
        if ((action == InventoryAction.PLACE_ONE || action == InventoryAction.PICKUP_ONE) && moved != 1) return null;
        return smaller == null ? larger : larger.asQuantity(moved);
    }

    void animateItem(Player actor, Location key, Location from, Location to, ItemStack item,
            float scale, int interpolationTicks) {
        animateItem(actor, key, from, to, item, scale, interpolationTicks, null);
    }

    private void animateItem(Player actor, Location key, Location from, Location to, ItemStack item,
                             float scale, int interpolationTicks, Predicate<Player> eligible) {
        Transient animation = spawn(key, interpolationTicks + 2, item, actor, eligible, (player, id, uuid, snapshot) ->
                sender.animateItem(player, id, uuid, from, to, snapshot, scale, interpolationTicks));
        if (animation != null) animations.add(animation);
    }

    void showText(Location key, Location location, Component text, int durationTicks) {
        if (location.getWorld() == null) return;
        replace(key, durationTicks, null, null, (player, id, uuid, ignored) ->
                sender.spawnText(player, id, uuid, location, text, BACKGROUND_ARGB, 0f, TEXT_SCALE, Display.Billboard.CENTER));
    }

    static String duration(long ticks) {
        long seconds = Math.abs(ticks / 20) + (ticks % 20 == 0 ? 0 : 1);
        return seconds < 60 ? seconds + "s" : seconds / 60 + "m " + seconds % 60 + "s";
    }

    // Copies and chat messages get one plain line, without commands or hover data.
    static String caption(Component name) {
        return name == null ? null : captionText(PlainTextComponentSerializer.plainText().serialize(name));
    }

    static String captionText(String text) {
        if (text == null) return null;
        String plain = CAPTION_BREAKS.matcher(text).replaceAll(" ").strip();
        return plain.isEmpty() ? null : abbreviate(plain);
    }

    static String abbreviate(String text) {
        return text.codePointCount(0, text.length()) > 24 ? text.substring(0, text.offsetByCodePoints(0, 24)) + "…" : text;
    }

    static boolean canInspect(Player player, Location block) {
        return player.isOnline() && !player.isDead() && HologramGroup.ACTIVITY.visibleTo(player)
                && player.getWorld() == block.getWorld() && block.isChunkLoaded()
                && player.isChunkSent(Chunk.getChunkKey(block))
                && player.getEyeLocation().distanceSquared(block.clone().add(.5, .5, .5)) <= 8 * 8;
    }

    void showPrivateText(Player player, Location location, Component text, int durationTicks) {
        if (!HologramGroup.ACTIVITY.visibleTo(player)) return;
        showPrivate(privateLabels, player, location, text, new Transient(sender.nextEntityId(), tick + durationTicks));
    }

    void showBrushing(Player player, Location point, Block block, Component progress) {
        if (!HologramGroup.ACTIVITY.visibleTo(player)) return;
        showPrivate(privateLabels, player, point, progress, new Brushing(sender.nextEntityId(), tick + 200, block, progress));
    }

    void measure(Player player, Location point, Location block) {
        if (measurements.get(player.getUniqueId()) instanceof Corner first
                && first.start.getWorld() == block.getWorld()) {
            // Replays use the current sample and inventory. New corners also reset personal times.
            trials.remove(player.getUniqueId());
            surveys.putLast(player.getUniqueId(), new Survey(player.getUniqueId(), first.start, block, tick + 1200));
            showPrivate(measurements, player, point, BlockMeasurements.measure(first.start, block, player),
                    new Transient(sender.nextEntityId(), tick + 100));
        } else {
            showPrivate(measurements, player, point, Component.text("◆ First corner", NamedTextColor.AQUA),
                    new Corner(sender.nextEntityId(), tick + 600, block));
        }
    }

    private Survey currentSurvey(Player player) {
        var survey = surveys.get(player.getUniqueId());
        return survey != null && !player.isDead() && survey.first.isWorldLoaded() && survey.first.getWorld() == player.getWorld()
                ? survey : null;
    }

    BlockMeasurements.Size lastSize(Player player) {
        if (!HologramGroup.ACTIVITY.visibleTo(player)) return null;
        var survey = currentSurvey(player);
        return survey == null ? null : BlockMeasurements.Size.between(survey.first, survey.last);
    }

    Component recallMeasurement(Player player, String label) {
        if (!HologramGroup.ACTIVITY.visibleTo(player)) {
            return Component.text("Show holograms and activity to use measurements.", NamedTextColor.GRAY);
        }
        var survey = currentSurvey(player);
        if (survey == null) {
            return Component.text("Mark two corners with string to measure a build.", NamedTextColor.GRAY);
        }
        return measurementText(player, label, survey, false, null);
    }

    private static Location aimedMark(Player player) {
        var hit = Sightline.trace(player, player.getEyeLocation(), 12, LivingEntity.class);
        return hit == null || hit.getHitBlock() == null ? null : hit.getHitBlock().getLocation();
    }

    Component editMeasurement(Player player, String label, String action) {
        if (!HologramGroup.ACTIVITY.visibleTo(player)) {
            return Component.text("Show holograms and activity to use measurements.", NamedTextColor.GRAY);
        }
        var survey = currentSurvey(player);
        if (survey == null) return Component.text("Mark a start and finish with string first.", NamedTextColor.GRAY);
        if (trials.containsKey(survey.owner)) {
            return Component.text("Finish or cancel your run before editing the measurement.", NamedTextColor.GRAY);
        }
        if (survey.shared) {
            return Component.text("Stop sharing first with /" + label + " measure stop.", NamedTextColor.GRAY);
        }
        if (action.equals("reverse")) {
            if (survey.first.equals(survey.last)) return Component.text("Both corners are the same.", NamedTextColor.GRAY);
            var reversed = new Survey(survey.owner, survey.last, survey.first, survey.expiresAt, false,
                    List.copyOf(survey.checkpoints.reversed()), new HashMap<>());
            return placeMeasurement(player, label, reversed, "Route reversed");
        }
        var turn = PlanOrientation.from(action);
        if (turn != null) {
            var turned = survey.transform(point -> turn.apply(survey.first, point));
            if (turned.last.equals(survey.last) && turned.checkpoints.equals(survey.checkpoints)) {
                return Component.text("That leaves every mark in place.", NamedTextColor.GRAY);
            }
            return placeMeasurement(player, label, turned, turn.result);
        }
        if (action.equals("move")) {
            var anchor = aimedMark(player);
            if (anchor == null) return Component.text("Aim at a new first corner within 12 blocks.", NamedTextColor.GRAY);
            var offset = anchor.subtract(survey.first);
            if (offset.lengthSquared() == 0) return Component.text("That is already the first corner.", NamedTextColor.GRAY);
            return placeMeasurement(player, label, survey.transform(point -> point.clone().add(offset)), "Measurement moved");
        }
        var marks = new ArrayList<>(survey.checkpoints);
        if (action.equals("clear") || action.equals("undo")) {
            if (marks.isEmpty()) return Component.text("No checkpoints to remove.", NamedTextColor.GRAY);
            if (action.equals("clear")) marks.clear();
            else marks.removeLast();
        } else {
            if (marks.size() >= TimeTrial.MAX_CHECKPOINTS) {
                return Component.text("Four checkpoints set. Undo the last one first.", NamedTextColor.GRAY);
            }
            // The same clock can inspect animals. Never mark the block behind one.
            var point = aimedMark(player);
            if (point == null) return Component.text("Aim at a floor block within 12 blocks.", NamedTextColor.GRAY);
            var problem = TimeTrial.checkpointProblem(survey, point);
            if (problem != null) return problem;
            marks.add(point);
        }
        // A changed route has new bests. Replace in place to keep the original expiry order.
        surveys.put(survey.owner, new Survey(survey.owner, survey.first, survey.last, survey.expiresAt,
                false, List.copyOf(marks), new HashMap<>()));
        return TimeTrial.checkpoints(player, label, marks);
    }

    private Component placeMeasurement(Player player, String label, Survey moved, String action) {
        if (!moved.fits(player)) {
            return Component.text("Outside build height or border. Measurement unchanged.", NamedTextColor.GRAY);
        }
        surveys.put(moved.owner, moved);
        // Discard the old floating result, but keep a pending first corner for the next measurement.
        var previous = measurements.get(moved.owner);
        if (previous != null && !(previous instanceof Corner)) {
            measurements.remove(moved.owner);
            previous.destroy(sender);
        }
        return Component.text(action + ". ", NamedTextColor.GREEN)
                .append(measurementText(player, label, moved, false, null))
                .appendNewline().append(PlanOrientation.controls(label));
    }

    interface Guide {
        boolean advance(Player player, long tick);
    }

    void toggleTour(Player player, ItemStack book, int page, CompassGuide.Signal signal) {
        var id = player.getUniqueId();
        if (trials.containsKey(id)) return;
        if (guides.remove(id) instanceof WaypointTour tour && tour.startedAt(page, tick)) {
            player.sendActionBar(Component.text("Tour off", NamedTextColor.GRAY));
            return;
        }
        var tour = new WaypointTour(page, signal, tick);
        if (tour.step(player, book, tick)) guides.put(id, tour);
    }

    void toggleGuide(Player player, CompassGuide.Signal signal, SpyglassPins pins) {
        var id = player.getUniqueId();
        if (trials.containsKey(id)) return;
        var previous = guides.remove(id);
        if (previous instanceof CompassGuide active && active.expiresAt() > tick && active.signal().equals(signal)) {
            String tool = switch (signal.tool()) {
                case FILLED_MAP -> "Map";
                case WRITABLE_BOOK -> "Waypoint";
                default -> "Compass";
            };
            player.sendActionBar(Component.text(tool + " guide off", NamedTextColor.GRAY));
        } else if (signal == null || !signal.local(player)) {
            player.sendActionBar(Component.text("No signal here", NamedTextColor.GRAY));
        } else {
            var guide = new CompassGuide(signal, pins, tick + 600);
            if (guide.show(player)) guides.put(id, guide);
        }
    }

    Component stopTrial(Player player) {
        if (trials.remove(player.getUniqueId()) == null) return Component.text("No active time trial.", NamedTextColor.GRAY);
        var cancelled = Component.text("Time trial cancelled.", NamedTextColor.GRAY);
        player.sendActionBar(cancelled);
        return cancelled;
    }

    private TimeTrial.Countdown openStart(Survey course) {
        var host = trials.get(course.owner);
        return host == null ? null : host.openStart(course, tick);
    }

    Component timeMeasurement(Player player, String label, TimeTrial.Mode mode) {
        return timeMeasurement(player, label, mode, false);
    }

    Component timeMeasurement(Player player, String label, TimeTrial.Mode mode, boolean lap) {
        boolean guest = mode == TimeTrial.Mode.GUEST || mode == TimeTrial.Mode.JOIN;
        var id = player.getUniqueId();
        if (trials.containsKey(id)) return Component.text("Time trial already active. Use /" + label
                + " measure time stop to cancel.", NamedTextColor.GRAY);
        if (!HologramGroup.ACTIVITY.visibleTo(player)) {
            return Component.text("Show holograms and activity to use measurements.", NamedTextColor.GRAY);
        }
        var survey = guest ? sharedSurvey(player) : currentSurvey(player);
        if (survey == null) return Component.text(guest
                ? "Aim at a player within five blocks who is sharing a measurement."
                : "Mark a start and finish with string first.", NamedTextColor.GRAY);
        if (mode == TimeTrial.Mode.HOST && (!survey.shared || !Sightline.visiblePlayer(player))) {
            return Component.text("Be visible and use /" + label + " measure share before starting a group run.",
                    NamedTextColor.GRAY);
        }
        var countdown = mode == TimeTrial.Mode.JOIN ? openStart(survey)
                : TimeTrial.Countdown.start(tick, mode == TimeTrial.Mode.HOST, lap);
        if (countdown == null) {
            return Component.text("Ask the builder to use /" + label + " measure group. Join with at least 3s left.",
                    NamedTextColor.GRAY);
        }
        var trial = new TimeTrial(survey, countdown, label, guest ? runner -> mayContinue(runner, survey) : null);
        var problem = trial.checkStart(player);
        if (problem != null) return problem;
        guides.remove(id);
        comparisons.forget(id);
        trials.put(id, trial);
        return trial.begin(player, tick);
    }

    private boolean mayContinue(Player runner, Survey course) {
        var owner = Bukkit.getPlayer(course.owner);
        // A runner may leave tracking range. Stopping and restarting a share still ends the old run.
        return owner != null && surveys.get(course.owner) == course && runner.getWorld() == owner.getWorld()
                && HologramGroup.ACTIVITY.visibleTo(owner) && Sightline.visiblePlayer(owner)
                && Sightline.visiblePlayer(runner) && (runner == owner || runner.canSee(owner) && owner.canSee(runner));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrialTeleport(PlayerTeleportEvent event) {
        if (!trials.isEmpty() && trials.remove(event.getPlayer().getUniqueId()) != null) {
            event.getPlayer().sendActionBar(Component.text("Time trial cancelled · Teleport", NamedTextColor.GRAY));
        } else if (!guides.isEmpty() && guides.get(event.getPlayer().getUniqueId()) instanceof WaypointTour) {
            guides.remove(event.getPlayer().getUniqueId());
            event.getPlayer().sendActionBar(Component.text("Tour cancelled · Teleport", NamedTextColor.GRAY));
        }
    }

    Component shareMeasurement(Player owner, String label, boolean enabled) {
        if (!enabled) {
            surveys.computeIfPresent(owner.getUniqueId(), (id, survey) -> survey.sharing(false));
            return Component.text("Measurement sharing off.", NamedTextColor.GRAY);
        }
        if (!HologramGroup.ACTIVITY.visibleTo(owner) || !Sightline.visiblePlayer(owner)) {
            return Component.text("You must be visible with activity hints enabled.", NamedTextColor.GRAY);
        }
        var survey = currentSurvey(owner);
        if (survey == null) return Component.text("Mark two corners with string first.", NamedTextColor.GRAY);
        // Replace in place. Changing access must preserve expiry order and the original deadline.
        surveys.put(owner.getUniqueId(), survey.sharing(true));
        return Component.text("Nearby players can aim at you and run /" + label + " measure view. ", NamedTextColor.GREEN)
                .append(stopSharing(label));
    }

    private static Component stopSharing(String label) {
        return Component.text("[Stop]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/" + label + " measure stop"));
    }

    Component viewMeasurement(Player viewer, String label) {
        var survey = sharedSurvey(viewer);
        return survey == null ? null : measurementText(viewer, label, survey, true, null);
    }

    RequestPlan.Shared planRequest(Player builder) {
        var survey = currentSurvey(builder);
        if (survey == null || !HologramGroup.ACTIVITY.visibleTo(builder)) return null;
        var inventory = builder.getInventory();
        var held = inventory.getItemInMainHand();
        var tool = inventory.getItemInOffHand();
        if (!NoteItems.visible(held) || !NoteItems.visible(tool)
                || held.getType() != Material.STRING && !BlockMeasurements.sampleBlock(held)) return null;
        boolean roof = tool.getType() == Material.STRING && GableRoof.tool(held);
        if (!roof && !BlockMeasurements.planningTool(tool)) return null;
        // Use the same recipe as Copy list. No measurement, coordinates or inventory counts are shared.
        var parts = new LinkedHashMap<Material, Long>();
        BlockMeasurements.measure(survey.first, survey.last, builder, parts);
        return RequestPlan.shared(parts, tool);
    }

    Component measurementSupplies(Player viewer, String label, boolean guest, RequestPlan plan) {
        if (!HologramGroup.ACTIVITY.visibleTo(viewer)) {
            return Component.text("Show holograms and activity to check supplies.", NamedTextColor.GRAY);
        }
        var survey = guest ? sharedSurvey(viewer) : currentSurvey(viewer);
        if (survey == null) return Component.text(guest
                ? "Aim at a player within five blocks who is sharing a measurement."
                : "Mark two corners with string to measure a build.", NamedTextColor.GRAY);
        return measurementText(viewer, label, survey, guest, plan);
    }

    void redrawMeasurement(Player viewer, boolean guest) {
        var survey = guest ? sharedSurvey(viewer) : currentSurvey(viewer);
        if (survey == null) return;
        var span = BlockMeasurements.Size.between(survey.first, survey.last);
        span.draw(viewer, survey.first, survey.last);
        viewer.sendActionBar(Component.text((guest ? "Shared · " : "") + span.dimensions(), NamedTextColor.AQUA));
    }

    private Survey sharedSurvey(Player viewer) {
        if (surveys.isEmpty() || !HologramGroup.ACTIVITY.visibleTo(viewer) || !Sightline.visiblePlayer(viewer)) return null;
        var owner = Sightline.sharingPartner(viewer);
        if (owner == null || owner.getWorld() != viewer.getWorld() || !HologramGroup.ACTIVITY.visibleTo(owner)) return null;
        var survey = currentSurvey(owner);
        // Never copy the survey or use the builder's inventory. Refresh must check consent again.
        return survey != null && survey.shared ? survey : null;
    }

    private Component measurementText(Player viewer, String label, Survey survey, boolean guest, RequestPlan plan) {
        String title = guest ? "Shared measurement" : survey.shared ? "Sharing measurement" : "Last measurement";
        String refresh = "/" + label + (guest ? " measure view" : " measure");
        if (plan != null) refresh += plan.packed() ? " packed" : " list";
        Component text = Component.text(title + " · " + duration(survey.expiresAt - tick) + " left ", NamedTextColor.AQUA)
                .append(Component.text("[Refresh]", NamedTextColor.GOLD).clickEvent(ClickEvent.runCommand(refresh)));
        if (!guest && survey.shared) text = text.appendSpace().append(stopSharing(label));
        if (guest && plan == null && openStart(survey) != null && !trials.containsKey(viewer.getUniqueId())) {
            text = text.appendSpace().append(Component.text("[Join group]", NamedTextColor.GOLD)
                    .clickEvent(ClickEvent.runCommand(refresh + " group")));
        }
        var parts = new LinkedHashMap<Material, Long>();
        var report = BlockMeasurements.measure(survey.first, survey.last, viewer, parts, plan == null ? refresh : null,
                survey.checkpoints);
        var copy = RequestPlan.copyList(parts);
        if (copy != null) {
            text = text.appendSpace().append(copy);
            if (plan == null) {
                text = text.appendSpace().append(Component.text("[Supplies]", NamedTextColor.GOLD)
                        .clickEvent(ClickEvent.runCommand(refresh + " list")));
            }
        }
        if (!guest && !survey.shared && plan == null && !survey.first.equals(survey.last)
                && !trials.containsKey(survey.owner)) {
            var tool = viewer.getInventory().getItemInOffHand().getType();
            if (tool == Material.CLOCK || tool == Material.REDSTONE) {
                text = text.appendSpace().append(Component.text("[Reverse]", NamedTextColor.AQUA)
                        .hoverEvent(Component.text("Swap the ends, reverse checkpoints and reset personal times."))
                        .clickEvent(ClickEvent.runCommand(refresh + " reverse")));
            }
        }
        text = text.appendNewline().append(report);
        if (plan == null) return text;
        if (copy == null) return text.appendNewline().append(Component.text(
                "Choose a plan with a shopping list, like a minecart in your offhand.", NamedTextColor.GRAY));
        return text.appendNewline().append(plan.supplies(viewer.getInventory(), label, parts));
    }

    void clearMeasurement(Player player) {
        comparisons.forget(player.getUniqueId());
        surveys.remove(player.getUniqueId());
        trials.remove(player.getUniqueId());
        var previous = measurements.remove(player.getUniqueId());
        if (previous != null) previous.destroy(sender);
    }

    void showHarvest(Player player, Location location, ItemStack item, long amount) {
        if (!HologramGroup.ACTIVITY.visibleTo(player)) return;
        if (privateLabels.get(player.getUniqueId()) instanceof Harvest harvest && harvest.sample.isSimilar(item)) {
            harvest.count += amount;
            harvest.expiresAt = tick + 40;
            sender.teleport(player, harvest.entityId, location);
            sender.updateText(player, harvest.entityId, harvest.text());
            return;
        }
        Harvest harvest = new Harvest(sender.nextEntityId(), tick + 40, item, amount);
        showPrivate(privateLabels, player, location, harvest.text(), harvest);
    }

    private void showPrivate(Map<UUID, Transient> labels, Player player, Location location, Component text, Transient entry) {
        UUID viewer = player.getUniqueId();
        Transient previous = labels.put(viewer, entry);
        if (previous != null) previous.destroy(sender);
        entry.viewers.add(viewer);
        sender.spawnText(player, entry.entityId, UUID.randomUUID(), location, text, BACKGROUND_ARGB, 0f,
                TEXT_SCALE, Display.Billboard.CENTER);
    }

    void showItem(Location key, Location location, ItemStack item, float scale, int durationTicks) {
        showItem(key, location, item, scale, durationTicks, null);
    }

    private void showItem(Location key, Location location, ItemStack item, float scale, int durationTicks,
                          Predicate<Player> eligible) {
        if (location.getWorld() == null) return;
        replace(key, durationTicks, item, eligible, (player, id, uuid, snapshot) ->
                sender.spawnItem(player, id, uuid, location, snapshot, scale, Display.Billboard.CENTER));
    }

    @FunctionalInterface
    private interface Spawner {
        void spawn(Player player, int entityId, UUID uuid, ItemStack snapshot);
    }

    private void clear(Location key) {
        Transient existing = active.remove(key);
        if (existing != null) existing.destroy(sender);
    }

    private void replace(Location key, int durationTicks, ItemStack item, Predicate<Player> eligible, Spawner spawner) {
        clear(key);
        Transient entry = spawn(key, durationTicks, item, null, eligible, spawner);
        if (entry != null) active.put(key, entry);
    }

    private Transient spawn(Location key, int durationTicks, ItemStack item, Player actor,
                            Predicate<Player> eligible, Spawner spawner) {
        var world = key.getWorld();
        int x = key.getBlockX() >> 4, z = key.getBlockZ() >> 4;
        if (world == null || !world.isChunkLoaded(x, z)) return null;
        var viewers = world.getPlayersSeeingChunk(x, z);
        if (viewers.isEmpty()) return null;
        long chunkKey = Chunk.getChunkKey(x, z);
        Location center = key.clone().add(.5, 1.0, .5);
        Transient entry = null;
        UUID uuid = null;
        ItemStack snapshot = null;
        var group = actor == null ? HologramGroup.ACTIVITY : HologramGroup.ANIMATIONS;
        boolean personal = actor != null && HologramGroup.privateInventory(actor);
        for (Player player : viewers) {
            if (!group.visibleTo(player) || !player.isChunkSent(chunkKey)
                    || player.getEyeLocation().distanceSquared(center) > RANGE * RANGE) continue;
            // An inventory animation would otherwise reveal the position of a hidden player.
            if (actor != null && player != actor && (personal || !player.canSee(actor))) continue;
            if (eligible != null && !eligible.test(player)) continue;
            if (entry == null) {
                // Allocate once for all qualifying viewers, even for a multi-player animation.
                entry = new Transient(sender.nextEntityId(), tick + durationTicks);
                uuid = UUID.randomUUID();
                if (item != null) snapshot = item.clone();
            }
            entry.viewers.add(player.getUniqueId());
            spawner.spawn(player, entry.entityId, uuid, snapshot);
        }
        return entry;
    }

    void refresh() {
        tick += 2;
        targetScores.refresh(tick);
        handGame.refresh(tick);
        reactions.refresh(tick);
        comparisons.refresh(tick);
        if (!guides.isEmpty() && tick % 10 == 0) {
            guides.entrySet().removeIf(entry -> !entry.getValue().advance(Bukkit.getPlayer(entry.getKey()), tick));
        }
        if (!trials.isEmpty()) {
            trials.entrySet().removeIf(entry -> !entry.getValue().advance(Bukkit.getPlayer(entry.getKey()), tick, comparisons));
        }
        // Fixed durations keep expiry in insertion order. Suppressed transfers never extend it.
        while (!transferCooldowns.isEmpty() && transferCooldowns.firstEntry().getValue() <= tick) {
            transferCooldowns.pollFirstEntry();
        }
        while (!surveys.isEmpty() && surveys.firstEntry().getValue().expiresAt <= tick) {
            surveys.pollFirstEntry();
        }
        // Quit, world changes and death remove viewers directly. Recheck memberships only after a hide.
        long hides = HologramGroup.activityHides();
        boolean recheck = hides != checkedHides;
        tickList(privateLabels.values(), HologramGroup.ACTIVITY, recheck);
        tickList(active.values(), HologramGroup.ACTIVITY, recheck);
        tickList(bites.values(), HologramGroup.ACTIVITY, recheck);
        if (animations.size() > 1) expireAnimations();
        if (recheck || animations.size() == 1) tickList(animations, HologramGroup.ANIMATIONS, recheck);
        tickList(inspections.values(), HologramGroup.ACTIVITY, recheck);
        tickList(measurements.values(), HologramGroup.ACTIVITY, recheck);
        checkedHides = hides;
    }

    // Many items can finish together. Send each viewer only the IDs they saw and compact the list once.
    private void expireAnimations() {
        int count = 0;
        Transient first = null;
        boolean shared = true;
        for (var entry : animations) {
            if (tick < entry.expiresAt) continue;
            if (first == null) first = entry;
            else if (shared) shared = first.viewers.equals(entry.viewers);
            count++;
        }
        if (first == null) return;
        if (count == 1) {
            animations.remove(first);
            first.destroy(sender);
            return;
        }
        if (shared) {
            int[] ids = new int[count];
            int index = 0;
            for (var entry : animations) {
                if (tick >= entry.expiresAt) ids[index++] = entry.entityId;
            }
            removeExpired(count);
            for (var viewer : first.viewers) destroyAnimations(viewer, ids);
        } else {
            Map<UUID, IntArrayList> batches = new HashMap<>();
            for (var entry : animations) {
                if (tick < entry.expiresAt) continue;
                for (UUID id : entry.viewers) {
                    batches.computeIfAbsent(id, ignored -> new IntArrayList()).add(entry.entityId);
                }
            }
            removeExpired(count);
            batches.forEach((viewer, ids) -> destroyAnimations(viewer, ids.toIntArray()));
        }
    }

    private void removeExpired(int count) {
        if (count == animations.size()) animations.clear();
        else animations.removeIf(entry -> tick >= entry.expiresAt);
    }

    private void destroyAnimations(UUID id, int[] entities) {
        var viewer = Bukkit.getPlayer(id);
        if (viewer != null) sender.destroy(viewer, entities);
    }

    private void tickList(Collection<Transient> entries, HologramGroup group, boolean recheck) {
        if (entries.isEmpty()) return;
        var iterator = entries.iterator();
        while (iterator.hasNext()) {
            Transient entry = iterator.next();
            if (tick >= entry.expiresAt) {
                entry.destroy(sender);
                iterator.remove();
            } else if (recheck || entry instanceof Brushing && tick % 4 == 0) {
                Iterator<UUID> viewerIter = entry.viewers.iterator();
                while (viewerIter.hasNext()) {
                    Player player = Bukkit.getPlayer(viewerIter.next());
                    if (!group.visibleTo(player)
                            || entry instanceof Brushing brush && tick % 4 == 0 && !brush.follow(player, sender)) {
                        if (player != null) sender.destroy(player, entry.entityId);
                        viewerIter.remove();
                    }
                }
                if (entry.viewers.isEmpty()) iterator.remove();
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) { clear(event.getEntity()); }

    void clear(Player player) { removeViewer(player.getUniqueId(), player); }

    void clearAnimations(Player player) {
        animations.removeIf(removeFromDisplay(player.getUniqueId(), player));
    }

    void forgetViewer(UUID id) { removeViewer(id, null); }

    // Quitting or changing worlds already cleared the client. Hiding and instant respawns need explicit removal.
    private void removeViewer(UUID id, Player viewer) {
        targetScores.forget(id);
        handGame.forget(id);
        reactions.forget(id);
        comparisons.forget(id);
        guides.remove(id);
        surveys.remove(id);
        trials.remove(id);
        for (var personal : List.of(privateLabels, inspections, measurements)) {
            Transient entry = personal.remove(id);
            if (entry != null && viewer != null) sender.destroy(viewer, entry.entityId);
        }
        Predicate<Transient> abandoned = removeFromDisplay(id, viewer);
        active.values().removeIf(abandoned);
        bites.values().removeIf(abandoned);
        animations.removeIf(abandoned);
    }

    private Predicate<Transient> removeFromDisplay(UUID id, Player viewer) {
        return entry -> {
            if (!entry.viewers.remove(id)) return false;
            if (viewer != null) sender.destroy(viewer, entry.entityId);
            return entry.viewers.isEmpty();
        };
    }

    void disable() {
        privateLabels.values().forEach(entry -> entry.destroy(sender));
        privateLabels.clear();
        active.values().forEach(entry -> entry.destroy(sender));
        active.clear();
        bites.values().forEach(entry -> entry.destroy(sender));
        bites.clear();
        animations.forEach(entry -> entry.destroy(sender));
        animations.clear();
        inspections.values().forEach(entry -> entry.destroy(sender));
        inspections.clear();
        measurements.values().forEach(entry -> entry.destroy(sender));
        measurements.clear();
        targetScores.clear();
        handGame.clear();
        reactions.clear();
        comparisons.clear();
        guides.clear();
        surveys.clear();
        trials.clear();
        transferCooldowns.clear();
    }
}
