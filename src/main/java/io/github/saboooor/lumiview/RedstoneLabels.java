package io.github.saboooor.lumiview;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.ChiseledBookshelf;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.block.SculkSensor;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.Powerable;
import org.bukkit.block.data.Rail;
import org.bukkit.block.data.type.Beehive;
import org.bukkit.block.data.type.Comparator;
import org.bukkit.block.data.type.CopperBulb;
import org.bukkit.block.data.type.Crafter;
import org.bukkit.block.data.type.DaylightDetector;
import org.bukkit.block.data.type.Dispenser;
import org.bukkit.block.data.type.EndPortalFrame;
import org.bukkit.block.data.type.Hopper;
import org.bukkit.block.data.type.NoteBlock;
import org.bukkit.block.data.type.Observer;
import org.bukkit.block.data.type.Piston;
import org.bukkit.block.data.type.RedstoneWire;
import org.bukkit.block.data.type.Repeater;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Feedback for manual adjustments and private, read-only circuit checks. */
final class RedstoneLabels implements Listener, SneakInspections.Tool {
    private final LumiViewPlugin plugin;
    private final ActivityLabels labels;
    private final PulseMeter meter;

    RedstoneLabels(LumiViewPlugin plugin, ActivityLabels labels) {
        this.plugin = plugin;
        this.labels = labels;
        this.meter = new PulseMeter(plugin);
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        if (type != Material.REDSTONE_TORCH) {
            if (!FlatItemModel.isDisc(type) || player.getInventory().getItemInOffHand().getType() != Material.REDSTONE_TORCH) return;
            var eye = player.getEyeLocation();
            var hit = Sightline.block(player, eye, 6);
            if (hit == null) return;
            Component reading = discSignal(held);
            if (reading != null) labels.showInspection(player, Sightline.label(eye, hit), reading);
            return;
        }
        var eye = player.getEyeLocation();
        var hit = Sightline.trace(player, eye, 6, ItemFrame.class);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof ItemFrame frame) {
            if (!frame.isVisible()) return;
            labels.showInspection(player, Sightline.label(frame), frameSignal(frame));
            return;
        }
        var block = hit.getHitBlock();
        var data = block.getBlockData();
        if (PulseMeter.supports(data)) meter.toggle(player, held, block, data);
        Component text = reading(block, data, player);
        if (text == null) return;
        var point = Sightline.label(eye, hit);
        labels.showInspection(player, point, text);
    }

    static Component frameSignal(ItemFrame frame) {
        // Bukkit rotations follow the eight clockwise steps used by the comparator.
        int signal = frame.getItem().isEmpty() ? 0 : frame.getRotation().ordinal() + 1;
        return Component.text("Frame signal · " + signal + (frame.isFixed() ? " · Fixed" : ""), NamedTextColor.RED);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAdjust(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.useInteractedBlock() == Event.Result.DENY) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        if (event.getMaterial() == Material.COMPASS && event.getPlayer().isSneaking()) {
            if (event.useItemInHand() == Event.Result.DENY || plugin.isContainerCheck(event)) return;
            Location base = block.getLocation();
            if (!ActivityLabels.canInspect(event.getPlayer(), base)) return;
            Component text = reading(block);
            if (text != null) labels.showPrivateText(event.getPlayer(), base.clone().add(.5, 1.1, .5), text, 40);
            return;
        }
        Material type = block.getType();
        if (type != Material.REPEATER && type != Material.COMPARATOR
                && type != Material.LEVER && type != Material.DAYLIGHT_DETECTOR) return;
        String before = setting(block.getBlockData());
        if (before == null) return;
        Location key = block.getLocation();
        // The click precedes vanilla's update and may instead place a block while sneaking.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!key.isWorldLoaded() || !key.isChunkLoaded() || block.getType() != type) return;
            String after = setting(block.getBlockData());
            if (after == null || before.equals(after)) return;
            double height = type == Material.LEVER ? 1.0 : .55;
            labels.showText(key, key.clone().add(.5, height, .5), Component.text(after, NamedTextColor.RED), 30);
        });
    }

    static Component reading(Block block) {
        return reading(block, block.getBlockData(), null);
    }

    private static Component reading(Block block, BlockData data, Player viewer) {
        if (data instanceof Rail rail) {
            var route = RailReading.of(rail.getShape());
            if (viewer != null) route.trace(viewer, block.getLocation());
            return route.text(rail);
        }
        if (data instanceof org.bukkit.block.data.type.Jukebox state) {
            if (!state.hasRecord()) return Component.text("Empty\nComparator output · 0/15", NamedTextColor.RED);
            if (!(block.getState(false) instanceof Jukebox jukebox)) return null;
            ItemStack record = jukebox.getRecord();
            return record.isEmpty() ? null : discSignal(record);
        }
        String signal = signal(block, data);
        if (signal == null) return null;
        if (viewer != null) {
            if (data instanceof Directional diode && (data instanceof Repeater || data instanceof Comparator)) {
                signal += "\n" + CircuitTrace.diode(viewer, block.getLocation(), diode.getFacing());
            } else if (data instanceof RedstoneWire wire) {
                signal += "\n" + CircuitTrace.wire(viewer, block.getLocation(), wire);
            }
        }
        Component text = Component.text(signal, NamedTextColor.RED);
        if (data instanceof NoteBlock note) {
            return ActivityLabels.noteText(note.getInstrument(), note.getNote()).append(Component.newline()).append(text);
        }
        return text;
    }

    static Component discSignal(ItemStack disc) {
        var song = ItemComponents.disc(disc);
        if (song == null) return null;
        return Component.text("Disc length · " + ActivityLabels.duration(song.ticks())
                + "\nComparator output · " + song.signal() + "/15", NamedTextColor.RED);
    }

    static boolean supports(Material type, BlockData data) {
        return data instanceof Powerable || data instanceof AnaloguePowerable || data instanceof Piston || data instanceof Rail
                || data instanceof Hopper || data instanceof Dispenser || data instanceof Crafter || isLight(type)
                || type == Material.CHISELED_BOOKSHELF || type == Material.JUKEBOX || comparatorOutput(type, data) >= 0;
    }

    // Only use visible block properties. Never open a container to estimate its output.
    private static int comparatorOutput(Material type, BlockData data) {
        if (data instanceof Beehive hive) return hive.getHoneyLevel();
        if (FoodReading.isCake(type)) return FoodReading.slices(data) * 2;
        if (data instanceof EndPortalFrame frame) return frame.hasEye() ? 15 : 0;
        if (data instanceof RespawnAnchor anchor && anchor.getMaximumCharges() > 0) {
            return anchor.getCharges() * 15 / anchor.getMaximumCharges();
        }
        return switch (type) {
            case CAULDRON -> 0;
            case LAVA_CAULDRON -> 3;
            case COMPOSTER, WATER_CAULDRON, POWDER_SNOW_CAULDRON -> data instanceof Levelled fill ? fill.getLevel() : -1;
            default -> -1;
        };
    }

    private static boolean isLight(Material type) {
        return switch (type) {
            case REDSTONE_LAMP, REDSTONE_TORCH, REDSTONE_WALL_TORCH -> true;
            default -> false;
        };
    }

    private static String output(BlockFace face, String state) {
        return "Output · " + face.name().toLowerCase(Locale.ROOT) + "\n" + state;
    }

    private static String lecternSignal(Block block, boolean hasBook, String pulse) {
        if (!hasBook) return pulse + "\nComparator output · 0/15";
        if (!(block.getState(false) instanceof Lectern lectern)) return pulse;
        ItemStack book = lectern.getInventory().getItem(0);
        if (book == null || book.isEmpty() || ItemComponents.hidesName(book)) return pulse;
        int pages = BookReading.pageCount(book);
        int page = lectern.getPage();
        if (pages < 0 || page < 0 || page >= Math.max(1, pages)) return pulse;
        // Vanilla divides the zero-based page by the last page as a float before scaling.
        int output = pages <= 1 ? 15 : 1 + (int) (page / (float) (pages - 1) * 14);
        return pulse + "\nComparator output · " + output + "/15";
    }

    // Block#getBlockPower reports power from neighbours. Read the component itself.
    private static String signal(Block block, BlockData data) {
        if (data instanceof org.bukkit.block.data.type.ChiseledBookshelf) {
            if (!(block.getState(false) instanceof ChiseledBookshelf shelf)) return null;
            // The comparator remembers the last slot, including after the book is taken.
            int slot = shelf.getLastInteractedSlot();
            if (slot < -1 || slot >= BookReading.SHELF_SLOTS.size()) return null;
            String name = slot < 0 ? "None" : BookReading.SHELF_SLOTS.get(slot);
            return "Last slot · " + name + "\nComparator output · " + (slot + 1) + "/15";
        }
        if (data instanceof Hopper hopper) return output(hopper.getFacing(), hopper.isEnabled() ? "Enabled" : "Locked");
        if (data instanceof Dispenser dispenser) {
            return output(dispenser.getFacing(), dispenser.isTriggered() ? "Triggered" : "Untriggered");
        }
        if (data instanceof Crafter crafter) {
            BlockFace front = switch (crafter.getOrientation()) {
                case UP_EAST, UP_NORTH, UP_SOUTH, UP_WEST -> BlockFace.UP;
                case DOWN_EAST, DOWN_NORTH, DOWN_SOUTH, DOWN_WEST -> BlockFace.DOWN;
                case WEST_UP -> BlockFace.WEST;
                case EAST_UP -> BlockFace.EAST;
                case NORTH_UP -> BlockFace.NORTH;
                case SOUTH_UP -> BlockFace.SOUTH;
            };
            String trigger = crafter.isTriggered() ? "Triggered" : "Untriggered";
            return output(front, trigger + (crafter.isCrafting() ? " · Crafting" : ""));
        }
        if (data instanceof Piston piston) return piston.isExtended() ? "Extended" : "Retracted";
        if (data instanceof Lightable light && isLight(block.getType())) return light.isLit() ? "Lit" : "Unlit";
        if (data instanceof AnaloguePowerable analogue) {
            String signal = "Signal · " + analogue.getPower() + "/" + analogue.getMaximumPower();
            if (data instanceof DaylightDetector) return setting(data) + "\n" + signal;
            if (data instanceof org.bukkit.block.data.type.SculkSensor && block.getState(false) instanceof SculkSensor sensor) {
                int frequency = sensor.getLastVibrationFrequency();
                signal += "\nRange · " + sensor.getListenerRange() + " blocks";
                if (frequency > 0) signal += "\nLast frequency · " + frequency;
            }
            return signal;
        }
        if (!(data instanceof Powerable powerable)) {
            int output = comparatorOutput(block.getType(), data);
            return output >= 0 ? "Comparator output · " + output + "/15" : null;
        }
        String state = powerable.isPowered() ? "Powered" : "Unpowered";
        if (data instanceof org.bukkit.block.data.type.Lectern lectern) {
            return lecternSignal(block, lectern.hasBook(), state);
        }
        if (data instanceof Observer observer) {
            BlockFace face = observer.getFacing();
            return "Watches · " + face.name().toLowerCase(Locale.ROOT) + "\n" + output(face.getOppositeFace(), state);
        }
        if (data instanceof CopperBulb bulb) {
            boolean lit = bulb.isLit();
            return (lit ? "Lit" : "Unlit") + " · " + state + "\nComparator output · " + (lit ? 15 : 0) + "/15";
        }
        if (data instanceof Repeater repeater) {
            return setting(data) + "\n" + state + (repeater.isLocked() ? " · Locked" : " · Unlocked");
        }
        if (data instanceof Comparator) return setting(data) + "\n" + state;
        return state;
    }

    static String setting(BlockData data) {
        return switch (data) {
            case Repeater repeater -> {
                int delay = repeater.getDelay();
                yield "Delay · " + delay + (delay == 1 ? " redstone tick" : " redstone ticks");
            }
            case Comparator comparator -> comparator.getMode() == Comparator.Mode.SUBTRACT
                    ? "Comparator · Subtract" : "Comparator · Compare";
            case DaylightDetector sensor -> sensor.isInverted() ? "Sensor · Inverted" : "Sensor · Normal";
            case Switch lever -> lever.isPowered() ? "Lever · On" : "Lever · Off";
            default -> null;
        };
    }
}
