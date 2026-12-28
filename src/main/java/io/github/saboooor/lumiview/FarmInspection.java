package io.github.saboooor.lumiview;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.Fluid;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Hatchable;
import org.bukkit.block.data.type.CaveVinesPlant;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.block.data.type.PitcherCrop;
import org.bukkit.block.data.type.TurtleEgg;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Private readings for crops, hives, soil and eggs, plus irrigation planning. */
record FarmInspection(ActivityLabels labels) implements Listener, SneakInspections.Tool {
    private static final Component GROWN = Component.text("Fully grown", NamedTextColor.GREEN);
    private static final Component IRRIGATION = Component.text("Water here · 9 × 9", NamedTextColor.AQUA)
            .appendNewline().append(Component.text("Up to 80 crops on level ground", NamedTextColor.GREEN));
    private static final Component COVERAGE = Component.text("Water reach · 9 × 9", NamedTextColor.AQUA)
            .appendNewline().append(Component.text("Soil at this level or one below", NamedTextColor.GREEN));

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFarmInspect(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.hasItem()) return;
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (block == null || !player.isSneaking() || !HologramGroup.ACTIVITY.visibleTo(player)
                || !player.getInventory().getItemInOffHand().isEmpty()
                || !player.isChunkSent(Chunk.getChunkKey(block.getX() >> 4, block.getZ() >> 4))) return;
        Component text = text(block);
        if (text != null) labels.showInspection(player, block.getLocation().add(.5, 1.1, .5), text);
    }

    @Override
    public void inspect(Player player, ItemStack held) {
        Material type = held.getType();
        boolean hive = type == Material.GLASS_BOTTLE || type == Material.SHEARS;
        boolean water = type == Material.WATER_BUCKET || type == Material.BUCKET;
        if (!hive && !water && type != Material.BONE_MEAL) return;
        Location eye = player.getEyeLocation();
        var hit = water ? Sightline.blockOrFluid(player, eye, 6) : Sightline.block(player, eye, 6);
        if (hit == null) return;
        Block block = hit.getHitBlock();
        if (hive) {
            HiveReading.inspect(player, block);
            return;
        }
        if (water) {
            boolean planning = type == Material.WATER_BUCKET;
            boolean eligible = planning ? canPlanWater(block.getType(), block.getWorld()) : hasWater(block);
            if (!eligible) return;
            // A single water tile reaches four blocks in both horizontal axes.
            BlockOutline.draw(player, block.getLocation().add(-4, 1.05, -4), 9, 0, 9);
            labels.showInspection(player, Sightline.label(eye, hit), planning ? IRRIGATION : COVERAGE);
            return;
        }
        Component text = block.getType() == Material.COMPOSTER
                ? CompostReading.inspect(block, player.getInventory().getItemInOffHand()) : aimedText(block);
        if (text != null) labels.showInspection(player, Sightline.label(eye, hit), text);
    }

    static boolean hasWater(Block block) {
        var fluid = block.getWorld().getFluidData(block.getX(), block.getY(), block.getZ()).getFluidType();
        return fluid == Fluid.WATER || fluid == Fluid.FLOWING_WATER;
    }

    static boolean canPlanWater(Material type, World world) {
        return switch (type) {
            case FARMLAND, DIRT, DIRT_PATH, GRASS_BLOCK -> world.getEnvironment() != World.Environment.NETHER;
            default -> false;
        };
    }

    static Component aimedText(Block block) {
        // Empty-hand clicks would harvest these plants after the event and leave a stale reading.
        return switch (block.getType()) {
            case SWEET_BERRY_BUSH -> {
                if (!(block.getBlockData() instanceof Ageable bush)) yield null;
                int age = bush.getAge();
                String stage = age + "/" + bush.getMaximumAge();
                yield age >= 2 ? Component.text("Sweet berries · Ready " + stage, NamedTextColor.GREEN)
                        : Component.text("Sweet berries · Growing " + stage, NamedTextColor.GOLD);
            }
            case CAVE_VINES, CAVE_VINES_PLANT -> {
                if (!(block.getBlockData() instanceof CaveVinesPlant vine)) yield null;
                yield vine.hasBerries() ? Component.text("Glow berries · Ready", NamedTextColor.GREEN)
                        : Component.text("No glow berries", NamedTextColor.GOLD);
            }
            case TURTLE_EGG, SNIFFER_EGG -> eggText(block, true);
            default -> text(block);
        };
    }

    static Component text(Block block) {
        Material type = block.getType();
        return switch (type) {
            case FARMLAND -> moisture(block);
            case TURTLE_EGG, SNIFFER_EGG -> eggText(block, false);
            case TORCHFLOWER -> withSoil(block, GROWN);
            case ATTACHED_MELON_STEM, ATTACHED_PUMPKIN_STEM -> {
                if (!(block.getBlockData() instanceof Directional stem)) yield null;
                String fruit = type == Material.ATTACHED_MELON_STEM ? "Melon" : "Pumpkin";
                String direction = stem.getFacing().name().toLowerCase(Locale.ROOT);
                yield withSoil(block, Component.text(fruit + " to the " + direction, NamedTextColor.GREEN));
            }
            case WHEAT, CARROTS, POTATOES, BEETROOTS, MELON_STEM, PUMPKIN_STEM, NETHER_WART, COCOA,
                    TORCHFLOWER_CROP, PITCHER_CROP -> growth(block, type);
            default -> null;
        };
    }

    private static Component eggText(Block block, boolean inspectGround) {
        if (!(block.getBlockData() instanceof Hatchable egg)) return null;
        String name = "Sniffer egg";
        if (egg instanceof TurtleEgg turtles) {
            int count = turtles.getEggs();
            name = count + (count == 1 ? " turtle egg" : " turtle eggs");
        }
        // The last crack stage is still an egg. Hatch timing varies with server settings.
        String stage = " · Hatch stage " + (egg.getHatch() + 1) + "/" + (egg.getMaximumHatch() + 1);
        var status = Component.text(name, NamedTextColor.AQUA).append(Component.text(stage, NamedTextColor.GOLD));
        if (!inspectGround) return status;
        Material below = block.getY() > block.getWorld().getMinHeight()
                ? block.getRelative(BlockFace.DOWN).getType() : Material.AIR;
        boolean turtle = egg instanceof TurtleEgg;
        Boolean suitable = ItemComponents.hatchGround(below, turtle);
        if (suitable == null) return status;
        String ground = turtle ? (suitable ? "On sand" : "Needs sand to hatch")
                : (suitable ? "On hatch boost block" : "No hatch boost block");
        return status.appendNewline().append(Component.text(ground, suitable ? NamedTextColor.GREEN : NamedTextColor.GOLD));
    }

    private static Component growth(Block block, Material type) {
        if (!(block.getBlockData() instanceof Ageable crop)) return null;
        int age = crop.getAge(), maximum = crop.getMaximumAge();
        // The final step replaces the crop with a torchflower block.
        if (type == Material.TORCHFLOWER_CROP) maximum++;
        Component growth = age == maximum ? GROWN : Component.text("Growth " + age + "/" + maximum, NamedTextColor.GOLD);
        if (type == Material.COCOA || type == Material.NETHER_WART) return growth;
        if (crop instanceof PitcherCrop pitcher && pitcher.getHalf() == Bisected.Half.TOP) {
            if (block.getY() <= block.getWorld().getMinHeight()) return growth;
            block = block.getRelative(BlockFace.DOWN);
            if (block.getType() != Material.PITCHER_CROP) return growth;
        }
        return withSoil(block, growth);
    }

    private static Component withSoil(Block plant, Component growth) {
        if (plant.getY() <= plant.getWorld().getMinHeight()) return growth;
        Component soil = moisture(plant.getRelative(BlockFace.DOWN));
        return soil == null ? growth : growth.append(Component.text(" · ", NamedTextColor.GRAY)).append(soil);
    }

    private static Component moisture(Block block) {
        if (!(block.getBlockData() instanceof Farmland soil)) return null;
        int level = soil.getMoisture();
        return Component.text("Moisture " + level + "/" + soil.getMaximumMoisture(),
                level == 0 ? NamedTextColor.RED : NamedTextColor.AQUA);
    }
}
