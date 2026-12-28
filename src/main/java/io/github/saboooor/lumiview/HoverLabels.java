package io.github.saboooor.lumiview;

import io.papermc.paper.inventory.tooltip.TooltipContext;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Shelf;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** A single private client-side hologram per viewer, refreshed while their crosshair points at an item. */
final class HoverLabels implements Listener {
    static final double RANGE = 5;
    static final int PERIOD = 2;
    static final int BACKGROUND_ARGB = Color.fromARGB(160, 0, 0, 0).asARGB();
    private static final TooltipContext TOOLTIP = TooltipContext.create();
    private static final TooltipContext ADVANCED = TOOLTIP.asAdvanced();
    private final LumiViewPlugin plugin;
    private final PlacedItems placedItems;
    private final PacketHolograms.Sender sender;
    private final Map<UUID, Label> labels = new HashMap<>();
    final ItemPresentations presentations = new ItemPresentations();

    record Target(Location location, ItemStack item, double distance, int books, long stored) {
        Target(Location location, ItemStack item, double distance) { this(location, item, distance, 0, 0); }
        Target(Location location, ItemStack item, double distance, int books) { this(location, item, distance, books, 0); }
    }
    private record Label(int entityId, Location location, ItemStack item, int books, long stored,
                         Component tooltip, ClockFace clock) {}

    HoverLabels(LumiViewPlugin plugin, PlacedItems placedItems) {
        this(plugin, placedItems, PacketHolograms.INSTANCE);
    }

    HoverLabels(LumiViewPlugin plugin, PlacedItems placedItems, PacketHolograms.Sender sender) {
        this.plugin = plugin;
        this.placedItems = placedItems;
        this.sender = sender;
    }

    void refresh() {
        presentations.refresh();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Target target = player.isDead() || !HologramGroup.HOVER.visibleTo(player) ? null : target(player);
            update(player, target);
        }
    }

    private Target target(Player player) {
        Location eye = player.getEyeLocation();
        Vector start = eye.toVector(), direction = eye.getDirection();
        double range = loadedRange(eye, direction);
        if (range <= 0) return null;
        RayTraceResult blockHit = eye.getWorld().rayTraceBlocks(eye, direction, range, FluidCollisionMode.NEVER, false);
        double obstruction = blockHit == null ? range : blockHit.getHitPosition().distance(start);
        Target nearest = null;
        boolean inspect = player.isSneaking();
        boolean traceEntities = inspect || placedItems != null && placedItems.hasNearbyHitboxes(eye, range);
        RayTraceResult entityHit = !traceEntities ? null
                : eye.getWorld().rayTraceEntities(eye, direction, range, 0, entity -> {
                    boolean target = switch (entity) {
                        case Player owner -> inspect && presentations.sample(owner, player) != null;
                        case ItemFrame frame -> inspect && frame.isVisible();
                        case ArmorStand stand -> inspect && !stand.isMarker() && stand.isVisible() && stand.isValid();
                        case Interaction hitbox -> placedItems != null && placedItems.isHitbox(hitbox);
                        default -> false;
                    };
                    return target && entity.isTrackedBy(player) && player.canSee(entity);
                });
        if (entityHit != null && entityHit.getHitEntity() != null) {
            double distance = entityHit.getHitPosition().distance(start);
            if (visible(distance, obstruction)) {
                if (entityHit.getHitEntity() instanceof Player owner) {
                    ItemStack item = presentations.sample(owner, player);
                    Location point = owner.getLocation().add(0, owner.getHeight() + .45, 0);
                    if (item != null && player.isChunkSent(Chunk.getChunkKey(point))) nearest = new Target(point, item, distance);
                } else if (entityHit.getHitEntity() instanceof ItemFrame frame) {
                    nearest = frameTarget(frame, distance);
                } else if (entityHit.getHitEntity() instanceof ArmorStand stand) {
                    nearest = standTarget(stand, entityHit.getHitPosition().getY(), distance);
                } else if (placedItems != null) {
                    PlacedItems.HoverTarget placed = placedItems.hoverTarget(entityHit.getHitEntity());
                    if (placed != null) nearest = new Target(placed.location(), placed.item(), distance, placed.books());
                }
            }
        }

        // A straight ray cannot re-enter a block. Reuse one block location across samples.
        // Include the first sample past a hit so the ray can enter the hit shelf.
        Location location = new Location(eye.getWorld(), 0, 0, 0);
        for (double step = 0; step <= range && visible(step - .125, obstruction); step += .125) {
            int x = Location.locToBlock(start.getX() + direction.getX() * step);
            int y = Location.locToBlock(start.getY() + direction.getY() * step);
            int z = Location.locToBlock(start.getZ() + direction.getZ() * step);
            if (step > 0 && x == location.getX() && y == location.getY() && z == location.getZ()) continue;
            location.set(x, y, z);
            var block = location.getBlock();
            if (!ShelfUpdates.isShelf(block.getType())
                    || !player.isChunkSent(Chunk.getChunkKey(x >> 4, z >> 4))
                    || !(block.getState(false) instanceof Shelf shelf)
                    || !(shelf.getBlockData() instanceof org.bukkit.block.data.type.Shelf data)) continue;
            RayTraceResult hit = shelf.getBlock().getBoundingBox().rayTrace(start, direction, range);
            if (hit == null || hit.getHitBlockFace() != data.getFacing()) continue;
            double distance = hit.getHitPosition().distance(start);
            boolean sameShelf = blockHit != null && shelf.getBlock().equals(blockHit.getHitBlock());
            if ((!sameShelf && !visible(distance, obstruction)) || nearest != null && distance >= nearest.distance()) continue;
            Vector local = hit.getHitPosition().clone().subtract(location.toVector());
            int slot = shelfSlot(data.getFacing(), local);
            if (slot < 0) continue;
            PreviewItems.Stock stock = plugin.shelfStock(player, shelf, slot);
            if (stock == null) continue;
            Location anchor = ShelfUpdates.slotAnchor(location, data.getFacing(), slot);
            nearest = new Target(anchor, stock.item(), distance, 0, stock.total());
        }
        if (blockHit != null && (nearest == null || obstruction < nearest.distance())) {
            Block block = blockHit.getHitBlock();
            if (block != null && block.getType() == Material.CHISELED_BOOKSHELF) {
                return bookshelfTarget(player, block, blockHit, obstruction);
            }
        }
        return nearest;
    }

    static double loadedRange(Location eye, Vector direction) {
        return Sightline.loadedRange(eye, direction, RANGE, null);
    }

    static boolean visible(double distance, double obstruction) { return distance <= obstruction + .025; }

    private static Target frameTarget(ItemFrame frame, double distance) {
        ItemStack item = frame.getItem();
        if (item.isEmpty()) return null;
        BlockFace face = frame.getFacing();
        Location anchor = frame.getLocation().add(face.getDirection().multiply(.3));
        if (face.getModY() == 0) anchor.add(0, .45, 0);
        return new Target(anchor, item, distance);
    }

    private static Target standTarget(ArmorStand stand, double hitY, double distance) {
        Location base = stand.getLocation();
        double height = stand.getHeight();
        if (height <= 0) return null;
        // Normalize to the vanilla stand height so both age and attribute scaling apply.
        double y = (hitY - base.getY()) * 1.975f / height;
        ItemStack item = equipmentAt(stand, y);
        return item == null || item.isEmpty() ? null : new Target(base.add(0, height + .18, 0), item, distance);
    }

    private static ItemStack equipmentAt(ArmorStand stand, double y) {
        // Vanilla hit regions overlap. An occupied foot or chest slot wins over leggings.
        boolean small = stand.isSmall();
        if (y >= .1 && y < (small ? .9 : .55)) {
            ItemStack boots = stand.getItem(EquipmentSlot.FEET);
            if (!boots.isEmpty()) return boots;
        }
        if (y >= (small ? 1.2 : .9) && y < (small ? 1.9 : 1.6)) {
            ItemStack chest = stand.getItem(EquipmentSlot.CHEST);
            if (!chest.isEmpty()) return chest;
        }
        if (y >= .4 && y < (small ? 1.4 : 1.2)) {
            ItemStack legs = stand.getItem(EquipmentSlot.LEGS);
            if (!legs.isEmpty()) return legs;
        }
        if (y >= 1.6) {
            ItemStack head = stand.getItem(EquipmentSlot.HEAD);
            if (!head.isEmpty()) return head;
        }
        if (!stand.hasArms()) return null;
        ItemStack item = stand.getItem(EquipmentSlot.HAND);
        return item.isEmpty() ? stand.getItem(EquipmentSlot.OFF_HAND) : item;
    }

    static int shelfSlot(BlockFace facing, Vector hit) {
        if (hit.getY() < .15 || hit.getY() > .85) return -1;
        double horizontal = switch (facing) {
            case NORTH -> 1 - hit.getX();
            case SOUTH -> hit.getX();
            case EAST -> 1 - hit.getZ();
            case WEST -> hit.getZ();
            default -> -1;
        };
        // Paper converts the face coordinate to a float before dividing it into thirds.
        // A double just below a divider can therefore belong to the slot on the right.
        return horizontal < 0 || horizontal > 1 ? -1 : Math.min(2, (int) ((float) horizontal / (1f / 3)));
    }

    private static Target bookshelfTarget(Player player, Block block, RayTraceResult hit, double distance) {
        var selected = BookReading.slot(player, block, hit, null);
        if (selected == null) return null;
        int slot = selected.index();
        BlockFace face = hit.getHitBlockFace();
        double offset = (slot % 3 - 1) / 3.0;
        Location anchor = block.getLocation().add(.5, slot < 3 ? .93 : .43, .5)
                .add(face.getDirection().multiply(.58))
                .add(face.getModZ() * offset, 0, -face.getModX() * offset);
        return new Target(anchor, selected.book(), distance);
    }

    static Component text(ItemStack item, Player player) {
        List<Component> lines = item.computeTooltipLines(TOOLTIP, player);
        if (lines.isEmpty()) return item.effectiveName();
        Component result = Component.empty();
        int count = Math.min(lines.size(), 6);
        for (int index = 0; index < count; index++) {
            if (index > 0) result = result.append(Component.newline());
            result = result.append(lines.get(index));
        }
        if (lines.size() > count) result = result.append(Component.newline()).append(Component.text("…"));
        return result;
    }

    // Let Paper honor hidden damage components. Never include the other debug lines.
    static Component durability(ItemStack item, Player player) {
        for (Component line : item.computeTooltipLines(ADVANCED, player).reversed()) {
            if (line instanceof TranslatableComponent translated && translated.key().equals("item.durability")) {
                return line;
            }
        }
        return null;
    }

    static Component text(Target target, Player player) {
        ItemStack item = target.item();
        var meta = item.hasItemMeta() ? item.getItemMeta() : null;
        if (meta != null && meta.isHideTooltip()) return null;
        Component tooltip = text(item, player);
        if (meta instanceof Damageable gear && gear.hasDamage() && !gear.isUnbreakable()) {
            Component line = durability(item, player);
            if (line != null) tooltip = tooltip.append(Component.newline()).append(line);
        }
        if (target.stored() > 0) {
            return tooltip.append(Component.newline()).append(Component.text(target.stored() + " stored", NamedTextColor.GRAY));
        }
        if (target.books() == 0) return tooltip;
        return tooltip.append(Component.newline()).append(Component.text(
                target.books() + (target.books() == 1 ? " book" : " books") + " · top book",
                NamedTextColor.GRAY));
    }

    void update(Player player, Target target) {
        UUID id = player.getUniqueId();
        Label label = labels.get(id);
        if (target == null) { remove(player); return; }
        if (label != null && !label.location().getWorld().equals(target.location().getWorld())) {
            remove(player);
            label = null;
        }
        boolean changed = label == null || !PacketHolograms.sameStack(label.item(), target.item())
                || label.books() != target.books() || label.stored() != target.stored();
        Component tooltip = changed ? text(target, player) : label.tooltip();
        if (tooltip == null) { remove(player); return; }
        ClockFace clock = target.item().getType() == Material.CLOCK ? ClockFace.read(target.location().getWorld()) : null;
        boolean update = changed || !Objects.equals(clock, label.clock());
        boolean moved = label == null || label.location().distanceSquared(target.location()) > .0001;
        if (!update && !moved) return;

        int entityId = label == null ? sender.nextEntityId() : label.entityId();
        Location point = moved ? target.location().clone() : label.location();
        if (label != null && moved) sender.teleport(player, entityId, point);
        if (update) {
            Component text = clock == null ? tooltip : tooltip.append(Component.newline()).append(clock.line());
            if (label == null) {
                sender.spawnText(player, entityId, UUID.randomUUID(), point, text,
                        BACKGROUND_ARGB, 0f, .4f, Display.Billboard.CENTER);
            } else {
                sender.updateText(player, entityId, text);
            }
        }
        ItemStack item = changed ? target.item().clone() : label.item();
        labels.put(id, new Label(entityId, point, item, target.books(), target.stored(), tooltip, clock));
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) { forget(event.getPlayer()); }

    @EventHandler
    public void changeWorld(PlayerChangedWorldEvent event) { forget(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlotChange(PlayerItemHeldEvent event) { presentations.stop(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) { presentations.stop(event.getEntity()); }

    private void forget(Player player) {
        labels.remove(player.getUniqueId());
        presentations.stop(player);
    }

    private void remove(Player player) {
        Label label = labels.remove(player.getUniqueId());
        if (label != null) sender.destroy(player, label.entityId());
    }

    void disable() {
        presentations.clear();
        for (UUID id : List.copyOf(labels.keySet())) {
            Label label = labels.remove(id);
            Player player = Bukkit.getPlayer(id);
            if (label != null && player != null) sender.destroy(player, label.entityId());
        }
    }
}
