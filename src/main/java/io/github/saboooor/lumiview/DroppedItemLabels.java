package io.github.saboooor.lumiview;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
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
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.ItemStack;

/** Floating client-side stack names and despawn timers anchored to dropped item entities. */
final class DroppedItemLabels implements Listener, SneakInspections.Tool {
    static final double RANGE = 16;
    static final int BACKGROUND_ARGB = Color.fromARGB(75, 0, 0, 0).asARGB();
    static final float MAIN_Y_OFFSET = .50f;
    static final float MAIN_SCALE = .4f;
    static final float TIMER_Y_OFFSET = .43f;
    static final float TIMER_SCALE = .28f;
    static final int DESPAWN_TICKS = 6000;
    private static final Component[] COUNTDOWN = IntStream.rangeClosed(0, DESPAWN_TICKS / 20)
            .mapToObj(DroppedItemLabels::formatTime).toArray(Component[]::new);
    private final PacketHolograms.Sender sender;
    private final long timerWindowTicks;
    private final boolean storage;
    private final DropLifetimes lifetimes;
    private final Map<UUID, Tracked> items = new HashMap<>();

    static final class Tracked {
        final Item item;
        final Set<UUID> viewers = new HashSet<>();
        int entityId;
        UUID uuid;
        int timerEntityId;
        UUID timerUuid;
        World world;
        ItemStack snapshot;
        Component label;
        Component timerText;
        int timerSeconds = -1;
        // Paper tracks entity ticks separately from the age used for despawning.
        long ageOffset;
        int lifetime;

        Tracked(Item item) { this.item = item; }

        int[] entityIds() {
            return timerEntityId == 0 ? new int[] {entityId} : new int[] {entityId, timerEntityId};
        }

        void removeDisplay(PacketHolograms.Sender sender) {
            if (entityId != 0) {
                int[] ids = entityIds();
                for (UUID viewerId : viewers) {
                    Player player = Bukkit.getPlayer(viewerId);
                    if (player != null) sender.destroy(player, ids);
                }
            }
            entityId = 0;
            uuid = null;
            timerEntityId = 0;
            timerUuid = null;
            world = null;
            snapshot = null;
            label = null;
            timerText = null;
            timerSeconds = -1;
            viewers.clear();
        }
    }

    DroppedItemLabels(PacketHolograms.Sender sender) { this(sender, -1); }

    DroppedItemLabels(PacketHolograms.Sender sender, int timerWindowSeconds) { this(sender, timerWindowSeconds, true); }

    DroppedItemLabels(PacketHolograms.Sender sender, int timerWindowSeconds, boolean storage) {
        this(sender, timerWindowSeconds, storage, DropLifetimes.STANDARD);
    }

    DroppedItemLabels(PacketHolograms.Sender sender, int timerWindowSeconds, boolean storage, DropLifetimes lifetimes) {
        this.sender = sender;
        this.lifetimes = lifetimes;
        this.storage = storage;
        this.timerWindowTicks = 20L * timerWindowSeconds;
    }

    void enable() {
        Bukkit.getWorlds().forEach(world -> world.getEntitiesByClass(Item.class).forEach(this::track));
    }

    void track(Item item) {
        UUID id = item.getUniqueId();
        Tracked previous = items.get(id);
        // A reloaded drop keeps its UUID but the client sees a new vehicle.
        if (previous != null) {
            if (previous.item.getEntityId() == item.getEntityId()) return;
            previous.removeDisplay(sender);
        }
        items.put(id, new Tracked(item));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void spawn(ItemSpawnEvent event) { track(event.getEntity()); }

    private Tracked tracked(Item item) {
        Tracked tracked = items.get(item.getUniqueId());
        return tracked != null && tracked.item.getEntityId() == item.getEntityId() ? tracked : null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void merge(ItemMergeEvent event) {
        if (timerWindowTicks == 0) return;
        Tracked survivor = tracked(event.getTarget());
        if (survivor == null) return;
        // The merged stack inherits the younger despawn age, even across repeated merges.
        Tracked source = tracked(event.getEntity());
        long incomingAge = event.getEntity().getTicksLived() - (source == null ? 0L : source.ageOffset);
        survivor.ageOffset = Math.max(survivor.ageOffset, survivor.item.getTicksLived() - incomingAge);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void despawn(ItemDespawnEvent event) {
        if (timerWindowTicks == 0 || !event.isCancelled()) return;
        Tracked tracked = tracked(event.getEntity());
        if (tracked != null) tracked.ageOffset = tracked.item.getTicksLived();
    }

    @EventHandler
    public void load(EntitiesLoadEvent event) {
        event.getEntities().forEach(entity -> { if (entity instanceof Item item) track(item); });
    }

    @EventHandler
    public void unload(EntitiesUnloadEvent event) {
        event.getEntities().forEach(entity -> {
            if (!(entity instanceof Item item)) return;
            Tracked tracked = tracked(item);
            if (tracked == null) return;
            items.remove(item.getUniqueId());
            tracked.removeDisplay(sender);
        });
    }

    static Component text(ItemStack stack) {
        if (ItemComponents.hidesName(stack)) return null;
        Component name = BookReading.sharedCover(stack);
        return stack.getAmount() > 1 ? name.append(Component.text(" × " + stack.getAmount(), NamedTextColor.GRAY)) : name;
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        if (held.getType() != Material.HOPPER || player.getGameMode() == GameMode.SPECTATOR
                || !HologramGroup.DROPS.visibleTo(player) || ItemComponents.hidesName(held)) return;
        var item = Sightline.entity(player, Item.class, 6);
        if (item == null || !item.isValid() || !item.isEmpty() || tracked(item) == null) return;
        var stack = item.getItemStack();
        if (!NoteItems.visible(stack)) return;
        var owner = item.getOwner();
        if (!player.getCanPickupItems() || !item.canPlayerPickup() || owner != null && !owner.equals(player.getUniqueId())) {
            player.sendActionBar(Component.text("Pickup unavailable", NamedTextColor.GRAY));
            return;
        }
        var inventory = player.getInventory();
        var slots = inventory.getStorageContents();
        var other = inventory.getItemInOffHand();
        int count = stack.getAmount(), room = PackingSpace.pickup(stack, slots, other, inventory.getMaxStackSize());
        var reading = Component.text("Space for " + room + "/" + count, room == count ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
        if (room < count) reading = reading.append(Component.text(" · " + (count - room) + " won't fit", NamedTextColor.RED));
        int delay = item.getPickupDelay();
        if (delay > 0) reading = reading.append(Component.text(" · Wait " + ActivityLabels.duration(delay), NamedTextColor.GRAY));
        if (storage && other.getType() == Material.CHEST) {
            if (NoteItems.visible(other) && !CarriedStorage.supports(stack.getType()) && player.hasPermission("lumiview.toggle")) {
                player.sendMessage(PackedLocator.room(stack, slots, other, "Drop"));
            }
        } else if (storage) {
            var hint = other.getType() == Material.WRITABLE_BOOK
                    ? goalHint(player, stack, slots, other, room) : packingHint(stack, other);
            if (hint != null) reading = reading.append(hint);
        }
        player.sendActionBar(reading);
    }

    // Count loose material in the same snapshot as pickup space. The offhand list is never a supply.
    static Component goalHint(Player player, ItemStack stack, ItemStack[] slots, ItemStack book, int room) {
        var list = ShelfSearch.from(player, book, 1);
        int goal = list == null ? 0 : list.quantity(stack.getType());
        if (goal == 0) return null;
        long have = MatchingStacks.visible(slots, stack.getType());
        long after = have + room;
        return Component.text(" · Goal " + have + " → " + after + "/" + goal,
                after >= goal ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
    }

    // Manual packing is separate from pickup. As in /lv locate room, only report known positive space.
    static Component packingHint(ItemStack stack, ItemStack box) {
        if (box.isEmpty() || box.getAmount() != 1 || !CarriedStorage.supports(box.getType())
                || CarriedStorage.supports(stack.getType())) return null;
        var contents = ItemComponents.packedContents(box);
        if (contents == null) return null;
        int count = stack.getAmount();
        int fits = Math.min(count, PackingSpace.remaining(stack, box, contents));
        if (fits <= 0) return null;
        String name = CarriedStorage.bundle(box.getType()) ? "Bundle" : "Box";
        return Component.text(" · " + name + " fits " + fits + "/" + count, NamedTextColor.AQUA);
    }

    static Component timerText(Item item) {
        return countdown(secondsLeft(item, 0, -1, DESPAWN_TICKS));
    }

    private static int secondsLeft(Item item, long ageOffset, long windowTicks, int lifetime) {
        if (windowTicks == 0 || lifetime == 0 || item.isUnlimitedLifetime() || !item.willAge()) return -1;
        long ticks = lifetime + ageOffset - item.getTicksLived();
        if (windowTicks > 0 && ticks > windowTicks) return -1;
        return (int) Math.max(0, (ticks + 19) / 20);
    }

    private static Component countdown(int seconds) {
        if (seconds < 0) return null;
        // A custom negative age can extend the lifetime beyond the standard five minutes.
        return seconds < COUNTDOWN.length ? COUNTDOWN[seconds] : formatTime(seconds);
    }

    private static Component formatTime(int seconds) {
        int remainder = seconds % 60;
        return Component.text(seconds / 60 + (remainder < 10 ? ":0" : ":") + remainder, NamedTextColor.GRAY);
    }

    void refresh() {
        if (items.isEmpty()) return;
        // Positions are stable for this synchronous pass. Never keep players across ticks.
        Map<Player, Location> positions = new IdentityHashMap<>();
        BlockViewers nearby = null;
        // Refill the same slots across drops without allocating a map node per viewer and item.
        Map<UUID, Player> viewers = new Object2ObjectOpenHashMap<>(2);
        int remaining = items.size();
        Iterator<Tracked> iterator = items.values().iterator();
        while (iterator.hasNext()) {
            remaining--;
            Tracked tracked = iterator.next();
            Item item = tracked.item;
            Location location = item.isValid() ? item.getLocation() : null;
            if (location == null || !location.isChunkLoaded()) {
                tracked.removeDisplay(sender);
                iterator.remove();
                continue;
            }
            viewers.clear();
            // A SetPassengers packet replaces the entire list. Leave real riders to the server.
            if (item.isEmpty() && !item.isInvisible()
                    && (nearby == null || !nearby.collectIndexedDrop(item, location, viewers))) {
                int watchers = collectViewers(item, location, positions, viewers);
                if (worthIndexing(location.getWorld(), watchers, remaining)) {
                    if (nearby == null) nearby = new BlockViewers(RANGE, sender, HologramGroup.DROPS);
                    nearby.indexDrops(location.getWorld(), positions);
                }
            }
            if (viewers.isEmpty()) {
                if (tracked.entityId != 0) tracked.removeDisplay(sender);
                continue;
            }
            ItemStack stack = item.getItemStack();
            if (stack.isEmpty()) {
                tracked.removeDisplay(sender);
                iterator.remove();
                continue;
            }
            update(tracked, location, stack, viewers);
        }
    }

    private static boolean worthIndexing(World world, int watchers, int remaining) {
        // Paper copies the tracking set for each item. Keep small sets direct and only pay for
        // nine chunk entries per player when many more tracking entries are likely to follow.
        return remaining >= 16 && watchers > 0 && (long) watchers * remaining >= 16L * world.getPlayerCount();
    }

    private static int collectViewers(Item item, Location location, Map<Player, Location> positions,
            Map<UUID, Player> viewers) {
        var tracking = item.getTrackedBy();
        // A sent chunk does not guarantee the client has the item needed for a passenger packet.
        long chunkKey = Chunk.getChunkKey(location);
        for (Player player : tracking) {
            if (!HologramGroup.DROPS.visibleTo(player)) continue;
            Location viewer = positions.computeIfAbsent(player, Player::getLocation);
            if (location.getWorld().equals(viewer.getWorld()) && viewer.distanceSquared(location) <= RANGE * RANGE
                    && player.canSee(item) && player.isChunkSent(chunkKey)) {
                viewers.put(player.getUniqueId(), player);
            }
        }
        return tracking.size();
    }

    void update(Tracked tracked, Location location, ItemStack stack, Map<UUID, Player> viewers) {
        Item item = tracked.item;
        if (tracked.entityId != 0 && !location.getWorld().equals(tracked.world)) {
            tracked.removeDisplay(sender);
        }
        // Players who stopped tracking the vehicle no longer appear in the loop above.
        tracked.viewers.removeIf(id -> {
            if (viewers.containsKey(id)) return false;
            Player player = Bukkit.getPlayer(id);
            if (player != null) sender.destroy(player, tracked.entityIds());
            return true;
        });
        boolean textChanged = !PacketHolograms.sameStack(tracked.snapshot, stack);
        if (textChanged) {
            // Keep the visible label with its stack snapshot, including a concealed result.
            tracked.label = text(stack);
            if (tracked.label == null && tracked.entityId != 0) tracked.removeDisplay(sender);
            tracked.snapshot = stack.clone();
            if (timerWindowTicks != 0) tracked.lifetime = lifetimes.ticks(location.getWorld(), stack);
        }
        if (tracked.label == null) return;
        int seconds = secondsLeft(item, tracked.ageOffset, timerWindowTicks, tracked.lifetime);
        boolean timerChanged = seconds != tracked.timerSeconds;
        // Departures are already removed. Only arrivals can make the viewer counts differ now.
        boolean arrivals = tracked.viewers.size() != viewers.size();
        if (!arrivals && !textChanged && !timerChanged) return;
        if (tracked.entityId == 0) {
            tracked.entityId = sender.nextEntityId();
            tracked.uuid = UUID.randomUUID();
            tracked.world = location.getWorld();
        }
        boolean addTimer = seconds >= 0 && tracked.timerEntityId == 0;
        int removedTimerId = seconds < 0 ? tracked.timerEntityId : 0;
        if (addTimer) {
            tracked.timerEntityId = sender.nextEntityId();
            tracked.timerUuid = UUID.randomUUID();
        } else if (removedTimerId != 0) {
            tracked.timerEntityId = 0;
            tracked.timerUuid = null;
        }
        if (timerChanged) {
            tracked.timerSeconds = seconds;
            tracked.timerText = countdown(seconds);
        }
        boolean needsMount = arrivals || addTimer || removedTimerId != 0;
        int itemEntityId = item.getEntityId();
        int[] passengers = needsMount ? tracked.entityIds() : null;
        for (Map.Entry<UUID, Player> entry : viewers.entrySet()) {
            Player player = entry.getValue();
            if (tracked.viewers.add(entry.getKey())) {
                spawnForViewer(player, tracked, location, itemEntityId, passengers);
            } else {
                if (textChanged) sender.updateText(player, tracked.entityId, tracked.label);
                if (addTimer) {
                    spawnTimer(player, tracked, location);
                    sender.mount(player, itemEntityId, passengers);
                } else if (removedTimerId != 0) {
                    sender.destroy(player, removedTimerId);
                    sender.mount(player, itemEntityId, passengers);
                } else if (timerChanged) {
                    sender.updateText(player, tracked.timerEntityId, tracked.timerText);
                }
            }
        }
    }

    private void spawnForViewer(Player player, Tracked tracked, Location location, int itemEntityId, int[] passengers) {
        sender.spawnText(player, tracked.entityId, tracked.uuid, location, tracked.label,
                BACKGROUND_ARGB, MAIN_Y_OFFSET, MAIN_SCALE, Display.Billboard.CENTER);
        if (tracked.timerEntityId != 0) spawnTimer(player, tracked, location);
        sender.mount(player, itemEntityId, passengers);
    }

    private void spawnTimer(Player player, Tracked tracked, Location location) {
        sender.spawnText(player, tracked.timerEntityId, tracked.timerUuid, location, tracked.timerText,
                BACKGROUND_ARGB, TIMER_Y_OFFSET, TIMER_SCALE, Display.Billboard.CENTER);
    }

    void forgetViewer(UUID id) {
        items.values().forEach(display -> display.viewers.remove(id));
    }

    void disable() {
        items.values().forEach(tracked -> tracked.removeDisplay(sender));
        items.clear();
    }
}
