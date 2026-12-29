package io.github.saboooor.lumiview;

import io.papermc.paper.entity.Leashable;
import io.papermc.paper.entity.SchoolableFish;
import io.papermc.paper.entity.Shearable;
import java.util.EnumSet;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractNautilus;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Armadillo;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Cat;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Goat;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Pig;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Player;
import org.bukkit.entity.Salmon;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Sniffer;
import org.bukkit.entity.Strider;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.Tadpole;
import org.bukkit.entity.TropicalFish;
import org.bukkit.entity.Turtle;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.ZombieHorse;
import org.bukkit.entity.ZombieVillager;

/** Match the visible target to guide topics without inspecting inventories or block entities. */
enum GuideTarget {
    SHELF, BOOKSHELF, DISPLAY, TURN, MOVE, CYCLE, SWAP, SIGNED_BOOK, SUPPLIES, DISCS, MENU, FRAME, STAND, PLAYER, TRADER, POT, BANNER, WAX,
    PLANT, SOIL, BERRIES, COMPOSTER, HIVE, ANIMAL, WOLF, CAT, HORSE, SHEEP, HARVEST, CAMPFIRE, FURNACE, BREWING, CIRCUIT, JUKEBOX, LECTERN,
    ANVIL, GRINDSTONE, ENCHANTING, CARTOGRAPHY, CRAFTING, BED, ANCHOR, BEACON, CONDUIT, PORTAL, CAKE, POTIONS, ARTIFACTS, DYES,
    ARCHAEOLOGY, ALLAY, RAIL, DIODE, WIRE, PULSE, CONTAINER_SIGNAL, CRAFTER, STONECUTTER, LEASH, ZOMBIE_VILLAGER, PIGLIN, SMITHING, TADPOLE, TROPICAL_FISH, SALMON, AXOLOTL, SCHOOL, RESCUE,
    SCAFFOLDING, TARGET, LIGHTNING_ROD, ARROWS, SNIFFER, DIG_SOIL, GOAT, RAM_BLOCK, MOOSHROOM, TURTLE, ARMADILLO, BEE,
    IRON_GOLEM, COPPER_GOLEM, PICKUP_CHEST, DROP_CHEST, FROG, MAGMA_CUBE, GOLEM_FRAME, SHEARABLE, SULFUR_CUBE, GROWTH,
    DRIED_GHAST, HAPPY_GHAST, PIG, STRIDER, BOAT_TRIP, CAMEL, NAUTILUS, PARROT, HORSE_ARMOR, DROP;

    static EnumSet<GuideTarget> at(Player viewer, PlacedItems placed) {
        var targets = EnumSet.noneOf(GuideTarget.class);
        if (viewer.isDead()) return targets;
        var hit = Sightline.trace(viewer, viewer.getEyeLocation(), 6, Entity.class);
        if (hit == null) return targets;
        if (hit.getHitBlock() != null) {
            classify(hit.getHitBlock(), targets);
            return targets;
        }
        if (BoatTrip.target(hit.getHitEntity()) && !(hit.getHitEntity() instanceof Player)) targets.add(BOAT_TRIP);
        if (hit.getHitEntity() instanceof Leashable) targets.add(LEASH);
        if (Aquarium.rescueTarget(hit.getHitEntity())) targets.add(RESCUE);
        if (hit.getHitEntity() instanceof SchoolableFish) targets.add(SCHOOL);
        if (hit.getHitEntity() instanceof Shearable) targets.add(SHEARABLE);
        if (AnimalGrowth.ageTarget(hit.getHitEntity())) targets.add(GROWTH);
        switch (hit.getHitEntity()) {
            case Interaction box when placed != null -> {
                PlacedStack display = placed.displayAt(box);
                if (display == null) break;
                targets.add(DISPLAY);
                if (placed.canMove(display)) targets.add(MOVE);
                if (display.canEdit(Material.STICK)) targets.add(TURN);
                if (display.canEdit(Material.FEATHER)) targets.add(CYCLE);
                if (display.canEdit(Material.BRUSH)) targets.add(SWAP);
                if (display.showsSupplies()) targets.add(SUPPLIES);
                if (display.discs()) targets.add(DISCS);
                if (display.artifacts()) targets.add(ARTIFACTS);
                if (display.dyes()) targets.add(DYES);
                if (display.arrows()) targets.add(ARROWS);
                if (display.foods()) targets.add(MENU);
                if (display.potions()) targets.add(POTIONS);
                if (display.books() && display.top().getType() == Material.WRITTEN_BOOK) targets.add(SIGNED_BOOK);
            }
            case ItemFrame frame when frame.isVisible() -> targets.add(FRAME);
            case Item item when item.isEmpty() -> targets.add(DROP);
            case ArmorStand stand when stand.isVisible() && !stand.isMarker() -> targets.add(STAND);
            case Player other when other.canSee(viewer) -> targets.add(PLAYER);
            case AbstractVillager trader -> targets.add(TRADER);
            case ZombieVillager zombie -> targets.add(ZOMBIE_VILLAGER);
            case PiglinAbstract piglin -> targets.add(PIGLIN);
            case Allay allay -> targets.add(ALLAY);
            case Tadpole tadpole -> targets.add(TADPOLE);
            case MagmaCube cube -> targets.add(MAGMA_CUBE);
            case SulfurCube cube -> targets.add(SULFUR_CUBE);
            case TropicalFish fish -> targets.add(TROPICAL_FISH);
            case Salmon salmon -> targets.add(SALMON);
            case IronGolem golem -> targets.add(IRON_GOLEM);
            case CopperGolem golem -> {
                targets.add(WAX);
                targets.add(COPPER_GOLEM);
            }
            case Animals animal -> {
                targets.add(ANIMAL);
                if (animal instanceof AbstractNautilus) targets.add(NAUTILUS);
                if (animal instanceof Armadillo) targets.add(ARMADILLO);
                if (animal instanceof Bee) targets.add(BEE);
                if (animal instanceof Camel) targets.add(CAMEL);
                if (animal instanceof Frog) targets.add(FROG);
                if (animal instanceof Goat) targets.add(GOAT);
                if (animal instanceof HappyGhast) targets.add(HAPPY_GHAST);
                if (animal instanceof MushroomCow) targets.add(MOOSHROOM);
                if (animal instanceof Pig) targets.add(PIG);
                if (animal instanceof Strider) targets.add(STRIDER);
                if (animal instanceof Turtle) targets.add(TURTLE);
                if (animal instanceof Sniffer) targets.add(SNIFFER);
                if (animal instanceof Axolotl) targets.add(AXOLOTL);
                if (animal instanceof Wolf) targets.add(WOLF);
                if (animal instanceof Cat) targets.add(CAT);
                if (animal instanceof Parrot) targets.add(PARROT);
                if (animal instanceof Horse) targets.add(HORSE);
                if (animal instanceof Horse || animal instanceof ZombieHorse) targets.add(HORSE_ARMOR);
                if (animal instanceof Sheep) {
                    targets.add(SHEEP);
                    targets.add(HARVEST);
                }
            }
            default -> {}
        }
        return targets;
    }

    private static void classify(Block block, EnumSet<GuideTarget> targets) {
        Material type = block.getType();
        if (ShelfUpdates.isShelf(type)) targets.add(SHELF);
        if (FoodReading.isCake(type)) targets.add(CAKE);
        if (PortalEstimates.target(type)) targets.add(PORTAL);
        if (ItemComponents.snapsHorn(type)) targets.add(RAM_BLOCK);
        if (ItemComponents.rodBlock(type)) targets.add(LIGHTNING_ROD);
        if (ItemComponents.snifferSoil(type)) targets.add(DIG_SOIL);
        if (GolemFrame.support(type)) targets.add(GOLEM_FRAME);
        if (ContainerSignal.supports(type)) targets.add(CONTAINER_SIGNAL);
        if (ItemComponents.copperChest(type)) targets.add(PICKUP_CHEST);
        else if (GolemSorting.destination(type)) targets.add(DROP_CHEST);
        if (FarmInspection.canPlanWater(type, block.getWorld())) targets.add(SOIL);
        if (type.name().endsWith("_BANNER")) targets.add(BANNER);
        if (type.name().endsWith("_BED")) targets.add(BED);
        if (type.name().endsWith("_SIGN") || WaxInspection.isCopper(type)) targets.add(WAX);
        var data = block.getBlockData();
        if (RedstoneLabels.supports(type, data)) targets.add(CIRCUIT);
        if (PulseMeter.supports(data)) targets.add(PULSE);
        if (data instanceof org.bukkit.block.data.Rail) targets.add(RAIL);
        switch (type) {
            case REPEATER, COMPARATOR -> targets.add(DIODE);
            case REDSTONE_WIRE -> targets.add(WIRE);
            case CRAFTER -> targets.add(CRAFTER);
            case CHISELED_BOOKSHELF -> targets.add(BOOKSHELF);
            case JUKEBOX -> targets.add(JUKEBOX);
            case LECTERN -> targets.add(LECTERN);
            case DECORATED_POT -> targets.add(POT);
            case SUSPICIOUS_SAND, SUSPICIOUS_GRAVEL -> targets.add(ARCHAEOLOGY);
            case COMPOSTER -> targets.add(COMPOSTER);
            case CAMPFIRE, SOUL_CAMPFIRE -> targets.add(CAMPFIRE);
            case FURNACE, BLAST_FURNACE, SMOKER -> targets.add(FURNACE);
            case BREWING_STAND -> targets.add(BREWING);
            case ANVIL, CHIPPED_ANVIL, DAMAGED_ANVIL -> targets.add(ANVIL);
            case GRINDSTONE -> targets.add(GRINDSTONE);
            case ENCHANTING_TABLE -> targets.add(ENCHANTING);
            case CARTOGRAPHY_TABLE -> targets.add(CARTOGRAPHY);
            case CRAFTING_TABLE -> targets.add(CRAFTING);
            case STONECUTTER -> targets.add(STONECUTTER);
            case SCAFFOLDING -> targets.add(SCAFFOLDING);
            case TARGET -> targets.add(TARGET);
            case SMITHING_TABLE -> targets.add(SMITHING);
            case RESPAWN_ANCHOR -> targets.add(ANCHOR);
            case DRIED_GHAST -> targets.add(DRIED_GHAST);
            case BEACON -> targets.add(BEACON);
            case CONDUIT -> targets.add(CONDUIT);
            case BEE_NEST, BEEHIVE -> {
                targets.add(HIVE);
                targets.add(HARVEST);
            }
            case PUMPKIN -> targets.add(HARVEST);
            case SWEET_BERRY_BUSH, CAVE_VINES, CAVE_VINES_PLANT -> {
                targets.add(BERRIES);
                targets.add(HARVEST);
            }
            case FARMLAND, TURTLE_EGG, SNIFFER_EGG, TORCHFLOWER, ATTACHED_MELON_STEM, ATTACHED_PUMPKIN_STEM,
                    WHEAT, CARROTS, POTATOES, BEETROOTS, MELON_STEM, PUMPKIN_STEM, NETHER_WART, COCOA,
                    TORCHFLOWER_CROP, PITCHER_CROP -> targets.add(PLANT);
            default -> {}
        }
    }
}
