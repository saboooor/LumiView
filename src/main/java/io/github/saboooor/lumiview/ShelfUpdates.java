package io.github.saboooor.lumiview;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Shelf;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

/** Keep shelf previews in sync without repeatedly serializing identical block entity packets. */
final class ShelfUpdates implements Listener {
    // Repair previews overwritten by other block updates every five seconds, staggered by position.
    private static final int RESEND_PASSES = 10;
    private static final int SEARCH_RANGE = 12;
    private static final int SEARCH_LIMIT = 12;
    private static final Component HIDDEN = Component.text("Show hover labels to use the shelf finder.", NamedTextColor.GRAY);
    private static final double SLOT_DEPTH = .3;
    private static final Preview REAL = new Preview(null, List.of());

    private record Key(World world, int x, int z) {
        static Key of(Chunk chunk) { return new Key(chunk.getWorld(), chunk.getX(), chunk.getZ()); }
    }

    // PreviewItems returns detached, single-item stacks. Never cache a live shelf or inventory.
    private static final class Preview {
        final BlockData state;
        final List<ItemStack> items;
        private ShelfSearch.Target[] targets;
        private boolean namedTargets;

        Preview(BlockData state, List<ItemStack> items) {
            this.state = state;
            this.items = items;
        }

        boolean matches(ShelfSearch search, int slot) {
            if (search.terms().isEmpty()) return search.matches(items.get(slot));
            // A later name search can upgrade a material-only page once for all viewers.
            if (targets == null || !namedTargets && search.needsNames()) {
                var next = new ShelfSearch.Target[items.size()];
                for (int i = 0; i < next.length; i++) next[i] = search.target(items.get(i));
                targets = next;
                namedTargets = search.needsNames();
            }
            return search.matchesText(targets[slot]);
        }
    }

    private record Match(Location point, int slot, double distanceSquared) {}
    private static final Comparator<Match> NEAREST = Comparator.comparingDouble(Match::distanceSquared)
            .thenComparingDouble(match -> match.point().getX())
            .thenComparingDouble(match -> match.point().getY())
            .thenComparingDouble(match -> match.point().getZ());
    private static final List<String> SLOTS = List.of("Left", "Middle", "Right");

    private static final class Group {
        final Map<Location, Preview> shelves = new HashMap<>();
        final Set<UUID> viewers = new ObjectOpenHashSet<>(2);

        void forget(UUID id) {
            if (viewers.remove(id) && viewers.isEmpty()) shelves.replaceAll((location, previous) -> null);
        }
    }

    // Reuse the lists across chunks in one pass. Only UUIDs survive the refresh.
    private static final class Audience {
        final List<Player> all = new ArrayList<>();
        final List<Player> arrivals = new ArrayList<>();

        void collect(Key key, Group group) {
            all.clear();
            arrivals.clear();
            long chunk = Chunk.getChunkKey(key.x(), key.z());
            for (Player player : key.world().getPlayersSeeingChunk(key.x(), key.z())) {
                if (!player.isChunkSent(chunk)) continue;
                all.add(player);
                if (!group.viewers.contains(player.getUniqueId())) arrivals.add(player);
            }
            // A replacement can leave the head count unchanged.
            if (arrivals.isEmpty() && all.size() == group.viewers.size()) return;
            group.viewers.clear();
            if (all.isEmpty()) group.shelves.replaceAll((location, previous) -> null);
            else for (Player player : all) group.viewers.add(player.getUniqueId());
        }
    }

    private final LumiViewPlugin plugin;
    private final Map<Key, Group> chunks = new HashMap<>();
    private final long passesPerPage;
    private final boolean finder;
    private long pass;

    // Ordinary clicks and aim samples should not construct a CraftBlockState.
    static boolean isShelf(Material type) {
        return type != null && type.name().endsWith("_SHELF");
    }

    ShelfUpdates(LumiViewPlugin plugin, int pageSeconds, boolean finder) {
        this.plugin = plugin;
        passesPerPage = 2L * pageSeconds;
        this.finder = finder;
    }

    // Both halves of a linked pair use the last shelf refresh as their clock.
    long page() { return passesPerPage <= 0 || pass == 0 ? 0 : (pass - 1) / passesPerPage; }

    // A hopper can change the inventory between sending a preview and hovering its slot.
    ItemStack shown(Player viewer, Shelf shelf, int slot) {
        Location location = shelf.getLocation();
        Group group = chunks.get(new Key(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4));
        if (group == null || !group.viewers.contains(viewer.getUniqueId())) return null;
        Preview preview = group.shelves.get(location);
        if (preview == null || slot < 0 || slot >= preview.items.size()
                || !preview.state.equals(shelf.getBlockData())) return null;
        return preview.items.get(slot);
    }

    void track(Location location) {
        Key key = new Key(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
        chunks.computeIfAbsent(key, ignored -> new Group()).shelves.put(location, null);
    }

    void invalidate(Block block) {
        Group group = chunks.get(new Key(block.getWorld(), block.getX() >> 4, block.getZ() >> 4));
        if (group != null) group.shelves.replace(block.getLocation(), null);
    }

    void unload(Chunk chunk) { chunks.remove(Key.of(chunk)); }

    void unload(World world) { chunks.keySet().removeIf(key -> world.equals(key.world())); }

    void forgetViewer(UUID id) { chunks.values().forEach(group -> group.forget(id)); }

    @EventHandler
    public void chunkSent(PlayerChunkLoadEvent event) {
        // A client may reload a chunk between two polls, replacing all previews with real shelf data.
        Group group = chunks.get(Key.of(event.getChunk()));
        if (group != null) group.forget(event.getPlayer().getUniqueId());
    }

    void refresh() {
        pass++;
        if (chunks.isEmpty()) return;
        var audience = new Audience();
        chunks.entrySet().removeIf(entry -> {
            Key key = entry.getKey();
            if (!key.world().isChunkLoaded(key.x(), key.z())) return true;
            send(key, entry.getValue(), true, audience);
            return entry.getValue().shelves.isEmpty();
        });
        if (finder && !chunks.isEmpty()) {
            for (Player viewer : Bukkit.getOnlinePlayers()) highlight(viewer);
        }
    }

    static Location slotAnchor(Location base, BlockFace facing, int slot) {
        double offset = (slot - 1) / 3.0;
        return base.clone().add(.5, .78, .5).add(facing.getModX() * SLOT_DEPTH, 0, facing.getModZ() * SLOT_DEPTH)
                .add(facing.getModZ() * offset, 0, -facing.getModX() * offset);
    }

    // Search only detached items on the page just sent to this viewer. Never scan linked inventories.
    private void highlight(Player viewer) {
        if (!viewer.isSneaking() || viewer.isDead() || !HologramGroup.HOVER.visibleTo(viewer)) return;
        var inventory = viewer.getInventory();
        Material compass = inventory.getItemInOffHand().getType();
        boolean missingOnly = compass == Material.RECOVERY_COMPASS;
        if (!missingOnly && compass != Material.COMPASS) return;
        ItemStack held = inventory.getItemInMainHand();
        ShelfSearch search;
        if (held.isEmpty()) {
            search = missingOnly ? ShelfSearch.missingPieces(plugin.aimedDisplay(viewer), inventory)
                    : plugin.requestedSupply(viewer);
        } else {
            if (missingOnly && held.getType() != Material.WRITABLE_BOOK) return;
            search = ShelfSearch.from(viewer, held);
            if (missingOnly && search != null) search = search.missing(inventory);
        }
        if (search == null) return;
        Location eye = viewer.getEyeLocation();
        for (Match match : matches(viewer, eye, search)) {
            if (visible(viewer, eye, match)) {
                viewer.spawnParticle(Particle.HAPPY_VILLAGER, match.point(), 2, .04, .04, .04, 0);
            }
        }
    }

    boolean finderEnabled() { return finder; }

    Component locateRequest(Player viewer) {
        if (!HologramGroup.HOVER.visibleTo(viewer)) return HIDDEN;
        var search = plugin.requestedSupply(viewer);
        if (search == null) {
            return Component.text("Aim at a player requesting supplies within five blocks.", NamedTextColor.GRAY);
        }
        return directions(viewer, search, 3);
    }

    Component locate(Player viewer, boolean missingOnly) {
        if (!HologramGroup.HOVER.visibleTo(viewer)) return HIDDEN;
        var inventory = viewer.getInventory();
        var hand = inventory.getItemInMainHand();
        if (missingOnly && hand.isEmpty() && !viewer.isDead()) return locateDisplay(viewer);
        ShelfSearch search = ShelfSearch.from(viewer, hand);
        if (viewer.isDead() || search == null) {
            return Component.text("Hold a sample or a shopping list in your main hand.", NamedTextColor.GRAY);
        }
        if (missingOnly) {
            if (search.terms().isEmpty()) {
                return Component.text("Hold a book and quill with a shopping list on page one.", NamedTextColor.GRAY);
            }
            search = search.missing(inventory);
            if (search == null) return Component.text("All shopping list items are on hand.", NamedTextColor.GREEN);
        }
        return directions(viewer, search, 1);
    }

    Component locateList(Player viewer, String label, int row, boolean packed, boolean storageEnabled) {
        if (!HologramGroup.HOVER.visibleTo(viewer)) return HIDDEN;
        if (viewer.isDead()) return Component.text("Respawn to search nearby shelves.", NamedTextColor.GRAY);
        boolean boxes = storageEnabled && HologramGroup.ACTIVITY.visibleTo(viewer);
        if (packed && !boxes) {
            return Component.text("Packed searches require carried storage and visible activity hints.", NamedTextColor.GRAY);
        }
        var inventory = viewer.getInventory();
        var search = ShelfSearch.from(viewer, inventory.getItemInMainHand());
        if (search == null || search.terms().isEmpty()) {
            return Component.text("Hold a book and quill with a shopping list on page one.", NamedTextColor.GRAY);
        }
        String command = "/" + label + " locate list";
        var refresh = Component.text(row == 0 ? "[Refresh]" : "[List]", NamedTextColor.AQUA)
                .clickEvent(ClickEvent.runCommand(command));
        if (row < 0 || row > search.terms().size()) {
            return Component.text("That entry is missing from the current list. ", NamedTextColor.GRAY).append(refresh);
        }
        if (row > 0) {
            var entry = search.terms().get(row - 1);
            var single = new ShelfSearch(null, List.of(entry));
            if (packed) {
                return Component.text(ActivityLabels.abbreviate(entry.phrase()) + " ", NamedTextColor.AQUA)
                        .append(refresh).appendNewline().append(PackedLocator.listEntry(inventory, single));
            }
            return CarriedStorage.progressEntry(entry, single.onHand(inventory)[0]).appendSpace().append(refresh)
                    .appendNewline().append(directions(viewer, single, 3));
        }
        long[] counts = search.onHand(inventory);
        var lines = Component.text();
        int ready = 0;
        for (int i = 0; i < counts.length; i++) {
            var entry = search.terms().get(i);
            if (entry.complete(counts[i])) ready++;
            // A row click resolves the current filtered book. Never put book text in a command.
            lines.appendNewline().append(Component.text((i + 1) + ". ", NamedTextColor.GRAY))
                    .append(CarriedStorage.progressEntry(entry, counts[i])).appendSpace()
                    .append(Component.text("[Shelf]", NamedTextColor.AQUA)
                            .clickEvent(ClickEvent.runCommand(command + " " + (i + 1))));
            if (boxes) {
                lines.appendSpace().append(Component.text("[Packed]", NamedTextColor.GOLD)
                        .clickEvent(ClickEvent.runCommand(command + " " + (i + 1) + " packed")));
            }
        }
        return Component.text("On hand · " + ready + "/" + counts.length + " ", NamedTextColor.GOLD)
                .append(refresh).append(lines.build());
    }

    private Component locateDisplay(Player viewer) {
        var group = plugin.aimedDisplay(viewer);
        if (group == null || !DisplaySupplies.visible(group)) {
            return Component.text("Aim at a tabletop arrangement or hold a shopping list.", NamedTextColor.GRAY);
        }
        var lines = new ArrayList<Component>();
        var complete = new LinkedHashMap<Material, Long>();
        var shortages = new LinkedHashMap<Material, Long>();
        for (var supply : DisplaySupplies.count(group.items(), viewer.getInventory())) {
            var sample = supply.sample();
            complete.merge(sample.getType(), (long) supply.needed(), Long::sum);
            long missing = supply.needed() - supply.carried();
            if (missing <= 0) continue;
            // Resolve exact variants before aggregating material IDs for the book.
            shortages.merge(sample.getType(), missing, Long::sum);
            var routes = routes(viewer, new ShelfSearch(sample, List.of()), 1);
            var caption = ActivityLabels.caption(ItemComponents.customName(sample));
            Component name = caption == null ? Component.translatable(sample.getType()) : Component.text(caption);
            var line = Component.text("Need " + missing + " × ", NamedTextColor.YELLOW).append(name);
            lines.add(line.append(routes.isEmpty() ? Component.text(" · No visible shelf", NamedTextColor.GRAY)
                    : routes.getFirst().position()));
        }
        if (lines.isEmpty()) lines.add(Component.text("You have a complete set for this display.", NamedTextColor.GREEN));
        var set = RequestPlan.copyList(complete, "Copy set");
        if (set != null) {
            var missing = shortages.equals(complete) ? null : RequestPlan.copyList(shortages, "Copy missing");
            Component actions = Component.text("Materials only · ", NamedTextColor.GRAY);
            if (missing != null) actions = actions.append(missing).appendSpace();
            lines.add(actions.append(set));
        }
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    Component find(Player viewer, String words) {
        if (!HologramGroup.HOVER.visibleTo(viewer)) return HIDDEN;
        ShelfSearch search = ShelfSearch.phrase(words);
        if (search == null) return Component.text("Enter a material or custom name to search for.", NamedTextColor.GRAY);
        if (viewer.isDead()) return Component.text("Respawn to search nearby shelves.", NamedTextColor.GRAY);
        return directions(viewer, search, 3);
    }

    private record Route(Material type, Component position) {
        Component text() { return Component.translatable(type, NamedTextColor.GREEN).append(position); }
    }

    private Component directions(Player viewer, ShelfSearch search, int limit) {
        var results = routes(viewer, search, limit);
        if (results.size() == 1) return results.getFirst().text();
        if (!results.isEmpty()) return Component.join(JoinConfiguration.newlines(), results.stream().map(Route::text).toList());
        return Component.text("No matching shelf previews in sight within " + SEARCH_RANGE + " blocks.", NamedTextColor.GRAY);
    }

    private List<Route> routes(Player viewer, ShelfSearch search, int limit) {
        Location eye = viewer.getEyeLocation();
        var nearest = new ArrayList<>(matches(viewer, eye, search));
        nearest.sort(NEAREST);
        var results = new ArrayList<Route>(limit);
        Location origin = viewer.getLocation();
        for (Match match : nearest) {
            if (!visible(viewer, eye, match)) continue;
            // Commands can arrive between refreshes, after a shelf was filled, rotated or locked.
            if (!(match.point().getBlock().getState(false) instanceof Shelf shelf)
                    || !shelf.getInventory().isEmpty()) continue;
            ItemStack item = shown(viewer, shelf, match.slot());
            if (item == null || LumiViewPlugin.previewContainer(shelf) == null) continue;
            String direction = CompassReading.bearing(origin, match.point());
            results.add(new Route(item.getType(),
                    Component.text(" · " + SLOTS.get(match.slot()) + " slot · " + direction, NamedTextColor.WHITE)));
            if (results.size() == limit) break;
        }
        return results;
    }

    private PriorityQueue<Match> matches(Player viewer, Location eye, ShelfSearch search) {
        int minX = Location.locToBlock(eye.getX() - SEARCH_RANGE) >> 4;
        int maxX = Location.locToBlock(eye.getX() + SEARCH_RANGE) >> 4;
        int minZ = Location.locToBlock(eye.getZ() - SEARCH_RANGE) >> 4;
        int maxZ = Location.locToBlock(eye.getZ() + SEARCH_RANGE) >> 4;
        // Keep only the nearest candidates to bound work in dense storage rooms.
        var matches = new PriorityQueue<>(SEARCH_LIMIT, NEAREST.reversed());
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                Group group = chunks.get(new Key(eye.getWorld(), x, z));
                if (group == null || !group.viewers.contains(viewer.getUniqueId())) continue;
                collect(group, eye, search, matches);
            }
        }
        return matches;
    }

    private static boolean visible(Player viewer, Location eye, Match match) {
        double distance = Math.sqrt(match.distanceSquared());
        return distance >= .01 && Sightline.clear(viewer, eye, match.point(), distance, false);
    }

    private static void collect(Group group, Location eye, ShelfSearch search, PriorityQueue<Match> matches) {
        for (var entry : group.shelves.entrySet()) {
            Location base = entry.getKey();
            Preview preview = entry.getValue();
            if (preview == null || !(preview.state instanceof org.bukkit.block.data.type.Shelf data)) continue;
            if (eye.distanceSquared(base) > (SEARCH_RANGE + 2) * (SEARCH_RANGE + 2)) continue;
            // All three slots lie on the same plane. Reject the back row before reading any item metadata.
            BlockFace face = data.getFacing();
            int x = face.getModX(), z = face.getModZ();
            double dx = eye.getX() - (base.getX() + .5 + x * SLOT_DEPTH);
            double dz = eye.getZ() - (base.getZ() + .5 + z * SLOT_DEPTH);
            if (dx * x + dz * z <= 0) continue;
            for (int slot = 0; slot < preview.items.size(); slot++) {
                if (!preview.matches(search, slot)) continue;
                Location point = slotAnchor(base, face, slot);
                double distance = eye.distanceSquared(point);
                if (distance <= SEARCH_RANGE * SEARCH_RANGE
                        && (matches.size() < SEARCH_LIMIT || distance <= matches.element().distanceSquared())) {
                    matches.add(new Match(point, slot, distance));
                    if (matches.size() > SEARCH_LIMIT) matches.remove();
                }
                // A page has one slot per exact stack. Multiple missing pieces can share a shelf.
                if (search.samples().size() == 1) break;
            }
        }
    }

    void disable() {
        var audience = new Audience();
        chunks.forEach((key, group) -> {
            if (key.world().isChunkLoaded(key.x(), key.z())) send(key, group, false, audience);
        });
        chunks.clear();
    }

    private void send(Key key, Group group, boolean previews, Audience audience) {
        audience.collect(key, group);
        if (audience.all.isEmpty()) return;
        var iterator = group.shelves.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Location location = entry.getKey();
            Block block = location.getBlock();
            Preview previous = entry.getValue();
            Preview next = REAL;
            if (previews) {
                if (!(block.getState(false) instanceof Shelf live)) {
                    iterator.remove();
                    continue;
                }
                List<ItemStack> items = plugin.shelfPreview(live);
                if (!items.isEmpty()) {
                    BlockData state = live.getBlockData();
                    next = previous != null && state.equals(previous.state) && items.equals(previous.items)
                            ? previous : new Preview(state, items);
                }
            }
            boolean repair = next != REAL && Math.floorMod(location.hashCode(), RESEND_PASSES) == pass % RESEND_PASSES;
            List<Player> recipients = !previews || repair || next != previous ? audience.all : audience.arrivals;
            if (recipients.isEmpty()) continue;
            // Only ever edit the detached state used for the outgoing block update.
            if (!(block.getState() instanceof Shelf outgoing)) {
                iterator.remove();
                continue;
            }
            if (!next.items.isEmpty()) {
                var snapshot = outgoing.getSnapshotInventory();
                for (int slot = 0; slot < next.items.size(); slot++) {
                    snapshot.setItem(slot, PacketHolograms.modelItem(next.items.get(slot)));
                }
            }
            for (Player viewer : recipients) viewer.sendBlockUpdate(location, outgoing);
            entry.setValue(next);
        }
    }
}
