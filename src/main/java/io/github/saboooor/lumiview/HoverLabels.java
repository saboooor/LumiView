package io.github.saboooor.lumiview;

import io.papermc.paper.inventory.tooltip.TooltipContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslationArgument;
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
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** A single private client-side hologram per viewer, refreshed while their crosshair points at an item. */
final class HoverLabels implements Listener {
    static final double RANGE = 5;
    static final int PERIOD = 2;
    static final int BACKGROUND_ARGB = Color.fromARGB(160, 0, 0, 0).asARGB();
    private static final TooltipContext TOOLTIP = TooltipContext.create();
    private final LumiViewPlugin plugin;
    private final PlacedItems placedItems;
    private final PacketHolograms.Sender sender;
    private final Map<UUID, Label> labels = new HashMap<>();
    final ItemPresentations presentations = new ItemPresentations();

    record Target(Location location, ItemStack item, double distance, int books, long stored,
                  ItemPresentations.Presentation presentation) {
        Target(Location location, ItemPresentations.Presentation presentation, double distance) {
            // The original book is only for checking that the presenter still holds it.
            this(location, presentation.list() == null ? presentation.sample() : null, distance, 0, 0, presentation);
        }
        Target(Location location, ItemStack item, double distance, int books, long stored) {
            this(location, item, distance, books, stored, null);
        }
        Target(Location location, ItemStack item, double distance) { this(location, item, distance, 0, 0); }
        Target(Location location, ItemStack item, double distance, int books) { this(location, item, distance, books, 0); }
        Material wanted() { return presentation == null ? null : presentation.wanted(); }
        int requested() { return presentation == null ? 0 : presentation.requested(); }
        int replyGoal() { return presentation == null ? 0 : presentation.replyGoal(); }
    }
    private record Label(int entityId, Location location, ItemStack item, int books, long stored, Material wanted, int replyGoal,
                         Component tooltip, ClockFace clock, ItemPresentations.Supplies supplies) {
        boolean matches(Target target) {
            if (item == null || target.item() == null) return item == target.item() && wanted == target.wanted();
            return books == target.books() && stored == target.stored() && replyGoal == target.replyGoal()
                    && PacketHolograms.sameStack(item, target.item());
        }
    }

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
        double range = Sightline.loadedRange(eye, direction, RANGE, player);
        if (range <= 0) return null;
        // Paper visits non-air blocks before testing their shapes. A ray can enter the shelf's
        // open front without touching its backing. Keep every candidate and preserve collisions.
        List<Block> shelves = new ArrayList<>();
        RayTraceResult blockHit = eye.getWorld().rayTraceBlocks(eye, direction, range, FluidCollisionMode.NEVER, false, block -> {
            if (ShelfUpdates.isShelf(block.getType())) shelves.add(block);
            return true;
        });
        double obstruction = blockHit == null ? range : blockHit.getHitPosition().distance(start);
        Target nearest = null;
        boolean inspect = player.isSneaking();
        boolean traceEntities = inspect || placedItems != null && placedItems.hasNearbyHitboxes(eye, range);
        RayTraceResult entityHit = !traceEntities ? null
                : eye.getWorld().rayTraceEntities(eye, direction, range, 0, entity -> {
                    boolean target = switch (entity) {
                        case Player owner -> inspect && presentations.offer(owner, player) != null;
                        case ItemFrame frame -> inspect && frame.isVisible();
                        case ArmorStand stand -> inspect && !stand.isMarker() && stand.isVisible() && stand.isValid();
                        case Interaction hitbox -> placedItems != null && placedItems.isHitbox(hitbox);
                        default -> false;
                    };
                    return target && Sightline.tracked(player, entity);
                });
        if (entityHit != null && entityHit.getHitEntity() != null) {
            double distance = entityHit.getHitPosition().distance(start);
            if (visible(distance, obstruction)) {
                if (entityHit.getHitEntity() instanceof Player owner) {
                    var offer = presentations.offer(owner, player);
                    Location point = owner.getLocation().add(0, owner.getHeight() + .45, 0);
                    if (offer != null && player.isChunkSent(Chunk.getChunkKey(point))) {
                        nearest = new Target(point, offer, distance);
                    }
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

        for (Block block : shelves) {
            Location location = block.getLocation();
            if (!player.isChunkSent(Chunk.getChunkKey(location))
                    || !(block.getState(false) instanceof Shelf shelf)
                    || !(shelf.getBlockData() instanceof org.bukkit.block.data.type.Shelf data)) continue;
            RayTraceResult hit = block.getBoundingBox().rayTrace(start, direction, range);
            if (hit == null || hit.getHitBlockFace() != data.getFacing()) continue;
            double distance = hit.getHitPosition().distance(start);
            boolean sameShelf = blockHit != null && block.equals(blockHit.getHitBlock());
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
        if (ItemComponents.hidesName(item)) return null;
        var cover = BookReading.filteredCover(item, ItemComponents.writtenBook(item));
        List<Component> lines = item.computeTooltipLines(TOOLTIP, player);
        if (lines.isEmpty()) return cover == null ? item.effectiveName() : cover;
        Component result = Component.empty();
        int count = Math.min(lines.size(), 6);
        for (int index = 0; index < count; index++) {
            if (index > 0) result = result.append(Component.newline());
            // The native name line can include a signed book's unfiltered title.
            result = result.append(index == 0 && cover != null ? cover : lines.get(index));
        }
        if (lines.size() > count) result = result.append(Component.newline()).append(Component.text("…"));
        return result;
    }

    static Component text(Target target, Player player) {
        if (target.presentation() != null && target.presentation().list() != null) {
            return Component.text("Private supply list\nBook and quill · Empty offhand\nPress sneak for a copy", NamedTextColor.AQUA);
        }
        if (target.wanted() != null) return Component.text("Looking for · ", NamedTextColor.AQUA)
                .append(Component.translatable(target.wanted(), NamedTextColor.WHITE));
        ItemStack item = target.item();
        Component tooltip = text(item, player);
        if (tooltip == null) return null;
        var wear = ItemComponents.wear(item);
        if (wear != null) {
            tooltip = tooltip.appendNewline().append(Component.translatable("item.durability",
                    TranslationArgument.numeric(wear.remaining()), TranslationArgument.numeric(wear.maximum())));
        }
        if (target.replyGoal() > 0) return tooltip.appendNewline().append(target.presentation().offered());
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
        boolean changed = label == null || !label.matches(target);
        Component tooltip = changed ? text(target, player) : label.tooltip();
        if (tooltip == null) { remove(player); return; }
        Material type = target.item() == null ? target.wanted() : target.item().getType();
        ClockFace clock = target.wanted() == null && type == Material.CLOCK ? ClockFace.read(target.location().getWorld()) : null;
        var supplies = presentations.supplies(player, type, target.requested(), changed ? null : label.supplies());
        boolean update = changed || !Objects.equals(clock, label.clock()) || !Objects.equals(supplies, label.supplies());
        boolean moved = label == null || label.location().distanceSquared(target.location()) > .0001;
        if (!update && !moved) return;

        int entityId = label == null ? sender.nextEntityId() : label.entityId();
        Location point = moved ? target.location().clone() : label.location();
        if (label != null && moved) sender.teleport(player, entityId, point);
        if (update) {
            Component text = clock == null ? tooltip : tooltip.append(Component.newline()).append(clock.line());
            if (supplies != null) text = text.appendNewline().append(supplies.line());
            if (label == null) {
                sender.spawnText(player, entityId, UUID.randomUUID(), point, text,
                        BACKGROUND_ARGB, 0f, .4f, Display.Billboard.CENTER);
            } else {
                sender.updateText(player, entityId, text);
            }
        }
        ItemStack item = target.item();
        if (item != null) item = changed ? item.clone() : label.item();
        labels.put(id, new Label(entityId, point, item, target.books(), target.stored(), target.wanted(), target.replyGoal(),
                tooltip, clock, supplies));
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) { forget(event.getPlayer()); }

    @EventHandler
    public void changeWorld(PlayerChangedWorldEvent event) { forget(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlotChange(PlayerItemHeldEvent event) { presentations.stop(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) { presentations.forget(event.getEntity()); }

    private void forget(Player player) {
        labels.remove(player.getUniqueId());
        presentations.forget(player);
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
