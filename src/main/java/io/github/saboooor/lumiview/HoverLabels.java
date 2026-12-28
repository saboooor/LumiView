package io.github.saboooor.lumiview;

import io.papermc.paper.inventory.tooltip.TooltipContext;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.block.Shelf;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** A single private client-side hologram per viewer, refreshed while their crosshair points at an item. */
final class HoverLabels implements Listener {
    static final double RANGE = 5;
    static final int BACKGROUND_ARGB = Color.fromARGB(160, 0, 0, 0).asARGB();
    private static final TooltipContext TOOLTIP = TooltipContext.create();
    private final LumiViewPlugin plugin;
    private final PlacedItems placedItems;
    private final PacketHolograms.Sender sender;
    private final Map<UUID, Label> labels = new HashMap<>();

    record Target(Location location, ItemStack item, double distance, int books, long stored) {
        Target(Location location, ItemStack item, double distance) { this(location, item, distance, 0, 0); }
        Target(Location location, ItemStack item, double distance, int books) { this(location, item, distance, books, 0); }
    }
    private record Label(int entityId, Location location, ItemStack item, int books, long stored) {}

    HoverLabels(LumiViewPlugin plugin, PlacedItems placedItems) {
        this(plugin, placedItems, PacketHolograms.INSTANCE);
    }

    HoverLabels(LumiViewPlugin plugin, PlacedItems placedItems, PacketHolograms.Sender sender) {
        this.plugin = plugin;
        this.placedItems = placedItems;
        this.sender = sender;
    }

    void refresh() {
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
                if (entityHit.getHitEntity() instanceof ItemFrame frame) {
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
            if (block.isEmpty() || !(block.getState(false) instanceof Shelf shelf)
                    || !(shelf.getBlockData() instanceof org.bukkit.block.data.type.Shelf data)) continue;
            RayTraceResult hit = shelf.getBlock().getBoundingBox().rayTrace(start, direction, range);
            if (hit == null || hit.getHitBlockFace() != data.getFacing()) continue;
            double distance = hit.getHitPosition().distance(start);
            boolean sameShelf = blockHit != null && shelf.getBlock().equals(blockHit.getHitBlock());
            if ((!sameShelf && !visible(distance, obstruction)) || nearest != null && distance >= nearest.distance()) continue;
            Vector local = hit.getHitPosition().clone().subtract(location.toVector());
            int slot = shelfSlot(data.getFacing(), local);
            if (slot < 0 || !player.isChunkSent(Chunk.getChunkKey(x >> 4, z >> 4))) continue;
            PreviewItems.Stock stock = plugin.shelfStock(shelf, slot);
            if (stock == null) continue;
            double horizontalOffset = (slot - 1) / 3.0;
            Location anchor = location.clone().add(.5, .78, .5)
                    .add(data.getFacing().getDirection().multiply(.3))
                    .add(data.getFacing().getModZ() * horizontalOffset, 0,
                            -data.getFacing().getModX() * horizontalOffset);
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

    // Clip both ray traces and the shelf samples before the first unloaded column.
    static double loadedRange(Location eye, Vector direction) {
        int chunkX = eye.getBlockX() >> 4, chunkZ = eye.getBlockZ() >> 4;
        var world = eye.getWorld();
        if (!world.isChunkLoaded(chunkX, chunkZ)) return 0;
        double dx = direction.getX(), dz = direction.getZ();
        double nextX = boundary(eye.getX(), chunkX, dx);
        double nextZ = boundary(eye.getZ(), chunkZ, dz);
        while (Math.min(nextX, nextZ) <= RANGE) {
            double distance = Math.min(nextX, nextZ);
            // A voxel trace can visit either side of an exact corner before the diagonal.
            if (nextX == nextZ && (!world.isChunkLoaded(chunkX + (dx > 0 ? 1 : -1), chunkZ)
                    || !world.isChunkLoaded(chunkX, chunkZ + (dz > 0 ? 1 : -1)))) {
                return Math.max(0, distance - .001);
            }
            if (nextX == distance) {
                chunkX += dx > 0 ? 1 : -1;
                nextX += 16 / Math.abs(dx);
            }
            if (nextZ == distance) {
                chunkZ += dz > 0 ? 1 : -1;
                nextZ += 16 / Math.abs(dz);
            }
            if (!world.isChunkLoaded(chunkX, chunkZ)) return Math.max(0, distance - .001);
        }
        return RANGE;
    }

    private static double boundary(double coordinate, int chunk, double direction) {
        if (direction == 0) return Double.POSITIVE_INFINITY;
        double edge = (chunk + (direction > 0 ? 1 : 0)) * 16.0;
        return (edge - coordinate) / direction;
    }

    static boolean visible(double distance, double obstruction) { return distance <= obstruction + .025; }

    private static Target frameTarget(ItemFrame frame, double distance) {
        ItemStack item = frame.getItem();
        if (item.isEmpty() || item.hasItemMeta() && item.getItemMeta().isHideTooltip()) return null;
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
        return horizontal < 0 || horizontal > 1 ? -1 : Math.min(2, (int) (horizontal * 3));
    }

    private static Target bookshelfTarget(Player player, Block block, RayTraceResult hit, double distance) {
        if (!player.isChunkSent(Chunk.getChunkKey(block.getX() >> 4, block.getZ() >> 4))
                || !(block.getBlockData() instanceof org.bukkit.block.data.type.ChiseledBookshelf data)
                || hit.getHitBlockFace() != data.getFacing()
                || !(block.getState(false) instanceof ChiseledBookshelf books)) return null;
        Location base = block.getLocation();
        int slot = books.getSlot(hit.getHitPosition().subtract(base.toVector()));
        if (slot < 0 || slot >= 6 || !data.isSlotOccupied(slot)) return null;
        ItemStack book = books.getInventory().getItem(slot);
        if (book == null || book.isEmpty() || book.hasItemMeta() && book.getItemMeta().isHideTooltip()) return null;
        BlockFace face = data.getFacing();
        double offset = (slot % 3 - 1) / 3.0;
        Location anchor = base.clone().add(.5, slot < 3 ? .93 : .43, .5)
                .add(face.getDirection().multiply(.58))
                .add(face.getModZ() * offset, 0, -face.getModX() * offset);
        return new Target(anchor, book, distance);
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

    static Component text(Target target, Player player) {
        Component tooltip = text(target.item(), player);
        if (target.stored() > 0) {
            return tooltip.append(Component.newline()).append(Component.text(target.stored() + " stored", NamedTextColor.GRAY));
        }
        if (target.books() == 0) return tooltip;
        return tooltip.append(Component.newline()).append(Component.text(
                target.books() + (target.books() == 1 ? " book" : " books") + " · top book",
                NamedTextColor.GRAY));
    }

    private static boolean hidden(ItemStack item) {
        // A hidden tooltip must not fall back to a name or reveal a pile count.
        return item.hasItemMeta() && item.getItemMeta().isHideTooltip();
    }

    void update(Player player, Target target) {
        UUID id = player.getUniqueId();
        Label label = labels.get(id);
        if (target == null) { remove(player); return; }
        if (label != null && !label.location().getWorld().equals(target.location().getWorld())) {
            remove(player);
            label = null;
        }
        if (label == null) {
            if (hidden(target.item())) return;
            int entityId = sender.nextEntityId();
            sender.spawnText(player, entityId, UUID.randomUUID(), target.location(), text(target, player),
                    BACKGROUND_ARGB, 0f, .4f, Display.Billboard.CENTER);
            labels.put(id, new Label(entityId, target.location().clone(), target.item().clone(), target.books(), target.stored()));
        } else {
            Location location = label.location();
            boolean moved = location.distanceSquared(target.location()) > .0001;
            ItemStack item = label.item();
            boolean textChanged = !PacketHolograms.sameStack(item, target.item())
                    || label.books() != target.books() || label.stored() != target.stored();
            if (textChanged) {
                // Check only changed metadata, before sending the new position.
                if (hidden(target.item())) {
                    remove(player);
                    return;
                }
            }
            if (moved) {
                sender.teleport(player, label.entityId(), target.location());
                location = target.location().clone();
            }
            if (textChanged) {
                sender.updateText(player, label.entityId(), text(target, player));
                item = target.item().clone();
            }
            if (moved || textChanged) labels.put(id, new Label(label.entityId(), location, item, target.books(), target.stored()));
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) { labels.remove(event.getPlayer().getUniqueId()); }

    @EventHandler
    public void changeWorld(PlayerChangedWorldEvent event) { labels.remove(event.getPlayer().getUniqueId()); }

    private void remove(Player player) {
        Label label = labels.remove(player.getUniqueId());
        if (label != null) sender.destroy(player, label.entityId());
    }

    void disable() {
        for (UUID id : List.copyOf(labels.keySet())) {
            Label label = labels.remove(id);
            Player player = Bukkit.getPlayer(id);
            if (label != null && player != null) sender.destroy(player, label.entityId());
        }
    }
}
