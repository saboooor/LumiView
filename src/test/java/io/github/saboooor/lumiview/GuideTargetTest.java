package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.CopperBulb;
import org.bukkit.block.data.type.DriedGhast;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Armadillo;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Cod;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Goat;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Nautilus;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.PiglinBrute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Salmon;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Sniffer;
import org.bukkit.entity.Strider;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.Tadpole;
import org.bukkit.entity.TropicalFish;
import org.bukkit.entity.Turtle;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.ZombieHorse;
import org.bukkit.entity.ZombieNautilus;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GuideTargetTest extends ItemComponentFixture {
    private final Player viewer = mock(Player.class);
    private final World world = mock(World.class);
    private final YamlConfiguration config = new YamlConfiguration();
    private final PlacedItems placed = mock(PlacedItems.class);
    private final Block block = mock(Block.class);
    private final Vector point = new Vector(3, 65, 6);
    private Entity target;

    @BeforeEach
    void setup() {
        components.when(() -> ItemComponents.portalFrame(Material.OBSIDIAN)).thenReturn(true);
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(block.getWorld()).thenReturn(world);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 3, 65, 3));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    if (target == null) return new RayTraceResult(point, block, BlockFace.NORTH);
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(target) ? new RayTraceResult(point, target) : null;
                });
    }

    private String here() {
        var result = PlayerGuide.page("lv", "HERE", "all", config, viewer, placed);
        assertTrue(result.children().stream().anyMatch(part -> ClickEvent.runCommand("/lv help here").equals(part.clickEvent())));
        assertTrue(result.children().stream().anyMatch(part -> ClickEvent.runCommand("/lv help match").equals(part.clickEvent())));
        return PlainTextComponentSerializer.plainText().serialize(result);
    }

    private String match() {
        var page = PlayerGuide.page("lumiview", "MATCH", "all", config, viewer, placed);
        assertEquals(List.of(ClickEvent.runCommand("/lumiview help"), ClickEvent.runCommand("/lumiview help match"),
                ClickEvent.runCommand("/lumiview help here"), ClickEvent.runCommand("/lumiview help hotbar")), page.children().stream()
                .map(part -> part.clickEvent()).filter(java.util.Objects::nonNull).toList());
        return PlainTextComponentSerializer.plainText().serialize(page);
    }

    private PlayerInventory holding(Material primary, Material other) {
        var inventory = mock(PlayerInventory.class);
        var main = mock(ItemStack.class);
        var offhand = mock(ItemStack.class);
        when(main.getType()).thenReturn(primary);
        when(offhand.getType()).thenReturn(other);
        when(offhand.isEmpty()).thenReturn(other == Material.AIR);
        when(inventory.getItemInMainHand()).thenReturn(main);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(viewer.getInventory()).thenReturn(inventory);
        return inventory;
    }

    @Test
    void dropHintsNeedAHopperAndBothSettingsWithoutReadingTheItemsData() {
        var drop = lookAt(org.bukkit.entity.Item.class);
        when(drop.isEmpty()).thenReturn(true);
        holding(Material.HOPPER, Material.AIR);
        assertTrue(match().contains("pickup delay"));
        assertFalse(match().contains("manual packing"));
        holding(Material.HOPPER, Material.WRITABLE_BOOK);
        assertTrue(match().contains("page-one quantity"));
        holding(Material.IRON_PICKAXE, Material.WRITABLE_BOOK);
        assertTrue(match().contains("Goal met"));
        holding(Material.HOPPER, Material.CHEST);
        assertTrue(match().contains("find carried boxes"));
        holding(Material.HOPPER, Material.BLUE_BUNDLE);
        assertTrue(match().contains("manual packing"));
        holding(Material.HOPPER, Material.SHULKER_BOX);
        assertTrue(match().contains("manual packing"));
        config.set("carried-storage", false);
        assertFalse(match().contains("manual packing"));
        holding(Material.HOPPER, Material.WRITABLE_BOOK);
        assertFalse(match().contains("page-one quantity"));
        assertFalse(match().contains("Goal met"));
        holding(Material.HOPPER, Material.CHEST);
        assertFalse(match().contains("find carried boxes"));
        assertTrue(match().contains("pickup delay"));
        holding(Material.DROPPER, Material.AIR);
        assertFalse(match().contains("pickup delay"));
        assertTrue(here().contains("pickup delay"));
        config.set("dropped-items", false);
        assertFalse(here().contains("pickup delay"));
        config.set("dropped-items", true);
        config.set("world-displays", false);
        assertFalse(here().contains("pickup delay"));
        verify(drop, never()).getItemStack();
        verify(drop, never()).getOwner();
    }

    @Test
    void ironRepairsAndCopperSortingHaveDifferentControls() {
        var iron = lookAt(IronGolem.class);
        holding(Material.IRON_INGOT, Material.AIR);
        assertTrue(match().contains("ingots to full health"));
        assertFalse(here().contains("job and load"));
        verify(iron, never()).getHealth();
        config.set("animal-inspection", false);
        assertFalse(match().contains("ingots to full health"));
        lookAt(CopperGolem.class);
        assertTrue(here().contains("job and load"));
    }

    @Test
    void golemAndChestHintsFollowTheSortingSwitchIndependentlyOfWax() {
        holding(Material.COPPER_INGOT, Material.AIR);
        when(block.getType()).thenReturn(Material.TRAPPED_CHEST);
        assertTrue(match().contains("sorting role"));
        assertFalse(here().contains("total loads"));
        holding(Material.STONE, Material.COPPER_INGOT);
        assertTrue(match().contains("golem delivery"));
        holding(Material.COPPER_INGOT, Material.AIR);
        when(block.getType()).thenReturn(Material.COPPER_CHEST);
        components.when(() -> ItemComponents.copperChest(Material.COPPER_CHEST)).thenReturn(true);
        assertTrue(match().contains("sorting role"));
        assertTrue(here().contains("total loads"));
        assertFalse(here().contains("golem delivery"));
        assertFalse(match().contains("total loads"));
        holding(Material.STONE, Material.COPPER_INGOT);
        assertTrue(match().contains("total loads"));
        holding(Material.COPPER_INGOT, Material.AIR);
        var golem = lookAt(CopperGolem.class);
        assertTrue(match().contains("job and load"));
        assertFalse(match().contains("sorting role"));
        config.set("golem-sorting", false);
        assertFalse(match().contains("job and load"));
        assertTrue(here().contains("honeycomb"));
        verify(golem, never()).getEquipment();
    }

    @Test
    void aRescuePairReplacesTheSchoolTipOnlyForEligibleAquariumMobs() {
        holding(Material.NAUTILUS_SHELL, Material.WATER_BUCKET);
        var fish = lookAt(Salmon.class);
        assertTrue(match().contains("drying"));
        assertFalse(match().contains("school"));
        verify(fish, never()).getRemainingAir();
        lookAt(Axolotl.class);
        assertTrue(match().contains("drying"));
        lookAt(Tadpole.class);
        assertTrue(match().contains("drying"));
        lookAt(Nautilus.class);
        assertFalse(match().contains("drying"));
        config.set("animal-inspection", false);
        lookAt(Cod.class);
        assertFalse(match().contains("drying"));
    }

    @Test
    void schoolTipsOnlyMatchSchoolingSpeciesAndNeverQueryTheGroup() {
        holding(Material.NAUTILUS_SHELL, Material.AIR);
        var cod = lookAt(Cod.class);
        assertTrue(match().contains("school"));
        lookAt(Salmon.class);
        assertTrue(match().contains("school"));
        lookAt(Axolotl.class);
        assertFalse(match().contains("school"));
        lookAt(TropicalFish.class);
        assertTrue(match().contains("school"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("school"));
        verify(cod, never()).getSchoolLeader();
        verify(cod, never()).getSchoolSize();
    }

    @Test
    void aquariumTipsFollowTheTargetWithoutInspectingTheVariant() {
        var tag = holding(Material.NAME_TAG, Material.AIR);
        var salmon = lookAt(Salmon.class);
        assertTrue(match().contains("salmon"));
        var fish = lookAt(TropicalFish.class);
        assertTrue(match().contains("tropical fish"));
        var axolotl = lookAt(Axolotl.class);
        assertTrue(match().contains("axolotl"));
        assertTrue(here().contains("clock"));
        when(tag.getItemInMainHand().getType()).thenReturn(Material.BOOK);
        assertFalse(match().contains("name tag"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("name tag"));
        verify(salmon, never()).getVariant();
        verify(axolotl, never()).getVariant();
        verify(fish, never()).getPattern();
    }

    @Test
    void matchingBucketTipsStaySpecificToEachAnimal() {
        var hands = holding(Material.TROPICAL_FISH_BUCKET, Material.AIR);
        lookAt(TropicalFish.class);
        assertTrue(match().contains("compare pattern"));
        lookAt(Salmon.class);
        assertFalse(match().contains("compare pattern"));
        when(hands.getItemInMainHand().getType()).thenReturn(Material.SALMON_BUCKET);
        assertTrue(match().contains("compare sizes"));
        lookAt(Axolotl.class);
        assertFalse(match().contains("compare sizes"));
        when(hands.getItemInMainHand().getType()).thenReturn(Material.AXOLOTL_BUCKET);
        assertTrue(match().contains("compare variants"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("compare variants"));
    }

    @Test
    void turtleHintsAreAvailableWithoutLookingUpTheHomeBeach() {
        var turtle = lookAt(Turtle.class);
        holding(Material.SEAGRASS, Material.AIR);
        assertTrue(match().contains("nesting beach"));
        verify(turtle, never()).getHome();
        verify(turtle, never()).hasEgg();
        config.set("animal-inspection", false);
        assertFalse(here().contains("nesting beach"));
    }

    @Test
    void bowlTipsRequireAMooshroomAndLeaveTheStewAlone() {
        var cow = lookAt(MushroomCow.class);
        holding(Material.BOWL, Material.AIR);
        assertTrue(match().contains("stew readiness"));
        verify(cow, never()).hasEffectsForNextStew();
        verify(cow, never()).getStewEffects();
        lookAt(Cow.class);
        assertFalse(here().contains("stew readiness"));
        lookAt(MushroomCow.class);
        config.set("animal-inspection", false);
        assertFalse(here().contains("stew readiness"));
    }

    @Test
    void beeDirectionsLeaveBothMemoriesPrivateUntilTheGesture() {
        var bee = lookAt(Bee.class);
        config.set("farm-inspection", false);
        holding(Material.BEE_NEST, Material.AIR);
        assertTrue(match().contains("saved hive"));
        holding(Material.FLOWER_POT, Material.AIR);
        assertTrue(match().contains("flower it remembers"));
        assertFalse(match().contains("saved hive"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("saved hive"));
        verify(bee, never()).getHive();
        verify(bee, never()).getFlower();
    }

    @Test
    void armadillosUseTheAnimalSettingEvenWithArchaeologyDisabled() {
        var armadillo = lookAt(Armadillo.class);
        holding(Material.BRUSH, Material.AIR);
        config.set("archaeology-hints", false);
        assertTrue(match().contains("remaining brush uses"));
        verify(armadillo, never()).getAge();
        config.set("animal-inspection", false);
        assertFalse(here().contains("remaining brush uses"));
    }

    @Test
    void suggestsRamTestsOnTheServersHornBreakingBlocks() {
        holding(Material.GOAT_HORN, Material.AIR);
        when(block.getType()).thenReturn(Material.COBBLESTONE);
        assertFalse(here().contains("break a horn"));
        components.when(() -> ItemComponents.snapsHorn(Material.COBBLESTONE)).thenReturn(true);
        assertTrue(here().contains("break a horn"));
        assertTrue(match().contains("break a horn"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("break a horn"));
    }

    @Test
    void goatHornTipsNeverReadTheAnimalsDrops() {
        var goat = lookAt(Goat.class);
        holding(Material.GOAT_HORN, Material.AIR);
        assertTrue(here().contains("horn group"));
        assertTrue(match().contains("horn group"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("horn group"));
        verify(goat, never()).isScreaming();
        verify(goat, never()).hasLeftHorn();
    }

    @Test
    void suggestsPitcherPodsOnTaggedDiggingSoil() {
        holding(Material.PITCHER_POD, Material.AIR);
        when(block.getType()).thenReturn(Material.MOSS_BLOCK);
        assertFalse(here().contains("diggable material"));
        components.when(() -> ItemComponents.snifferSoil(Material.MOSS_BLOCK)).thenReturn(true);
        assertTrue(here().contains("diggable material"));
        assertTrue(match().contains("diggable material"));
        config.set("animal-inspection", false);
        assertFalse(match().contains("diggable material"));
    }

    @Test
    void snifferTipsLeaveTheDigHistoryAloneAndKeepOrdinaryAnimalTips() {
        var sniffer = lookAt(Sniffer.class);
        holding(Material.PITCHER_POD, Material.AIR);
        assertTrue(here().contains("pitcher pod"));
        assertTrue(here().contains("clock"));
        assertTrue(match().contains("dig sites"));
        config.set("animal-inspection", false);
        assertFalse(match().contains("dig sites"));
        verify(sniffer, never()).getExploredLocations();
        verify(sniffer, never()).getState();
    }

    @Test
    void shearableMobShowsTheWarningOnlyForShearsAndTheAnimalSetting() {
        var cow = lookAt(MushroomCow.class);
        var inventory = holding(Material.SHEARS, Material.AIR);
        config.set("farm-inspection", false);
        assertTrue(match().contains("turns it into a cow"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.GLASS_BOTTLE);
        assertFalse(match().contains("turns it into a cow"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("turns it into a cow"));
        verify(cow, never()).readyToBeSheared();
        verify(cow, never()).hasEffectsForNextStew();
    }

    @Test
    void frogAndCubeHintsFollowTheHeldToolWithoutReadingCreatureState() {
        var frog = lookAt(Frog.class);
        var inventory = holding(Material.MAGMA_CREAM, Material.AIR);
        assertTrue(match().contains("froglight"));
        assertTrue(here().contains("check the light"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.VERDANT_FROGLIGHT);
        assertTrue(match().contains("froglight"));
        var cube = lookAt(MagmaCube.class);
        assertTrue(match().contains("magma cube"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.SLIME_BALL);
        assertFalse(match().contains("magma cube"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("magma cube"));
        verify(frog, never()).getVariant();
        verify(cube, never()).getSize();
    }

    @Test
    void sulfurCubeGrowthAndShearingAreSeparateFromTadpoleTips() {
        var cube = lookAt(SulfurCube.class);
        var inventory = holding(Material.SLIME_BALL, Material.AIR);
        assertTrue(match().contains("empty bucket"));
        assertFalse(match().contains("tadpole"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.SHEARS);
        assertTrue(match().contains("what you can shear"));
        assertFalse(match().contains("mooshroom"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.SULFUR);
        assertTrue(match().contains("block inside"));
        assertFalse(match().contains("block swap"));
        var sample = inventory.getItemInOffHand();
        components.when(() -> ItemComponents.visibleBlock(sample)).thenReturn(true);
        assertTrue(match().contains("block swap"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("sulfur cube"));
        verify(cube, never()).getAge();
        verify(cube, never()).getEquipped();
    }

    @Test
    void aSaddleAndClockGiveDifferentTipsForCamelsAndHorses() {
        holding(Material.SADDLE, Material.CLOCK);
        var camel = lookAt(Camel.class);
        assertTrue(match().contains("camel husk"));
        assertFalse(match().contains("mark its traits"));
        verify(camel, never()).getEquipment();
        verify(camel, never()).getPassengers();
        lookAt(Horse.class);
        assertTrue(match().contains("mark its traits"));
        assertFalse(match().contains("camel husk"));
    }

    @Test
    void boatGuideUsesOnlyTheTargetKindAndTheAnimalSetting() {
        holding(Material.BAMBOO_RAFT, Material.AIR);
        when(block.getType()).thenReturn(Material.STONE);
        assertFalse(match().contains("boarding width"));
        var boat = lookAt(org.bukkit.entity.ChestBoat.class);
        assertTrue(match().contains("boarding width"));
        verify(boat, never()).getPassengers();
        var villager = lookAt(Villager.class);
        assertTrue(match().contains("boarding width"));
        verify(villager, never()).getWidth();
        config.set("animal-inspection", false);
        assertFalse(here().contains("boarding width"));
    }

    @Test
    void steeringTipsMatchTheMountWithoutInspectingItsBoost() {
        holding(Material.CARROT_ON_A_STICK, Material.AIR);
        var pig = lookAt(Pig.class);
        assertTrue(match().contains("estimate boosts"));
        assertFalse(here().contains("shivering"));
        verify(pig, never()).hasSaddle();
        var strider = lookAt(Strider.class);
        assertFalse(match().contains("estimate boosts"));
        holding(Material.WARPED_FUNGUS_ON_A_STICK, Material.AIR);
        assertTrue(match().contains("shivering"));
        verify(strider, never()).getBoostTicks();
        config.set("animal-inspection", false);
        assertFalse(here().contains("estimate boosts"));
    }

    @Test
    void harnessGuideNeverReadsEquipmentOrPassengers() {
        holding(Material.LIGHT_BLUE_HARNESS, Material.AIR);
        when(block.getType()).thenReturn(Material.DRIED_GHAST);
        assertFalse(match().contains("visible riders"));
        var ghast = lookAt(HappyGhast.class);
        assertTrue(match().contains("visible riders"));
        verify(ghast, never()).getEquipment();
        verify(ghast, never()).getPassengers();
        config.set("animal-inspection", false);
        assertFalse(here().contains("visible riders"));
    }

    @Test
    void snowballsExplainTheCurrentStageWithoutReadingIt() {
        holding(Material.SNOWBALL, Material.AIR);
        when(block.getType()).thenReturn(Material.DRIED_GHAST);
        var dried = mock(DriedGhast.class);
        when(block.getBlockData()).thenReturn(dried);
        assertTrue(match().contains("hydration"));
        assertFalse(match().contains("one feed"));
        verifyNoInteractions(dried);
        var ghast = lookAt(HappyGhast.class);
        assertTrue(match().contains("one feed"));
        assertFalse(match().contains("hydration"));
        verify(ghast, never()).getAge();
        config.set("animal-inspection", false);
        assertFalse(here().contains("ghastling"));
    }

    @Test
    void growthResetTipsOnlyUseTheTargetKind() {
        holding(Material.GOLDEN_DANDELION, Material.AIR);
        var baby = lookAt(Cow.class);
        assertTrue(match().contains("growth reset"));
        verify(baby, never()).getAgeLock();
        verify(baby, never()).isAdult();
        lookAt(Piglin.class);
        assertFalse(match().contains("growth reset"));
        lookAt(Tadpole.class);
        assertTrue(match().contains("growth reset"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("golden dandelion"));
    }

    @Test
    void aTadpoleTeachesFeedingWithoutReadingItsAge() {
        var tadpole = lookAt(Tadpole.class);
        assertTrue(here().contains("slimeballs"));
        var inventory = holding(Material.SLIME_BALL, Material.AIR);
        assertTrue(match().contains("tadpole"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.CLOCK);
        assertFalse(match().contains("tadpole"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("slimeballs"));
        verify(tadpole, never()).getAge();
        verify(tadpole, never()).getAgeLock();
    }

    @Test
    void matchRefreshCombinesTheVisibleTargetWithOnlyTheViewersTwoHands() {
        var cow = lookAt(Cow.class);
        var inventory = holding(Material.CLOCK, Material.BOWL);
        var meal = match();
        assertTrue(meal.contains("which foods"), meal);
        assertFalse(meal.contains("healing"));
        assertFalse(meal.contains("cooking"));
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.STICK);
        assertFalse(match().contains("which foods"));
        var allay = lookAt(Allay.class);
        assertTrue(match().contains("No matching tools"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.AMETHYST_SHARD);
        assertTrue(match().contains("duplication"));
        config.set("animal-inspection", false);
        assertTrue(match().contains("No matching tools"));
        verify(cow, never()).isBreedItem(any(ItemStack.class));
        verify(allay, never()).getEquipment();
        verify(inventory, never()).getStorageContents();
        verify(viewer, never()).getPersistentDataContainer();
    }

    @Test
    void armorTipsUseTheRightSpeciesWithoutLookingUpAnOwnerOrEquipment() {
        holding(Material.CLOCK, Material.DIAMOND_HORSE_ARMOR);
        var horse = lookAt(Horse.class);
        assertTrue(match().contains("compare armor points"));
        verify(horse, never()).getOwnerUniqueId();
        lookAt(ZombieHorse.class);
        assertTrue(match().contains("compare armor points"));
        lookAt(ZombieNautilus.class);
        assertFalse(match().contains("compare armor points"));
        holding(Material.CLOCK, Material.IRON_NAUTILUS_ARMOR);
        assertTrue(match().contains("compare armor points"));
        var sea = lookAt(Nautilus.class);
        assertTrue(match().contains("compare armor points"));
        verify(sea, never()).getEquipment();
        lookAt(Horse.class);
        assertFalse(match().contains("compare armor points"));
        config.set("animal-inspection", false);
        lookAt(ZombieNautilus.class);
        assertFalse(here().contains("compare armor points"));
    }

    @Test
    void cookiesExplainTheWarningOnlyOnAParrotAndWithAnimalInspectionEnabled() {
        var cookie = holding(Material.CLOCK, Material.COOKIE).getItemInOffHand();
        var bird = lookAt(Parrot.class);
        assertFalse(match().contains("poison warning"));
        components.when(() -> ItemComponents.parrotPoison(cookie)).thenReturn(true);
        assertTrue(match().contains("poison warning"));
        verify(bird, never()).isTamed();
        lookAt(Cat.class);
        assertFalse(match().contains("poison warning"));
        config.set("animal-inspection", false);
        lookAt(Parrot.class);
        assertFalse(match().contains("poison warning"));
    }

    @Test
    void tamingTipsCheckTheRightAnimalAndOffhandTreat() {
        var treat = holding(Material.CLOCK, Material.WHEAT_SEEDS).getItemInOffHand();
        components.when(() -> ItemComponents.parrotTreat(treat)).thenReturn(true);
        var parrot = lookAt(Parrot.class);
        assertTrue(match().contains("taming odds"));
        verify(parrot, never()).isTamed();
        lookAt(Wolf.class);
        assertFalse(match().contains("taming odds"));
        holding(Material.CLOCK, Material.BONE);
        assertTrue(match().contains("taming odds"));
        var fish = holding(Material.CLOCK, Material.PUFFERFISH).getItemInOffHand();
        components.when(() -> ItemComponents.nautilusTreat(fish)).thenReturn(true);
        lookAt(ZombieNautilus.class);
        assertTrue(match().contains("taming odds"));
        lookAt(Cat.class);
        assertFalse(match().contains("taming odds"));
        var cod = holding(Material.CLOCK, Material.COD).getItemInOffHand();
        components.when(() -> ItemComponents.catTreat(cod)).thenReturn(true);
        assertTrue(match().contains("taming odds"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("taming odds"));
    }

    @Test
    void nautilusMealTipsCheckTheOffhandButNeverTheMountsOwnerOrHealth() {
        var sample = holding(Material.CLOCK, Material.COD_BUCKET).getItemInOffHand();
        var living = lookAt(Nautilus.class);
        assertFalse(match().contains("fish bucket"));
        components.when(() -> ItemComponents.nautilusFood(sample)).thenReturn(true);
        assertTrue(match().contains("fish bucket"));
        verify(living, never()).getHealth();
        var undead = lookAt(ZombieNautilus.class);
        assertTrue(match().contains("fish bucket"));
        verify(undead, never()).getOwnerUniqueId();
        lookAt(Cat.class);
        assertFalse(match().contains("fish bucket"));
        holding(Material.SADDLE, Material.AIR);
        assertFalse(match().contains("wild mount"));
        var mount = lookAt(ZombieNautilus.class);
        assertTrue(match().contains("wild mount"));
        verify(mount, never()).getEquipment();
        config.set("animal-inspection", false);
        lookAt(Nautilus.class);
        assertFalse(here().contains("fish bucket"));
    }

    @Test
    void matchUsesTheTargetSpeciesWithoutCheckingOwnershipOrHealth() {
        var sample = holding(Material.CLOCK, Material.COD).getItemInOffHand();
        components.when(() -> ItemComponents.petFood(sample, false)).thenReturn(true);
        var cat = lookAt(Cat.class);
        assertTrue(match().contains("preview healing"));
        verify(cat, never()).getOwnerUniqueId();
        var wolf = lookAt(Wolf.class);
        assertFalse(match().contains("preview healing"));
        verify(wolf, never()).getHealth();
        components.when(() -> ItemComponents.collarSample(sample, true)).thenReturn(true);
        assertTrue(match().contains("compare collar colors"));
        lookAt(Cat.class);
        assertFalse(match().contains("compare collar colors"));
    }

    @Test
    void hiddenTargetsSkipBothHandsAndEquipment() {
        var wolf = lookAt(Wolf.class);
        when(viewer.canSee(wolf)).thenReturn(false);
        assertTrue(match().contains("Aim at"));
        verify(viewer, never()).getInventory();
        verify(wolf, never()).getEquipment();
    }

    @Test
    void matchKnowsWhichOffhandItemsCanReverseAnEdit() {
        var box = lookAt(Interaction.class);
        var display = display(Material.DIAMOND, 2);
        when(placed.displayAt(box)).thenReturn(display);
        holding(Material.BRUSH, Material.AIR);
        assertTrue(match().contains("clockwise"));
        holding(Material.BRUSH, Material.PAPER);
        assertTrue(match().contains("counterclockwise"));
        holding(Material.BRUSH, Material.APPLE);
        assertFalse(match().contains("clockwise"));
        verify(placed, never()).hoverTarget(any());
    }

    @Test
    void aGoldIngotExplainsBarteringOnEitherKindOfPiglinWithoutReadingMemory() {
        var piglin = lookAt(Piglin.class);
        holding(Material.GOLD_INGOT, Material.AIR);
        assertTrue(match().contains("barter"));
        assertFalse(here().contains("price quotes"));
        var hands = holding(Material.GOLD_NUGGET, Material.CLOCK);
        assertTrue(match().contains("offhand sample"));
        var item = hands.getItemInOffHand();
        components.when(() -> ItemComponents.hidesName(item)).thenReturn(true);
        assertFalse(match().contains("offhand sample"));
        verify(piglin, never()).getMemory(any());
        verify(piglin, never()).getBarterList();
        lookAt(PiglinBrute.class);
        assertTrue(here().contains("barter"));
        holding(Material.GOLD_BLOCK, Material.AIR);
        assertFalse(match().contains("barter"));
        config.set("trader-inspection", false);
        assertFalse(here().contains("barter"));
    }

    @Test
    void curingHintsDoNotQueryTheEffectOrSuggestTradingWithThePatient() {
        var zombie = lookAt(ZombieVillager.class);
        holding(Material.GOLDEN_APPLE, Material.WRITABLE_BOOK);
        assertTrue(here().contains("golden apple"));
        assertFalse(here().contains("price quotes"));
        assertTrue(match().contains("Weakness"));
        holding(Material.EMERALD, Material.AIR);
        assertTrue(match().contains("Weakness"));
        holding(Material.ENCHANTED_GOLDEN_APPLE, Material.AIR);
        assertFalse(match().contains("Weakness"));
        config.set("trader-inspection", false);
        assertFalse(here().contains("golden apple"));
        verify(zombie, never()).isConverting();
        verify(zombie, never()).getPotionEffect(any());
    }

    @Test
    void aTradingNotebookInTheOffhandMatchesOnlyAtATrader() {
        var villager = lookAt(Villager.class);
        holding(Material.EMERALD, Material.WRITABLE_BOOK);
        assertTrue(match().contains("price quotes"));
        lookAt(Cow.class);
        assertFalse(match().contains("price quotes"));
        verify(villager, never()).getRecipes();
    }

    @ParameterizedTest
    @CsvSource({"OAK_SHELF,open storage", "CHISELED_BOOKSHELF,shelf slot", "PITCHER_CROP,bone meal",
            "FARMLAND,water bucket", "DIRT,water bucket", "GRASS_BLOCK,water bucket", "DIRT_PATH,water bucket",
            "JUKEBOX,disc length", "CAKE,remaining slices", "CANDLE_CAKE,remaining slices", "RED_CANDLE_CAKE,remaining slices",
            "BAMBOO_WALL_HANGING_SIGN,honeycomb", "WEATHERED_LIGHTNING_ROD,honeycomb",
            "DECORATED_POT,crafting recipe", "RED_WALL_BANNER,loom layers", "RESPAWN_ANCHOR,glowstone",
            "DECORATED_POT,sherds and bricks",
            "RED_WALL_BANNER,pattern items", "RED_BANNER,pattern items",
            "SUSPICIOUS_SAND,strokes left", "SUSPICIOUS_GRAVEL,strokes left",
            "SOUL_CAMPFIRE,lit campfires", "SMOKER,burning furnaces", "BLAST_FURNACE,batch time",
            "FURNACE,standard recipes",
            "BREWING_STAND,brewing stands",
            "COMPOSTER,fill chance", "BEACON,next full layer", "CONDUIT,starter ring",
            "BEEHIVE,clear exit", "BEE_NEST,glass bottle",
            "CHIPPED_ANVIL,damaged gear", "GRINDSTONE,non-curse enchantments", "CARTOGRAPHY_TABLE,empty map",
            "CRAFTING_TABLE,tipped arrows", "CRAFTING_TABLE,dye slots", "CRAFTING_TABLE,smithing template", "CRAFTING_TABLE,private recipe notes",
            "STONECUTTER,private cut list",
            "SMITHING_TABLE,private smithing note", "SMITHING_TABLE,compare durability",
            "ANVIL,private anvil quote", "CHIPPED_ANVIL,private anvil quote", "DAMAGED_ANVIL,private anvil quote",
            "ENCHANTING_TABLE,blocked gaps",
            "REDSTONE_LAMP,redstone torch", "STONE,within six blocks",
            "LAVA_CAULDRON,comparator signals", "GREEN_CANDLE_CAKE,comparator signals",
            "OBSIDIAN,flint and steel", "NETHER_PORTAL,flint and steel", "CRYING_OBSIDIAN,within six blocks"})
    void offersRelevantControlsWithoutReadingOrChangingInventories(Material type, String action) {
        when(block.getType()).thenReturn(type);
        String page = here();
        assertTrue(page.contains(action), page);
        assertFalse(page.contains("sneak-punch"));
        assertFalse(page.contains("/lv present"));
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getState();
        verify(viewer, never()).getInventory();
        verify(viewer, never()).getPersistentDataContainer();
    }

    @Test
    void frameHintsFollowTheServerTagAlongsideOtherUsesOfThatBlock() {
        components.when(() -> ItemComponents.portalFrame(Material.OBSIDIAN)).thenReturn(false);
        components.when(() -> ItemComponents.portalFrame(Material.BEACON)).thenReturn(true);
        when(block.getType()).thenReturn(Material.OBSIDIAN);
        assertFalse(here().contains("flint and steel"));
        when(block.getType()).thenReturn(Material.BEACON);
        var page = here();
        assertTrue(page.contains("flint and steel"));
        assertTrue(page.contains("beacon"));
    }

    @Test
    void farmlandKeepsItsMoistureCheckWhenAFieldPlanIsUnavailable() {
        when(block.getType()).thenReturn(Material.FARMLAND);
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
        var page = here();
        assertTrue(page.contains("bone meal"));
        assertFalse(page.contains("water bucket"));
    }

    @Test
    void aReactionTestUsesHandGamesIndependentlyOfProjectilePractice() {
        when(block.getType()).thenReturn(Material.TARGET);
        holding(Material.BLAZE_ROD, Material.CLOCK);
        config.set("projectile-readings", false);
        assertTrue(match().contains("reaction time"));
        holding(Material.BLAZE_ROD, Material.AIR);
        assertFalse(match().contains("reaction time"));
        config.set("hand-games", false);
        assertFalse(here().contains("reaction time"));
    }

    @Test
    void aCrafterExplainsItsSpecialComparatorRuleOnlyWhenEnabled() {
        when(block.getType()).thenReturn(Material.CRAFTER);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Crafter.class));
        holding(Material.AIR, Material.COMPARATOR);
        assertTrue(match().contains("occupied or disabled"));
        assertFalse(here().contains("fill signal"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("occupied or disabled"));
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void aComparatorInTheOffhandShowsTheContainerGestureWithoutProbingItsContents() {
        when(block.getType()).thenReturn(Material.HOPPER);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Hopper.class));
        holding(Material.STONE, Material.COMPARATOR);
        assertTrue(match().contains("fill signal"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("fill signal"));
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getState();
    }

    @Test
    void wireBranchesHaveTheirOwnTargetHint() {
        when(block.getType()).thenReturn(Material.REDSTONE_WIRE);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.RedstoneWire.class));
        holding(Material.REDSTONE_TORCH, Material.AIR);
        assertTrue(match().contains("wire climbs"));
        assertFalse(match().contains("time pulses"));
        holding(Material.REDSTONE_TORCH, Material.CLOCK);
        assertTrue(match().contains("time pulses"));
        assertFalse(here().contains("side inputs"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("wire climbs"));
        assertFalse(match().contains("time pulses"));
    }

    @Test
    void circuitPortsOnlyAppearForRepeatersAndComparators() {
        when(block.getType()).thenReturn(Material.REPEATER, Material.COMPARATOR);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Repeater.class),
                mock(org.bukkit.block.data.type.Comparator.class));
        assertTrue(here().contains("side inputs"));
        assertTrue(here().contains("main input"));
        assertFalse(here().contains("note block"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("main input"));
    }

    @Test
    void ordinaryRailsOfferATraceWhenRedstoneReadingsAreEnabled() {
        when(block.getType()).thenReturn(Material.RAIL);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.Rail.class));
        assertTrue(here().contains("uphill end"));
        assertFalse(here().contains("note block"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("uphill end"));
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void automationBlocksOfferReadingsWithoutOpeningTheirInventories() {
        when(block.getType()).thenReturn(Material.HOPPER, Material.DROPPER, Material.CRAFTER);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Hopper.class),
                mock(org.bukkit.block.data.type.Dispenser.class), mock(org.bukkit.block.data.type.Crafter.class));
        for (int i = 0; i < 3; i++) assertTrue(here().contains("redstone torch"));
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getState();
    }

    @Test
    void arrowEffectsRemainReadableWhenFurtherPlacementsAreDisabled() {
        holding(Material.FEATHER, Material.AIR);
        var box = lookAt(Interaction.class);
        var arrows = display(Material.SPECTRAL_ARROW, 2);
        when(placed.displayAt(box)).thenReturn(arrows);
        config.set("place-arrows", false);
        assertTrue(here().contains("arrow display"));
        assertTrue(match().contains("arrow display"));
        config.set("potion-readings", false);
        assertFalse(match().contains("arrow display"));
    }

    @Test
    void golemHintsFollowHeadAndFrameMaterialsWithoutReadingTheNeighbors() {
        var inventory = holding(Material.CARVED_PUMPKIN, Material.AIR);
        when(block.getType()).thenReturn(Material.IRON_BLOCK);
        assertTrue(match().contains("golem frame"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.JACK_O_LANTERN);
        when(block.getType()).thenReturn(Material.SNOW_BLOCK);
        assertTrue(match().contains("golem frame"));
        when(block.getType()).thenReturn(Material.WEATHERED_COPPER);
        assertFalse(here().contains("golem frame"));
        components.when(() -> ItemComponents.copperBlock(Material.WEATHERED_COPPER)).thenReturn(true);
        assertTrue(match().contains("golem frame"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("golem frame"));
        verify(block, never()).getRelative(anyInt(), anyInt(), anyInt());
    }

    @Test
    void targetPracticeAppearsForProjectilesAtATargetBlock() {
        var inventory = holding(Material.BOW, Material.AIR);
        when(block.getType()).thenReturn(Material.TARGET);
        assertTrue(here().contains("bullseye"));
        assertTrue(match().contains("bullseye"));
        assertFalse(match().contains("scorecard"));
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(match().contains("scorecard"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.STICK);
        assertFalse(match().contains("bullseye"));
        when(block.getType()).thenReturn(Material.STONE);
        assertFalse(here().contains("bullseye"));
        when(block.getType()).thenReturn(Material.TARGET);
        config.set("projectile-readings", false);
        assertFalse(here().contains("bullseye"));
    }

    @Test
    void bambooReachAppliesOnlyToVisibleScaffoldingWhenMeasurementsAreEnabled() {
        var inventory = holding(Material.BAMBOO, Material.AIR);
        when(block.getType()).thenReturn(Material.SCAFFOLDING);
        assertTrue(here().contains("bamboo"));
        assertTrue(match().contains("horizontal reach"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.STICK);
        assertFalse(match().contains("horizontal reach"));
        when(block.getType()).thenReturn(Material.STONE);
        assertFalse(here().contains("horizontal reach"));
        when(block.getType()).thenReturn(Material.SCAFFOLDING);
        config.set("block-measurements", false);
        assertFalse(here().contains("horizontal reach"));
    }

    @Test
    void checkingABedOrAnchorNeverQueriesThePlayersSpawnWhileReadingHelp() {
        for (var type : List.of(Material.RESPAWN_ANCHOR, Material.RED_BED, Material.STRAW_BED)) {
            when(block.getType()).thenReturn(type);
            config.set("compass-readings", true);
            assertTrue(here().contains("saved respawn"));
            config.set("compass-readings", false);
            assertFalse(here().contains("saved respawn"));
        }
        verify(viewer, never()).getRespawnLocation(anyBoolean());
    }

    @Test
    void overlappingActionsAreFilteredIndividuallyAndDoNotReportPrivateReadings() {
        var bulb = mock(CopperBulb.class);
        when(block.getBlockData()).thenReturn(bulb);
        when(block.getType()).thenReturn(Material.WAXED_WEATHERED_COPPER_BULB);
        String page = here();
        assertTrue(page.contains("honeycomb"));
        assertTrue(page.contains("redstone torch"));
        assertFalse(page.contains("Weathered"));
        config.set("wax-inspection", false);
        page = here();
        assertFalse(page.contains("honeycomb"));
        assertTrue(page.contains("redstone torch"));
        config.set("world-displays", false);
        assertFalse(here().contains("redstone torch"));
        verifyNoInteractions(bulb);
    }

    private String hotbar() {
        var result = PlayerGuide.page("lv", "hotbar", "all", config, viewer, placed);
        var links = result.children().stream().map(part -> part.clickEvent()).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.runCommand("/lv help"), ClickEvent.runCommand("/lv help hotbar"),
                ClickEvent.runCommand("/lv help here"), ClickEvent.runCommand("/lv help match")), links);
        return PlainTextComponentSerializer.plainText().serialize(result);
    }

    @Test
    void hotbarGroupsMatchingSlotsAndOnlyReadsTheCurrentNineAndOffhand() {
        when(block.getType()).thenReturn(Material.BREWING_STAND);
        var inventory = holding(Material.CLOCK, Material.NETHER_WART);
        var bottle = mock(ItemStack.class);
        var hidden = mock(ItemStack.class);
        when(bottle.getType()).thenReturn(Material.POTION);
        when(hidden.getType()).thenReturn(Material.LINGERING_POTION);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        var clock = inventory.getItemInMainHand();
        when(inventory.getItem(0)).thenReturn(bottle);
        when(inventory.getItem(1)).thenReturn(hidden);
        when(inventory.getItem(2)).thenReturn(clock);
        when(inventory.getItem(8)).thenReturn(bottle);
        var first = hotbar();
        assertTrue(first.contains("Slots 1, 9 · Hold a potion"), first);
        assertTrue(first.contains("Slot 3 · Sneak-right-click with a clock"), first);
        assertFalse(first.contains("each bottle slot"));
        verify(world).rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any());
        verify(inventory, times(9)).getItem(anyInt());
        verify(inventory, never()).getStorageContents();
        verify(inventory, never()).setHeldItemSlot(anyInt());
        verify(block, never()).getState(anyBoolean());
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.PAPER);
        var next = hotbar();
        assertFalse(next.contains("standard mix"));
        assertTrue(next.contains("each bottle slot"), next);
        config.set("brewing-stands", false);
        assertTrue(hotbar().contains("No matching hotbar tools"));
    }

    @Test
    void hotbarSkipsInventoryOnAMissAndStopsOnAConcealedOffhand() {
        when(block.getType()).thenReturn(Material.AIR, Material.FURNACE);
        assertTrue(hotbar().contains("within six blocks"));
        verify(viewer, never()).getInventory();
        var inventory = holding(Material.CLOCK, Material.PAPER);
        var paper = inventory.getItemInOffHand();
        components.when(() -> ItemComponents.hidesName(paper)).thenReturn(true);
        assertTrue(hotbar().contains("Clear your offhand"));
        verify(inventory, never()).getItem(anyInt());
    }

    @Test
    void discoverChannelingAtALightningRodWithTheRightPairOfTools() {
        when(block.getType()).thenReturn(Material.WAXED_EXPOSED_LIGHTNING_ROD);
        components.when(() -> ItemComponents.rodBlock(Material.WAXED_EXPOSED_LIGHTNING_ROD)).thenReturn(true);
        var hands = holding(Material.TRIDENT, Material.LIGHTNING_ROD);
        var off = hands.getItemInOffHand();
        components.when(() -> ItemComponents.lightningRod(off)).thenReturn(true);
        assertTrue(here().contains("Channeling"));
        assertTrue(match().contains("Channeling"));
        holding(Material.TRIDENT, Material.PAPER);
        assertFalse(match().contains("Channeling"));
        config.set("projectile-readings", false);
        assertFalse(here().contains("Channeling"));
    }

    @Test
    void targetMatchesAreDiscoverableWithABlockOrAPlayerInSight() {
        holding(Material.TARGET, Material.AIR);
        when(block.getType()).thenReturn(Material.TARGET);
        assertTrue(match().contains("target match"));
        holding(Material.CLOCK, Material.WRITABLE_BOOK);
        assertTrue(match().contains("scorecard and time left"));
        assertFalse(match().contains("match score and time left"));
        holding(Material.CLOCK, Material.TARGET);
        assertTrue(match().contains("match score and time left"));
        holding(Material.TARGET, Material.AIR);
        var friend = lookAt(Player.class);
        when(friend.canSee(viewer)).thenReturn(false, true);
        assertFalse(match().contains("target match"));
        assertTrue(match().contains("target match"));
        verify(friend, never()).getInventory();
        config.set("projectile-readings", false);
        assertFalse(here().contains("target match"));
    }

    @Test
    void arrowPlansMatchBothHandsAndRespectProjectileSettings() {
        when(block.getType()).thenReturn(Material.CRAFTING_TABLE);
        var inventory = holding(Material.FLINT, Material.FEATHER);
        assertTrue(match().contains("ordinary arrows"));
        when(inventory.getItemInMainHand().getType()).thenReturn(Material.GLOWSTONE_DUST);
        assertFalse(match().contains("spectral arrows"));
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.ARROW);
        assertTrue(match().contains("spectral arrows"));
        config.set("projectile-readings", false);
        assertFalse(here().contains("ordinary arrows"));
        assertFalse(match().contains("spectral arrows"));
    }

    @Test
    void brewingTipsRequireAnEnabledStandAndMatchingHands() {
        when(block.getType()).thenReturn(Material.BREWING_STAND);
        var hands = holding(Material.LINGERING_POTION, Material.REDSTONE);
        assertTrue(match().contains("standard mix"));
        when(hands.getItemInOffHand().getType()).thenReturn(Material.COBBLESTONE);
        assertFalse(match().contains("standard mix"));
        when(hands.getItemInMainHand().getType()).thenReturn(Material.CLOCK);
        when(hands.getItemInOffHand().getType()).thenReturn(Material.PAPER);
        assertTrue(match().contains("each bottle slot"));
        when(hands.getItemInMainHand().getType()).thenReturn(Material.POTION);
        when(hands.getItemInOffHand().getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(match().contains("copy brewing steps"));
        when(hands.getItemInOffHand().getType()).thenReturn(Material.GLASS_BOTTLE);
        assertTrue(match().contains("batches and fuel"));
        config.set("crafting-notes", false);
        assertFalse(match().contains("batches and fuel"));
        when(hands.getItemInOffHand().getType()).thenReturn(Material.WRITABLE_BOOK);
        assertFalse(match().contains("copy brewing steps"));
        assertTrue(here().contains("standard mix"));
        config.set("brewing-stands", false);
        assertFalse(here().contains("standard mix"));
        assertFalse(here().contains("each bottle slot"));
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void refreshUsesTheCurrentTargetAndPreservesIndependentReadingPermissions() {
        when(block.getType()).thenReturn(Material.FURNACE, Material.BREWING_STAND, Material.SWEET_BERRY_BUSH,
                Material.CHISELED_BOOKSHELF);
        String page = here();
        assertTrue(page.contains("burning furnaces"));
        assertFalse(page.contains("brewing stands"));
        config.set("brewing-stands", false);
        assertFalse(here().contains("clock"));
        page = here();
        assertTrue(page.contains("bone meal"));
        assertFalse(page.contains("both hands empty"));
        config.set("shelves", false);
        assertFalse(here().contains("signed book"));
        config.set("read-chiseled-books", true);
        assertTrue(here().contains("signed book"));
    }

    private <T extends Entity> T lookAt(Class<T> type) {
        T entity = mock(type);
        when(entity.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.canSee(entity)).thenReturn(true);
        target = entity;
        return entity;
    }

    @Test
    void palettesSuggestPreviewingTheMixEvenWhenNewPlacementsAreOff() {
        var box = lookAt(Interaction.class);
        var dyes = display(Material.RED_DYE, 3);
        when(placed.displayAt(box)).thenReturn(dyes);
        config.set("place-dyes", false);
        assertTrue(here().contains("preview its mixed color"));
        assertTrue(here().contains("count your matching supplies"));
        config.set("armor-designs", false);
        assertFalse(here().contains("preview its mixed color"));
        verify(viewer, never()).getInventory();
    }

    @Test
    void frameMapHelpRespectsTheOffhandAndReadsNoFrameContents() {
        var hands = holding(Material.FILLED_MAP, Material.AIR);
        var frame = lookAt(ItemFrame.class);
        when(frame.isVisible()).thenReturn(false, true);
        assertFalse(match().contains("framed wall map"));
        assertTrue(match().contains("framed wall map"));
        when(hands.getItemInOffHand().isEmpty()).thenReturn(false);
        assertFalse(match().contains("framed wall map"));
        config.set("map-planning", false);
        assertFalse(here().contains("framed wall map"));
        verify(frame, never()).getItem();
    }

    @Test
    void theCopyHintDoesNotReadContentsAndWorksEvenWhenNewPlacementsAreDisabled() {
        var box = lookAt(Interaction.class);
        var collection = display(Material.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE, 1);
        when(placed.displayAt(box)).thenReturn(collection);
        config.set("place-artifacts", false);
        assertTrue(here().contains("displayed smithing template"));
        verify(placed, never()).hoverTarget(box);
        var frame = lookAt(ItemFrame.class);
        when(frame.isVisible()).thenReturn(false, true);
        assertFalse(here().contains("displayed smithing template"));
        assertTrue(here().contains("displayed smithing template"));
        config.set("template-copies", false);
        assertFalse(here().contains("displayed smithing template"));
        verify(frame, never()).getItem();
        verify(viewer, never()).getInventory();
    }

    @Test
    void aTabletopDiscListUsesTheSignalSettingAndWorksOnExistingCollections() {
        var box = lookAt(Interaction.class);
        var discs = display(Material.MUSIC_DISC_CAT, 3);
        when(placed.displayAt(box)).thenReturn(discs);
        config.set("place-discs", false);
        assertTrue(here().contains("disc collection"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("disc collection"));
        verify(discs.top(), never()).getItemMeta();
        verify(viewer, never()).getInventory();
    }

    @Test
    void theLecternGuideExplainsItsSignalWithoutReadingTheBook() {
        when(block.getType()).thenReturn(Material.LECTERN);
        when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.type.Lectern.class));
        assertTrue(here().contains("lectern"));
        assertTrue(here().contains("comparator output"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("comparator output"));
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void chiseledBookshelfSignalsAreIndependentOfPermissionToReadBooks() {
        when(block.getType()).thenReturn(Material.CHISELED_BOOKSHELF);
        config.set("read-chiseled-books", false);
        var page = here();
        assertTrue(page.contains("last slot"));
        assertFalse(page.contains("signed book"));
        assertFalse(page.contains("title index"));
        config.set("redstone-labels", false);
        config.set("bookshelf-index", true);
        assertFalse(here().contains("last slot"));
        assertTrue(here().contains("title index"));
        verify(block, never()).getState(anyBoolean());
    }

    @Test
    void frameSignalHelpFollowsTheCircuitSettingIndependentlyOfHoverText() {
        var frame = lookAt(org.bukkit.entity.ItemFrame.class);
        when(frame.isVisible()).thenReturn(false, true);
        config.set("hover-labels", false);
        assertFalse(here().contains("redstone torch"));
        assertTrue(here().contains("redstone torch"));
        config.set("redstone-labels", false);
        assertFalse(here().contains("redstone torch"));
        verify(frame, never()).getItem();
        verify(frame, never()).getRotation();
    }

    @Test
    void lambAdviceNeedsAnAnimalReadingButDoesNotReadTheWool() {
        var sheep = lookAt(Sheep.class);
        assertTrue(here().contains("lamb color"));
        assertTrue(here().contains("mark its wool"));
        assertTrue(here().contains("different adult sheep"));
        config.set("harvest-hints", false);
        assertTrue(here().contains("lamb color"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("lamb color"));
        verify(sheep, never()).getColor();
    }

    @Test
    void catCareTipsDoNotInspectOwnershipOrHealth() {
        var cat = lookAt(org.bukkit.entity.Cat.class);
        assertTrue(here().contains("healing"));
        assertTrue(here().contains("collar"));
        assertFalse(here().contains("armored wolf"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("healing"));
        verify(cat, never()).isTamed();
        verify(cat, never()).getHealth();
        verify(cat, never()).getOwnerUniqueId();
        verify(cat, never()).getCollarColor();
    }

    @Test
    void boatAndMobHelpExplainsTheGaugeWithoutQueryingTheHolder() {
        var boat = lookAt(org.bukkit.entity.Boat.class);
        assertTrue(here().contains("lead distance"));
        holding(Material.LEAD, Material.AIR);
        assertTrue(match().contains("lead distance"));
        var cow = lookAt(Cow.class);
        assertTrue(match().contains("lead distance"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("lead distance"));
        verify(boat, never()).getLeashHolder();
        verify(cow, never()).getLeashHolder();
    }

    @Test
    void horseControlsNeedNoAccessToTheMountsAttributesOrSaddle() {
        Horse horse = lookAt(Horse.class);
        String tips = here();
        assertTrue(tips.contains("mark its traits"), tips);
        assertTrue(tips.contains("compare hearts"), tips);
        assertTrue(tips.contains("foal traits"), tips);
        assertTrue(tips.contains("jump height"), tips);
        config.set("animal-inspection", false);
        assertFalse(here().contains("mark its traits"));
        verify(horse, never()).getAttribute(any());
        verify(horse, never()).getInventory();
    }

    @Test
    void allayHelpRespectsAnimalSettingsWithoutReadingTheCooldown() {
        var allay = lookAt(Allay.class);
        assertTrue(here().contains("amethyst shard"));
        assertTrue(here().contains("note block"));
        assertFalse(here().contains("breeding"));
        config.set("animal-inspection", false);
        assertFalse(here().contains("amethyst shard"));
        assertFalse(here().contains("note block"));
        verify(allay, never()).canDuplicate();
        verify(allay, never()).getEquipment();
    }

    @Test
    void creatureHelpRequiresASentVisibleTargetAndNeverReadsEquipmentOrOffers() {
        Wolf wolf = lookAt(Wolf.class);
        when(viewer.isChunkSent(0L)).thenReturn(false, true);
        assertFalse(here().contains("armored wolf"));
        when(wolf.isInvisible()).thenReturn(true, false);
        assertFalse(here().contains("armored wolf"));
        when(wolf.isTrackedBy(viewer)).thenReturn(false, true);
        assertFalse(here().contains("armored wolf"));
        when(viewer.canSee(wolf)).thenReturn(false, true);
        assertFalse(here().contains("armored wolf"));
        assertTrue(here().contains("armored wolf"));
        assertTrue(here().contains("healing"));
        verify(wolf, never()).getEquipment();
        Villager villager = lookAt(Villager.class);
        assertTrue(here().contains("emerald"));
        assertTrue(here().contains("price quotes"));
        assertFalse(here().contains("animal"));
        verify(villager, never()).getRecipes();
        verify(villager, never()).getRecipeCount();
        verify(villager, never()).getInventory();
    }

    @Test
    void playerHelpDoesNotQueryPrivateOffersOrHandsAndOtherPluginsHitboxesAreIgnored() {
        Player friend = lookAt(Player.class);
        when(friend.canSee(viewer)).thenReturn(false, true);
        assertFalse(here().contains("pin copy"));
        String page = here();
        assertTrue(page.contains("pin copy"));
        assertTrue(page.contains("lowered spyglass"));
        assertTrue(page.contains("/lv present"));
        assertTrue(page.contains("/lv locate request"));
        assertTrue(page.contains("/lv present check"));
        assertTrue(page.contains("Add packed to include boxes"));
        assertTrue(page.contains("/lv locate packed"));
        config.set("carried-storage", false);
        assertFalse(here().contains("locate packed"));
        assertFalse(here().contains("Add packed to include boxes"));
        assertTrue(page.contains("/lv play to pick rock"));
        holding(Material.BLAZE_ROD, Material.CLOCK);
        assertTrue(match().contains("reaction match"));
        config.set("hand-games", false);
        assertFalse(here().contains("/lv play"));
        assertFalse(match().contains("reaction match"));
        assertTrue(page.contains("/lv measure view time"));
        assertTrue(page.contains("/lv measure request"));
        config.set("measurement-sharing", false);
        assertFalse(here().contains("measure view"));
        assertFalse(here().contains("measure request"));
        verify(friend, never()).getInventory();
        var box = lookAt(Interaction.class);
        var stack = display(Material.DIAMOND, 2);
        when(placed.displayAt(box)).thenReturn(null, stack);
        assertFalse(here().contains("sneak-punch"));
        assertTrue(here().contains("sneak-punch"));
        verify(placed, never()).hoverTarget(any());
    }

    @Test
    void suggestsDesignsOnlyAtVisibleNonMarkerStandsWhenEnabled() {
        var stand = lookAt(ArmorStand.class);
        when(stand.isVisible()).thenReturn(true);
        config.set("hover-labels", false);
        assertTrue(here().contains("trim patterns"));
        config.set("armor-designs", false);
        assertFalse(here().contains("trim patterns"));
        config.set("armor-designs", true);
        when(stand.isMarker()).thenReturn(true);
        assertFalse(here().contains("trim patterns"));
        verify(stand, never()).getItem(any());
    }

    private static PlacedStack display(Material type, int count) {
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(1);
        when(item.clone()).thenReturn(item);
        return new PlacedStack(Collections.nCopies(count, item));
    }

    @ParameterizedTest
    @CsvSource({"POTION,1,false,false,false,false", "GLASS_BOTTLE,2,false,false,true,false",
            "DIAMOND,3,true,false,true,false", "APPLE,1,true,false,false,false", "OAK_PLANKS,2,true,false,true,false",
            "CLOCK,1,true,false,false,false", "BOOK,2,true,true,false,false", "POPPY,3,true,false,true,false",
            "LANTERN,4,true,false,true,false",
            "WRITTEN_BOOK,1,true,false,false,true", "WRITTEN_BOOK,2,true,true,false,true"})
    void advertisesOnlyTheControlsForThisDisplay(Material type, int count, boolean turn, boolean cycle,
                                                boolean swap, boolean read) {
        var box = lookAt(Interaction.class);
        var stack = display(type, count);
        when(placed.displayAt(box)).thenReturn(stack);
        String before = here();
        assertFalse(before.contains("read a signed book"));
        assertFalse(before.contains("pile index"));
        assertFalse(before.contains("pull a display"));
        assertFalse(before.contains("push a display"));
        assertFalse(before.contains("matching slots"));
        assertFalse(before.contains("one replacement"));
        assertFalse(before.contains("repeat a display"));
        when(placed.canMove(stack)).thenReturn(true);
        config.set("read-placed-books", true);
        assertFalse(here().contains("pile index"));
        config.set("book-pile-index", true);
        assertFalse(here().contains("offhand feathers"));
        config.set("read-indexed-books", true);
        String page = here();
        assertEquals(cycle, page.contains("offhand feathers"));
        assertTrue(page.contains("pick up one item"));
        assertTrue(page.contains("pull a display"));
        assertTrue(page.contains("push a display"));
        assertTrue(page.contains("matching slots"));
        assertTrue(page.contains("one replacement"));
        assertEquals(stack.showsSupplies(), page.contains("repeat a display"));
        assertEquals(stack.showsSupplies(), page.contains("locate missing"));
        config.set("shelf-finder", false);
        assertFalse(here().contains("locate missing"));
        config.set("repeat-displays", false);
        assertFalse(here().contains("repeat a display"));
        assertEquals(count > 1, page.contains("sneak-punch"));
        assertEquals(turn, page.contains("stick"));
        assertEquals(cycle, page.contains("feather"));
        assertEquals(cycle, page.contains("pile index"));
        assertEquals(swap, page.contains("swap pieces clockwise"));
        assertEquals(read, page.contains("read a signed book"));
        assertEquals(type == Material.OAK_PLANKS || type == Material.DIAMOND || type == Material.POPPY || type == Material.LANTERN,
                page.contains("matching supplies"));
        assertEquals(type == Material.APPLE, page.contains("saturation per serving"));
        assertEquals(type == Material.POTION, page.contains("tabletop potions"));
        config.set("potion-readings", false);
        assertFalse(here().contains("tabletop potions"));
        config.set("food-readings", false);
        assertFalse(here().contains("saturation per serving"));
        verify(stack.top(), never()).getItemMeta();
        verify(placed, never()).hoverTarget(any());
        verify(viewer, never()).getInventory();
    }
}
