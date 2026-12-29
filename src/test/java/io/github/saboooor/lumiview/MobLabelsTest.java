package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.DyeColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.DriedGhast;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Armadillo;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Camel;
import org.bukkit.entity.CamelHusk;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cod;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Display;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Goat;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Horse;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Llama;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.Mule;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Nautilus;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.PiglinBrute;
import org.bukkit.entity.Player;
import org.bukkit.entity.PufferFish;
import org.bukkit.entity.Rabbit;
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
import org.bukkit.entity.ZombieNautilus;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MobLabelsTest {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final MobLabels labels = new MobLabels(sender, true, true);
    private final SneakInspections tools = new SneakInspections(List.of(labels));
    private final Animals animal = mock(Animals.class);
    private final World world = mock(World.class);
    private final UUID worldId = UUID.randomUUID();
    private final Player viewer = mock(Player.class);
    private final UUID viewerId = UUID.randomUUID();
    private final ItemStack clock = mock(ItemStack.class);
    private final PlayerInteractEntityEvent event = mock(PlayerInteractEntityEvent.class);

    @BeforeEach
    void setup() {
        when(world.getUID()).thenReturn(worldId);
        when(sender.nextEntityId()).thenReturn(11, 12);
        when(animal.getWorld()).thenReturn(world);
        when(animal.isValid()).thenReturn(true);
        when(animal.getHeight()).thenReturn(.8);
        when(animal.getLocation()).thenAnswer(i -> new Location(world, 3, 64, 2));
        when(animal.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.getUniqueId()).thenReturn(viewerId);
        when(viewer.getWorld()).thenReturn(world);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 4, 65, 2));
        when(viewer.canSee(animal)).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(true);
        when(viewer.isSneaking()).thenReturn(true);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(clock);
        var offhand = mock(ItemStack.class);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.getType()).thenReturn(Material.AIR);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(event.getPlayer()).thenReturn(viewer);
        when(event.getRightClicked()).thenReturn(animal);
    }

    @Test
    void roundsTimersUpAndAvoidsPromisingBreedingForEveryAdult() {
        when(animal.getAge()).thenReturn(-1381, 1, 0, -1, 30);
        assertEquals(Component.text("Growing · 1m 10s", NamedTextColor.GOLD), MobLabels.status(animal));
        assertEquals(Component.text("Cooldown · 1s", NamedTextColor.GOLD), MobLabels.status(animal));
        assertEquals(Component.text("Adult", NamedTextColor.GREEN), MobLabels.status(animal));
        when(animal.getAgeLock()).thenReturn(true);
        assertEquals(Component.text("Baby · Age locked", NamedTextColor.GRAY), MobLabels.status(animal));
        assertEquals(Component.text("Adult · Age locked", NamedTextColor.GRAY), MobLabels.status(animal));
        when(animal.getLoveModeTicks()).thenReturn(41);
        assertEquals(Component.text("In love · 3s", NamedTextColor.LIGHT_PURPLE), MobLabels.status(animal));
    }

    @Test
    void showsTheEggTimerAlongsideBreedingStatusOnlyForLayingChickens() {
        Chicken hen = mock(Chicken.class);
        when(hen.getAge()).thenReturn(-1, 0, 21, 0);
        when(hen.isChickenJockey()).thenReturn(true, false);
        when(hen.getEggLayTime()).thenReturn(1201, 0);
        assertEquals(Component.text("Growing · 1s", NamedTextColor.GOLD), MobLabels.status(hen));
        assertEquals(Component.text("Adult", NamedTextColor.GREEN), MobLabels.status(hen));
        verify(hen, never()).getEggLayTime();
        assertEquals(Component.text("Cooldown · 2s", NamedTextColor.GOLD)
                .append(Component.newline()).append(Component.text("Next egg · 1m 1s", NamedTextColor.AQUA)),
                MobLabels.status(hen));
        assertEquals(adultWith("Egg due"), MobLabels.status(hen));
        verify(hen, never()).setEggLayTime(anyInt());
    }

    private static Component adultWith(String text) {
        return Component.text("Adult", NamedTextColor.GREEN)
                .append(Component.newline()).append(Component.text(text, NamedTextColor.AQUA));
    }

    @Test
    void onlyAVisibleAdultSheepAndAnOffhandWoolSampleTriggerThePrediction() {
        var sheep = mock(Sheep.class);
        when(event.getRightClicked()).thenReturn(sheep);
        when(sheep.getWorld()).thenReturn(world);
        when(sheep.getLocation()).thenAnswer(call -> new Location(world, 3, 64, 2));
        when(sheep.isValid()).thenReturn(true);
        when(viewer.canSee(sheep)).thenReturn(true);
        when(sheep.isTrackedBy(viewer)).thenReturn(false, true);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.BLUE_WOOL);
        when(sheep.getAge()).thenReturn(-1);
        labels.onInspect(event);
        labels.onInspect(event);
        when(sheep.getAge()).thenReturn(0);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.BLUE_CARPET);
        labels.onInspect(event);
        verify(sheep, never()).getColor();
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.BLUE_WOOL);
        when(sheep.getColor()).thenReturn(null, DyeColor.WHITE);
        var text = Component.text("Light blue");
        try (var colors = mockStatic(LambColor.class)) {
            colors.when(() -> LambColor.sample(Material.BLUE_WOOL)).thenReturn(DyeColor.BLUE);
            colors.when(() -> LambColor.preview(viewer, DyeColor.WHITE, DyeColor.BLUE)).thenReturn(text);
            labels.onInspect(event);
            labels.onInspect(event);
            verify(viewer).sendActionBar(text);
            colors.verify(() -> LambColor.preview(viewer, DyeColor.WHITE, DyeColor.BLUE));
        }
        verify(sheep, never()).setColor(any());
        verify(sheep, never()).setLoveModeTicks(anyInt());
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test
    void showsCurrentFarmResourcesWithoutUsingThemOrRevealingStewEffects() {
        var sheep = mock(Sheep.class);
        when(sheep.readyToBeSheared()).thenReturn(false, true);
        assertEquals(adultWith("Sheared"), MobLabels.status(sheep));
        assertEquals(adultWith("Ready to shear"), MobLabels.status(sheep));
        verify(sheep, never()).shear();

        var cow = mock(MushroomCow.class);
        when(cow.hasEffectsForNextStew()).thenReturn(false, true);
        assertEquals(Component.text("Adult", NamedTextColor.GREEN), MobLabels.status(cow));
        assertEquals(adultWith("Suspicious stew ready"), MobLabels.status(cow));
        verify(cow, never()).getStewEffects();

        var bee = mock(Bee.class);
        when(bee.hasNectar()).thenReturn(true, false);
        assertEquals(adultWith("Carrying nectar"), MobLabels.status(bee));
        assertEquals(Component.text("Adult", NamedTextColor.GREEN), MobLabels.status(bee));
        verify(bee, never()).getHive();

        var turtle = mock(Turtle.class);
        when(turtle.hasEgg()).thenReturn(true);
        when(turtle.isLayingEgg()).thenReturn(false, true);
        assertEquals(adultWith("Carrying eggs"), MobLabels.status(turtle));
        assertEquals(adultWith("Laying eggs"), MobLabels.status(turtle));

        var goat = mock(Goat.class);
        when(goat.hasLeftHorn()).thenReturn(true, false);
        assertEquals(adultWith("Horns 1/2"), MobLabels.status(goat));
        assertEquals(adultWith("Horns 0/2"), MobLabels.status(goat));
    }

    @Test
    void calculatesPotentialAndEquippedPackCapacityWithoutInspectingInventories() {
        var llama = mock(Llama.class);
        when(llama.getStrength()).thenReturn(1, 5);
        when(llama.getDomestication()).thenReturn(22);
        when(llama.getMaxDomestication()).thenReturn(70);
        when(llama.isTamed()).thenReturn(false, true);
        when(llama.isCarryingChest()).thenReturn(false, true);
        assertEquals(adultWith("Temper 22/70 · With chest 3 slots"), MobLabels.status(llama));
        assertEquals(adultWith("Tamed · Chest 15 slots"), MobLabels.status(llama));
        verify(llama, never()).getInventory();
        verify(llama, never()).getOwner();
        var donkey = mock(Donkey.class);
        var mule = mock(Mule.class);
        when(donkey.isTamed()).thenReturn(true);
        when(mule.isTamed()).thenReturn(true);
        when(mule.isCarryingChest()).thenReturn(true);
        assertEquals(adultWith("Tamed · With chest 15 slots"), MobLabels.status(donkey));
        assertEquals(adultWith("Tamed · Chest 15 slots"), MobLabels.status(mule));
        verify(donkey, never()).getInventory();
        verify(mule, never()).getInventory();
    }

    @Test
    void differencesUseTheSameRoundedUnitsAsTheHorseReading() {
        var current = new HorseTraits(11.5, .24012, .7503);
        var result = current.compare(new HorseTraits(12.5, .22791, .74997));
        assertEquals("♥ -1.0 · Speed +0.012 · Jump =", PlainTextComponentSerializer.plainText().serialize(result));
        assertEquals(NamedTextColor.RED, result.children().getFirst().color());
        assertEquals(NamedTextColor.GREEN, result.children().get(2).color());
        assertEquals(NamedTextColor.GRAY, result.children().getLast().color());
    }

    private Horse aimedHorse() {
        return aimedAnimal(mock(Horse.class), Material.SADDLE);
    }

    private <T extends LivingEntity> T aimedAnimal(T target, Material held) {
        when(target.getUniqueId()).thenReturn(UUID.randomUUID());
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(target.getWorld()).thenReturn(world);
        when(target.isValid()).thenReturn(true);
        when(target.getHeight()).thenReturn(1.6);
        when(target.getLocation()).thenAnswer(call -> new Location(world, 4, 64, 5));
        when(target.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.canSee(target)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(target) ? new RayTraceResult(new Vector(4, 65, 5), target) : null;
                });
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.CLOCK);
        when(clock.getType()).thenReturn(held);
        return target;
    }

    @Test
    void shearsResolveOneVisibleMobWithoutAlsoTracingAHive() {
        var cow = aimedAnimal(mock(MushroomCow.class), Material.SHEARS);
        when(cow.readyToBeSheared()).thenReturn(true);
        when(cow.hasEffectsForNextStew()).thenReturn(true);
        var harvest = new HarvestInspection(true, true);
        var event = new PlayerToggleSneakEvent(viewer, true);
        new SneakInspections(List.of(labels, harvest)).onSneak(event);
        verify(viewer).sendActionBar(Component.text("Collect stew first · Shearing turns it into a cow", NamedTextColor.GOLD));
        verify(viewer).getEyeLocation();
        when(cow.isTrackedBy(viewer)).thenReturn(false);
        harvest.inspect(viewer, clock);
        when(clock.getType()).thenReturn(Material.GLASS_BOTTLE);
        new HarvestInspection(true, false).inspect(viewer, clock);
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verify(cow).readyToBeSheared();
        verify(cow, never()).shear();
        verify(clock, never()).setAmount(anyInt());
        assertFalse(event.isCancelled());
    }

    @Test
    void hiddenSamplesAndUntrackedMobsRevealNoFroglightInformation() {
        var frog = aimedAnimal(mock(Frog.class), Material.OCHRE_FROGLIGHT);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true, false);
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(viewer, never()).getEyeLocation();
            when(frog.isTrackedBy(viewer)).thenReturn(false);
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(frog, never()).getVariant();
            var cube = aimedAnimal(mock(MagmaCube.class), Material.MAGMA_CREAM);
            when(cube.isInvisible()).thenReturn(true);
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(cube, never()).getSize();
            new MobLabels(sender, false, true).inspect(viewer, clock);
            verify(viewer, times(2)).getEyeLocation();
        }
        verify(viewer, never()).sendActionBar(any(Component.class));
    }

    @Test
    void ironOnlyChecksVisibleGolemsAndNeverAppliesARepair() {
        var golem = aimedAnimal(mock(IronGolem.class), Material.IRON_INGOT);
        when(clock.getAmount()).thenReturn(2);
        var repair = Component.text("One ingot · 20.0 → 32.5 ♥ · 3 to full", NamedTextColor.YELLOW);
        assertEquals(repair, Healing.preview("One ingot", 40, 100, 25, 2));
        try (var components = mockStatic(ItemComponents.class); var healing = mockStatic(Healing.class)) {
            new MobLabels(sender, false, true).inspect(viewer, clock);
            when(viewer.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
            components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true, false);
            labels.inspect(viewer, clock);
            labels.inspect(viewer, clock);
            when(golem.isInvisible()).thenReturn(true, false);
            labels.inspect(viewer, clock);
            healing.verifyNoInteractions();
            healing.when(() -> Healing.iron(golem, 2)).thenReturn(repair);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(repair);
            when(viewer.getGameMode()).thenReturn(GameMode.CREATIVE);
            labels.inspect(viewer, clock);
            healing.verify(() -> Healing.iron(golem, Integer.MAX_VALUE));
        }
        verify(golem, never()).setHealth(anyDouble());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void eachMobGestureUsesOneEyePositionForTracingAndVisibility() {
        aimedAnimal(mock(Bee.class), Material.BEEHIVE);
        labels.inspect(viewer, clock);
        aimedAnimal(mock(Turtle.class), Material.SEAGRASS);
        labels.inspect(viewer, clock);
        var sniffer = aimedAnimal(mock(Sniffer.class), Material.PITCHER_POD);
        when(sniffer.getState()).thenReturn(Sniffer.State.IDLING);
        labels.inspect(viewer, clock);
        verify(viewer, times(3)).getEyeLocation();
        verify(viewer, times(3)).sendActionBar(any(Component.class));
    }

    @ParameterizedTest
    @CsvSource({
        "300,16s", "21,3s", "0,1s", "-19,1s", "-20,0s", "-2147483648,0s", "2147483647,1789569m 44s"
    })
    void aShellAndWaterBucketTimeTheNextDryHitWithoutChangingTheFish(int air, String time) {
        var fish = aimedAnimal(mock(Cod.class), Material.NAUTILUS_SHELL);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.WATER_BUCKET);
        when(fish.getRemainingAir()).thenReturn(air);
        when(fish.isInRain()).thenReturn(true);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        verify(viewer).sendActionBar(Component.text("Drying · Damage in ~" + time + " · No bucket record", NamedTextColor.RED));
        verify(fish, never()).getSchoolLeader();
        verify(fish, never()).setRemainingAir(anyInt());
        verify(fish, never()).setFromBucket(anyBoolean());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void rescueRespectsAxolotlRainAndSkipsTadpolesConstantBucketFlag() {
        var axolotl = aimedAnimal(mock(Axolotl.class), Material.NAUTILUS_SHELL);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.WATER_BUCKET);
        when(axolotl.isInRain()).thenReturn(true, false);
        when(axolotl.isFromBucket()).thenReturn(true);
        when(axolotl.getRemainingAir()).thenReturn(6000);
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("In rain · From bucket", NamedTextColor.AQUA));
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Drying · Damage in ~5m 1s · From bucket", NamedTextColor.RED));
        var tadpole = aimedAnimal(mock(Tadpole.class), Material.NAUTILUS_SHELL);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.WATER_BUCKET);
        when(tadpole.isInWater()).thenReturn(true);
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("In water · Tadpole", NamedTextColor.AQUA));
        verify(tadpole, never()).isFromBucket();
        verify(tadpole, never()).getRemainingAir();
    }

    @Test
    void rescueRequiresAVisibleLivingTargetAndWithholdsDamageEstimatesForInvulnerableFish() {
        var fish = aimedAnimal(mock(PufferFish.class), Material.NAUTILUS_SHELL);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.WATER_BUCKET);
        when(fish.isDead()).thenReturn(true, false);
        when(fish.isTrackedBy(viewer)).thenReturn(false, true);
        when(fish.isMarkedInvulnerable()).thenReturn(true);
        for (int i = 0; i < 3; i++) labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Out of water · Invulnerable · No bucket record", NamedTextColor.YELLOW));
        verify(viewer).sendActionBar(any(Component.class));
        verify(fish, never()).getRemainingAir();
        verify(fish, never()).getBaseBucketItem();
    }

    @Test
    void aShellDistinguishesAFreeFishFromTheLeaderWithoutScanningNeighbors() {
        var fish = aimedAnimal(mock(Cod.class), Material.NAUTILUS_SHELL);
        when(fish.getSchoolSize()).thenReturn(1, 4, 0);
        when(fish.getMaxSchoolSize()).thenReturn(8);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        labels.inspect(viewer, clock);
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Swimming alone · 1/8", NamedTextColor.AQUA));
        verify(viewer).sendActionBar(Component.text("School leader · 4/8", NamedTextColor.AQUA));
        verify(viewer, times(2)).sendActionBar(any(Component.class));
        verify(fish, never()).getNearbyEntities(anyDouble(), anyDouble(), anyDouble());
        verify(fish, never()).customName();
        verify(fish, never()).stopFollowing();
        verifyNoInteractions(sender);
    }

    @Test
    void aFollowerReadsItsVisibleLeadersCountAndOnlyMarksThatFishForTheViewer() {
        var leader = aimedAnimal(mock(Salmon.class), Material.NAUTILUS_SHELL);
        var fish = aimedAnimal(mock(Salmon.class), Material.NAUTILUS_SHELL);
        when(fish.getSchoolLeader()).thenReturn(leader);
        when(leader.getLocation()).thenReturn(new Location(world, 5, 64, 5));
        when(leader.getHeight()).thenReturn(.5);
        when(leader.getSchoolSize()).thenReturn(4);
        when(leader.getMaxSchoolSize()).thenReturn(5);
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Following · School 4/5", NamedTextColor.AQUA));
        verify(viewer).spawnParticle(eq(Particle.DUST), eq(new Location(world, 5, 64.25, 5)),
                eq(1), eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(fish, never()).getSchoolSize();
        verify(fish, never()).startFollowing(any());
        verify(leader, never()).getVariant();
    }

    @Test
    void aShellNeverDisclosesTheCountOrPositionOfAnUnavailableLeader() {
        var leader = aimedAnimal(mock(TropicalFish.class), Material.NAUTILUS_SHELL);
        var fish = aimedAnimal(mock(TropicalFish.class), Material.NAUTILUS_SHELL);
        when(fish.getSchoolLeader()).thenReturn(leader);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(fish.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(fish, never()).getSchoolLeader();
        when(leader.isValid()).thenReturn(false, true);
        when(leader.isDead()).thenReturn(true, false);
        when(leader.isInvisible()).thenReturn(true, false);
        when(viewer.canSee(leader)).thenReturn(false, true);
        when(leader.isTrackedBy(viewer)).thenReturn(false, true);
        when(leader.getLocation()).thenReturn(new Location(world, 4, 64, 12), new Location(world, 4, 64, 7));
        when(world.rayTraceBlocks(any(), any(), anyDouble(), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(mock(RayTraceResult.class));
        for (int i = 0; i < 7; i++) labels.inspect(viewer, clock);
        verify(world).rayTraceBlocks(any(), any(), anyDouble(), eq(FluidCollisionMode.NEVER), eq(false));
        verify(viewer, times(7)).sendActionBar(Component.text("Following · Leader out of sight", NamedTextColor.GRAY));
        verify(leader, never()).getSchoolSize();
        verify(viewer, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void nameTagsIdentifyVisibleAquariumAnimalsWithoutNamingOrCatchingThem() {
        var salmon = aimedAnimal(mock(Salmon.class), Material.NAME_TAG);
        when(salmon.getVariant()).thenReturn(Salmon.Variant.LARGE);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        verify(viewer).sendActionBar(Component.text("Salmon · large", NamedTextColor.AQUA));
        var axolotl = aimedAnimal(mock(Axolotl.class), Material.NAME_TAG);
        when(axolotl.getVariant()).thenReturn(Axolotl.Variant.WILD);
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Axolotl · wild", NamedTextColor.AQUA));
        verify(salmon, never()).customName();
        verify(axolotl, never()).customName();
        verify(clock, never()).setAmount(anyInt());
        verifyNoInteractions(sender);
    }

    @Test
    void theBucketNameAndSwatchesDescribeTheFishInBodyThenMarkingOrder() {
        var fish = aimedAnimal(mock(TropicalFish.class), Material.NAME_TAG);
        when(fish.getPattern()).thenReturn(TropicalFish.Pattern.KOB);
        when(fish.getBodyColor()).thenReturn(DyeColor.LIGHT_BLUE);
        when(fish.getPatternColor()).thenReturn(DyeColor.YELLOW);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.fishName(TropicalFish.Pattern.KOB, DyeColor.LIGHT_BLUE, DyeColor.YELLOW))
                    .thenReturn(Component.text("Fish type"));
            labels.inspect(viewer, clock);
        }
        var text = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendActionBar(text.capture());
        assertEquals("Fish type · Body ■ color.minecraft.light_blue · Markings ■ color.minecraft.yellow",
                PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        verify(fish, never()).customName();
        verify(fish, never()).setPattern(any());
    }

    @Test
    void bucketComparisonsRequireVisibleDetailsAndTheSameKindOfAnimal() {
        var salmon = aimedAnimal(mock(Salmon.class), Material.AXOLOTL_BUCKET);
        when(salmon.getVariant()).thenReturn(Salmon.Variant.MEDIUM);
        try (var components = mockStatic(ItemComponents.class)) {
            labels.inspect(viewer, clock);
            verify(salmon, never()).getVariant();
            when(clock.getType()).thenReturn(Material.SALMON_BUCKET);
            components.when(() -> ItemComponents.bucketVariant(clock)).thenReturn(null, Salmon.Variant.MEDIUM);
            labels.inspect(viewer, clock);
            verify(viewer, never()).sendActionBar(any(Component.class));
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(viewer).sendActionBar(Component.text("Salmon · Both medium", NamedTextColor.GREEN));
            var axolotl = aimedAnimal(mock(Axolotl.class), Material.AXOLOTL_BUCKET);
            when(axolotl.getVariant()).thenReturn(Axolotl.Variant.CYAN);
            components.when(() -> ItemComponents.bucketVariant(clock)).thenReturn(Axolotl.Variant.BLUE);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Bucket · blue / Axolotl · cyan", NamedTextColor.YELLOW));
            verify(axolotl, never()).setVariant(any());
        }
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void aFishBucketChecksOnlyTheThreeAppearanceFields() {
        var fish = aimedAnimal(mock(TropicalFish.class), Material.TROPICAL_FISH_BUCKET);
        when(fish.getPattern()).thenReturn(TropicalFish.Pattern.KOB);
        when(fish.getBodyColor()).thenReturn(DyeColor.RED);
        when(fish.getPatternColor()).thenReturn(DyeColor.BLUE);
        try (var components = mockStatic(ItemComponents.class)) {
            var same = new Aquarium.Fish(TropicalFish.Pattern.KOB, DyeColor.RED, DyeColor.BLUE);
            var reversed = new Aquarium.Fish(TropicalFish.Pattern.KOB, DyeColor.BLUE, DyeColor.RED);
            var other = new Aquarium.Fish(TropicalFish.Pattern.BETTY, DyeColor.RED, DyeColor.BLUE);
            components.when(() -> ItemComponents.fishBucket(clock)).thenReturn(null, same, reversed, other);
            labels.inspect(viewer, clock);
            verify(viewer, never()).sendActionBar(any(Component.class));
            for (int i = 0; i < 3; i++) labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Same pattern and colors", NamedTextColor.GREEN));
            verify(viewer).sendActionBar(Component.text("Different · body color, marking color", NamedTextColor.YELLOW));
            verify(viewer).sendActionBar(Component.text("Different · pattern", NamedTextColor.YELLOW));
            components.verify(() -> ItemComponents.fishName(any(), any(), any()), never());
        }
        verify(clock, never()).getItemMeta();
        verify(fish, never()).customName();
    }

    @Test
    void aquariumChecksRequireAnimalHintsAndAVisibleTrackedTarget() {
        var fish = aimedAnimal(mock(TropicalFish.class), Material.NAME_TAG);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(fish.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        when(fish.isTrackedBy(viewer)).thenReturn(false);
        labels.inspect(viewer, clock);
        verify(fish, never()).getPattern();
        verify(viewer, never()).sendActionBar(any(Component.class));
    }

    @ParameterizedTest
    @CsvSource({
        "0,1,Frog in 20m 0s · 1 → 18m 0s",
        "0,8,Frog in 20m 0s · 1 → 18m 0s · 8 → 8m 39s",
        "0,64,Frog in 20m 0s · 1 → 18m 0s · 51 → 9s",
        "1,2147483647,Frog in 20m 0s · 1 → 18m 1s · 51 → 10s",
        "23800,64,Frog in 10s · 1 → 9s",
        "23801,64,Frog in 10s · Save your slime",
        "23999,1,Frog in 1s · Save your slime",
        "24000,1,Tadpole · Growth due",
        "-2147483648,1,Tadpole · Custom age"
    })
    void slimeballsPreviewTheFirstFeedAndStopAtTheLastUsefulPortion(int age, int amount, String text) {
        var tadpole = aimedAnimal(mock(Tadpole.class), Material.SLIME_BALL);
        when(tadpole.getAge()).thenReturn(age);
        when(clock.getAmount()).thenReturn(amount);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.frogFood(clock)).thenReturn(true);
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        }
        verify(viewer).sendActionBar(Component.text(text, text.contains("→") ? NamedTextColor.AQUA : NamedTextColor.GRAY));
        verify(tadpole, never()).setAge(anyInt());
        verify(clock, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"false,true,true,Regular goat,Horns 2/2,Same group", "true,true,false,Screaming goat,Horns 1/2,Other group",
            "true,false,true,Screaming goat,Horns 1/2,Same group", "false,false,false,Regular goat,Horns 0/2,Other group"})
    void aHeldHornChecksGoatFamilyAndRemainingHorns(boolean screaming, boolean left, boolean right, String family,
                                                    String count, String group) {
        var goat = aimedAnimal(mock(Goat.class), Material.GOAT_HORN);
        when(goat.isScreaming()).thenReturn(screaming);
        when(goat.hasLeftHorn()).thenReturn(left);
        when(goat.hasRightHorn()).thenReturn(right);
        var horn = new ItemComponents.Horn(Component.text("Signal"), group.equals("Same group"));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.horn(clock, screaming)).thenReturn(horn);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text(family + " · " + count + " · ", NamedTextColor.GOLD)
                    .append(horn.name()).append(Component.text(" · " + group,
                            horn.sameGroup() ? NamedTextColor.GREEN : NamedTextColor.YELLOW)));
        }
        verify(goat, never()).ram(any());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void youngGoatsShowTheHornGroupWithoutCheckingForAdultHorns() {
        var goat = aimedAnimal(mock(Goat.class), Material.GOAT_HORN);
        when(goat.getAge()).thenReturn(-10);
        var horn = new ItemComponents.Horn(Component.text("Sample"), true);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.horn(clock, false)).thenReturn(horn);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Regular goat · Growing · ", NamedTextColor.GOLD)
                    .append(horn.name()).append(Component.text(" · Same group", NamedTextColor.GREEN)));
        }
        verify(goat, never()).hasLeftHorn();
        verify(goat, never()).hasRightHorn();
    }

    @Test
    void seagrassPointsFromTheViewerToHomeWithoutOpeningTheDestinationChunk() {
        var turtle = aimedAnimal(mock(Turtle.class), Material.SEAGRASS);
        when(viewer.getLocation()).thenReturn(new Location(world, 4, 64, 2));
        when(turtle.hasEgg()).thenReturn(true);
        when(turtle.isGoingHome()).thenReturn(true);
        when(turtle.getHome()).thenReturn(new Location(world, 4, 66, -100));
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(turtle.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(turtle, never()).getHome();
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Returning with eggs · Home · ", NamedTextColor.GOLD)
                .append(Component.text("N · 102 blocks · 2 above", NamedTextColor.AQUA)));
        verify(world, never()).getChunkAt(anyInt(), anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(turtle, never()).setHome(any());
        verify(turtle, never()).setHasEgg(anyBoolean());
    }

    @Test
    void nestingRangeUsesTheTurtlesPositionAndTheHomeBlocksCenterInThreeDimensions() {
        var turtle = mock(Turtle.class);
        var home = new Location(world, -8, 51, -4);
        when(turtle.hasEgg()).thenReturn(true);
        when(turtle.getHome()).thenReturn(home);
        when(viewer.getLocation()).thenReturn(new Location(world, -8, 60, -4));
        when(turtle.getLocation()).thenReturn(new Location(world, -7.5, 60.499, -3.5),
                new Location(world, -7.5, 60.5, -3.5));
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Carrying eggs · Near home · Needs sand with air above", plain.serialize(MobLabels.nesting(viewer, turtle)));
        assertEquals("Carrying eggs · Home · 9 below", plain.serialize(MobLabels.nesting(viewer, turtle)));
        assertEquals(new Location(world, -8, 51, -4), home);
    }

    @Test
    void youngEmptyOrAlreadyLayingTurtlesRevealNoLocation() {
        var turtle = mock(Turtle.class);
        when(turtle.getAge()).thenReturn(-40, 0);
        when(turtle.hasEgg()).thenReturn(false, true);
        when(turtle.isLayingEgg()).thenReturn(true, false);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Growing · 2s", plain.serialize(MobLabels.nesting(viewer, turtle)));
        assertEquals("No eggs · Adult", plain.serialize(MobLabels.nesting(viewer, turtle)));
        assertEquals("Laying eggs", plain.serialize(MobLabels.nesting(viewer, turtle)));
        verify(turtle, never()).getHome();
        when(turtle.getHome()).thenReturn(new Location(null, 2, 62, 5));
        assertEquals("Carrying eggs · Home unavailable", plain.serialize(MobLabels.nesting(viewer, turtle)));
    }

    @Test
    void bowlRespectsTheNextServingEvenIfTheMooshroomChangesColor() {
        var cow = aimedAnimal(mock(MushroomCow.class), Material.BOWL);
        when(cow.getVariant()).thenReturn(MushroomCow.Variant.BROWN, MushroomCow.Variant.RED);
        when(cow.hasEffectsForNextStew()).thenReturn(false, true, false);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(cow.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(cow, never()).getAge();
        labels.inspect(viewer, clock);
        labels.inspect(viewer, clock);
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text(
                "Mushroom stew · Feed a small flower first for suspicious stew", NamedTextColor.GOLD));
        verify(viewer).sendActionBar(Component.text("Suspicious stew ready · Collect with a bowl", NamedTextColor.GREEN));
        verify(viewer).sendActionBar(Component.text(
                "Mushroom stew · Only brown mooshrooms take flowers", NamedTextColor.AQUA));
        verify(cow, times(2)).getVariant();
        verify(cow, never()).getStewEffects();
        verify(cow, never()).clearEffectsForNextStew();
    }

    @Test
    void mooshroomCalvesOnlyShowGrowthAndAgeLocks() {
        var calf = mock(MushroomCow.class);
        when(calf.getAge()).thenReturn(-81);
        when(calf.getAgeLock()).thenReturn(false, true);
        assertEquals(Component.text("Growing · 5s", NamedTextColor.GOLD), MobLabels.stew(calf));
        assertEquals(Component.text("Baby · Age locked", NamedTextColor.GRAY), MobLabels.stew(calf));
        verify(calf, never()).getVariant();
        verify(calf, never()).hasEffectsForNextStew();
    }

    @ParameterizedTest
    @ValueSource(strings = {"BEEHIVE", "BEE_NEST"})
    void findsABeesSavedHiveFromTheViewerWithoutInspectingTheDestination(String tool) {
        var bee = aimedAnimal(mock(Bee.class), Material.valueOf(tool));
        when(viewer.getLocation()).thenReturn(new Location(world, 4, 64, 2));
        when(bee.getHive()).thenReturn(new Location(world, -17, 66, 2));
        when(bee.hasNectar()).thenReturn(true);
        when(bee.getCannotEnterHiveTicks()).thenReturn(21);
        when(world.isChunkLoaded(-2, 0)).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(-2, 0))).thenReturn(true);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(bee.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(bee, never()).getHive();
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Carrying nectar", NamedTextColor.GOLD)
                .append(Component.text(" · Hive delay 2s", NamedTextColor.YELLOW))
                .append(Component.text(" · Saved hive · W · 21 blocks · 2 above", NamedTextColor.AQUA)));
        verify(bee, never()).getFlower();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void flowerPotReadsOnlyTheRememberedFlower() {
        var bee = aimedAnimal(mock(Bee.class), Material.FLOWER_POT);
        when(viewer.getLocation()).thenReturn(new Location(world, 2, 66, 2));
        when(bee.getFlower()).thenReturn(null, new Location(world, 2, 64, 2));
        labels.inspect(viewer, clock);
        labels.inspect(viewer, clock);
        var empty = Component.text("No nectar", NamedTextColor.GRAY);
        verify(viewer).sendActionBar(empty.append(Component.text(" · No flower saved", NamedTextColor.GRAY)));
        verify(viewer).sendActionBar(empty.append(Component.text(" · Saved flower · 2 below", NamedTextColor.AQUA)));
        verify(bee, never()).getHive();
        verify(bee, never()).getCannotEnterHiveTicks();
        verify(bee, never()).setFlower(any());
    }

    @Test
    void aHiveInAnotherWorldOrAnUnavailableChunkHasNoDirections() {
        var bee = mock(Bee.class);
        var far = new Location(world, 16, 65, 2);
        var other = mock(World.class);
        when(bee.getHive()).thenReturn(null, new Location(other, 1, 65, 2), far, far);
        when(world.isChunkLoaded(1, 0)).thenReturn(false, true);
        var empty = Component.text("No nectar", NamedTextColor.GRAY);
        assertEquals(empty.append(Component.text(" · No hive saved", NamedTextColor.GRAY)), HiveReading.memory(viewer, bee, false));
        for (int i = 0; i < 3; i++) {
            assertEquals(empty.append(Component.text(" · Hive out of view", NamedTextColor.GRAY)), HiveReading.memory(viewer, bee, false));
        }
        verify(viewer, never()).getLocation();
        verify(other, never()).isChunkLoaded(anyInt(), anyInt());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @ParameterizedTest
    @CsvSource({"1,Brush may break", "16,Brush may break", "17,2 uses at base cost", "64,4 uses at base cost",
            "65,5 uses at base cost", "2147483647,134217728 uses at base cost"})
    void estimatesBrushUsesIncludingTheOneThatBreaksIt(int left, String detail) {
        var adult = aimedAnimal(mock(Armadillo.class), Material.BRUSH);
        when(adult.getAge()).thenReturn(200);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.toolWear(clock)).thenReturn(new ItemComponents.Wear(0, left));
            new BrushInspection(null, false, false, true, true, true).inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Armadillo · Can brush", NamedTextColor.GREEN)
                    .append(Component.text(" · " + detail, left <= 16 ? NamedTextColor.GOLD : NamedTextColor.AQUA)));
        }
        verify(adult, never()).rollOut();
        verify(adult, never()).rollUp();
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void armadilloReadingsRespectVisibilityAgeCreativeAndHiddenDurability() {
        var target = aimedAnimal(mock(Armadillo.class), Material.BRUSH);
        var tool = new BrushInspection(null, false, false, false, false, true);
        new BrushInspection(null, false, false, true, true, false).inspect(viewer, clock);
        when(target.isInvisible()).thenReturn(true, false);
        tool.inspect(viewer, clock);
        when(viewer.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL, GameMode.CREATIVE, GameMode.SURVIVAL);
        tool.inspect(viewer, clock);
        verify(target, never()).getAge();
        when(target.getAge()).thenReturn(-21, 0);
        try (var components = mockStatic(ItemComponents.class)) {
            tool.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Growing · 2s", NamedTextColor.GOLD));
            var ready = Component.text("Armadillo · Can brush", NamedTextColor.GREEN);
            tool.inspect(viewer, clock);
            verify(viewer).sendActionBar(ready.append(Component.text(" · No wear in Creative", NamedTextColor.AQUA)));
            components.verifyNoInteractions();
            tool.inspect(viewer, clock);
            verify(viewer).sendActionBar(ready);
            components.verify(() -> ItemComponents.toolWear(clock));
        }
    }

    @Test
    void testsOnlyTheAimedRamBlockAndStopsAtUnsentChunks() {
        when(clock.getType()).thenReturn(Material.GOAT_HORN);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.STONE, Material.COBBLESTONE);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 5), block, BlockFace.NORTH));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.snapsHorn(Material.STONE)).thenReturn(true);
            new MobLabels(sender, false, true).inspect(viewer, clock);
            when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false, true);
            labels.inspect(viewer, clock);
            verify(viewer, never()).sendActionBar(any(Component.class));
            labels.inspect(viewer, clock);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("This block can break a goat horn", NamedTextColor.GREEN));
            verify(viewer).sendActionBar(Component.text("This block cannot break a goat horn", NamedTextColor.YELLOW));
            verify(block, never()).getRelative(any(BlockFace.class));
            components.verify(() -> ItemComponents.snapsHorn(Material.COBBLESTONE));
        }
    }

    @Test
    void hiddenHornsAndDisabledAnimalChecksStaySilent() {
        var goat = aimedAnimal(mock(Goat.class), Material.GOAT_HORN);
        try (var components = mockStatic(ItemComponents.class)) {
            new MobLabels(sender, false, true).inspect(viewer, clock);
            when(goat.isInvisible()).thenReturn(true, false);
            labels.inspect(viewer, clock);
            components.verifyNoInteractions();
            labels.inspect(viewer, clock);
            components.verify(() -> ItemComponents.horn(clock, false));
            verify(viewer, never()).sendActionBar(any(Component.class));
        }
    }

    @Test
    void pitcherPodChecksOnlyTheAimedMaterialEvenWithoutASniffer() {
        when(clock.getType()).thenReturn(Material.PITCHER_POD);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var block = mock(Block.class);
        when(block.getType()).thenReturn(Material.MOSS_BLOCK, Material.STONE);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 5), block, BlockFace.UP));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.snifferSoil(Material.MOSS_BLOCK)).thenReturn(true);
            new MobLabels(sender, false, true).inspect(viewer, clock);
            when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false, true);
            labels.inspect(viewer, clock);
            components.verifyNoInteractions();
            labels.inspect(viewer, clock);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Sniffer · Diggable material", NamedTextColor.GREEN));
            verify(viewer).sendActionBar(Component.text("Sniffer · Unsuitable material", NamedTextColor.YELLOW));
            components.verify(() -> ItemComponents.snifferSoil(Material.STONE));
        }
        verify(block, never()).getRelative(any(BlockFace.class));
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void pitcherPodInspectsOnlyVisibleSniffersAndNeverAsksForANewDigLocation() {
        var sniffer = aimedAnimal(mock(Sniffer.class), Material.PITCHER_POD);
        when(sniffer.getState()).thenReturn(Sniffer.State.DIGGING);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(sniffer.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(sniffer, never()).getExploredLocations();
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Sniffer · Digging", NamedTextColor.GOLD)
                .append(Component.text(" · No visible dig sites", NamedTextColor.GRAY)));
        verify(sniffer, never()).findPossibleDigLocation();
        verify(sniffer, never()).canDig();
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void aLargeMobCanBeInReachEvenWithItsOverheadLabelOutOfRange() {
        var ghast = aimedAnimal(mock(HappyGhast.class), Material.SNOWBALL);
        when(ghast.getLocation()).thenAnswer(c -> new Location(world, 4, 65, 10));
        when(ghast.getHeight()).thenReturn(4.0);
        when(ghast.getZ()).thenReturn(10.0);
        var side = new RayTraceResult(new Vector(4, 65, 8), ghast);
        var far = new RayTraceResult(new Vector(4, 65, 8.01), ghast);
        doReturn(far, side).when(world).rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER),
                eq(false), eq(0.0), any());
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(clock)).thenReturn(false);
            labels.inspect(viewer, clock);
            verify(ghast, never()).getAge();
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Happy ghast · Adult", NamedTextColor.GREEN));
            assertNull(MobLabels.visiblePoint(viewer, ghast));
            when(viewer.getEyeLocation()).thenReturn(new Location(world, 4, 65, 8));
            when(ghast.getZ()).thenReturn(16.0);
            when(ghast.getLocation()).thenReturn(new Location(world, 4, 65, 16));
            doReturn(new RayTraceResult(new Vector(4, 65, 14), ghast)).when(world).rayTrace(
                    any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any());
            labels.inspect(viewer, clock);
            verify(ghast).getAge();
        }
    }

    @ParameterizedTest
    @CsvSource({"25, 4 boosts", "15, 3 boosts", "14, 2 boosts", "8, 2 boosts", "7, Last boost", "1, Last boost"})
    void aPigCanUseTheLastPartOfARodEvenBelowTheNormalCost(int left, String expected) {
        var pig = aimedAnimal(mock(Pig.class), Material.CARROT_ON_A_STICK);
        when(pig.getSteerMaterial()).thenReturn(Material.CARROT_ON_A_STICK);
        when(pig.isAdult()).thenReturn(true);
        when(pig.hasSaddle()).thenReturn(true);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.toolWear(clock)).thenReturn(new ItemComponents.Wear(25 - left, 25));
            labels.inspect(viewer, clock);
        }
        var text = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendActionBar(text.capture());
        assertEquals("Pig · Saddled · " + expected + " at base cost", PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        verify(pig, never()).setBoostTicks(anyInt());
        verify(pig, never()).setSaddle(anyBoolean());
        verify(clock, never()).setAmount(anyInt());
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @CsvSource({"0, Boost ~7s", "119, Boost ~2s", "120, Boost ~1s", "139, Boost ~1s", "140, Boost ending", "141, Boost ending"})
    void shiveringStridersShowRemainingBoostAndOneDurabilityPerUse(int elapsed, String expected) {
        var strider = mock(Strider.class);
        when(clock.getType()).thenReturn(Material.WARPED_FUNGUS_ON_A_STICK);
        when(strider.getSteerMaterial()).thenReturn(Material.WARPED_FUNGUS_ON_A_STICK);
        when(strider.isAdult()).thenReturn(true);
        when(strider.hasSaddle()).thenReturn(true);
        when(strider.getBoostTicks()).thenReturn(140);
        when(strider.getCurrentBoostTicks()).thenReturn(elapsed);
        when(strider.isShivering()).thenReturn(true);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.toolWear(clock)).thenReturn(new ItemComponents.Wear(87, 100));
            assertEquals("Strider · Shivering · " + expected + " · 13 boosts at base cost",
                    PlainTextComponentSerializer.plainText().serialize(MountBoost.reading(strider, clock, false)));
        }
        verify(strider, never()).setCurrentBoostTicks(anyInt());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void saddleChecksCamelsWithoutReplacingHorseMarksOrOpeningAnInventory(boolean offhandClock) {
        var camel = aimedAnimal(mock(Camel.class), Material.SADDLE);
        when(camel.getType()).thenReturn(EntityType.CAMEL);
        var gear = mock(EntityEquipment.class);
        when(camel.getEquipment()).thenReturn(gear);
        when(camel.isAdult()).thenReturn(true);
        when(camel.isSitting()).thenReturn(true);
        if (!offhandClock) when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.AIR);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.permitsSaddle(EntityType.CAMEL)).thenReturn(true);
            components.when(() -> ItemComponents.saddle(clock)).thenReturn(false, true);
            new MobLabels(sender, false, true).inspect(viewer, clock);
            labels.inspect(viewer, clock);
            verify(camel, never()).getEquipment();
            labels.inspect(viewer, clock);
            var text = org.mockito.ArgumentCaptor.forClass(Component.class);
            verify(viewer).sendActionBar(text.capture());
            assertEquals("Camel · Saddle to steer · Sitting · Visible riders 0/2",
                    PlainTextComponentSerializer.plainText().serialize(text.getValue()));
            verify(gear).getItem(EquipmentSlot.SADDLE);
            verify(camel, never()).getInventory();
            verify(camel, never()).setSitting(anyBoolean());
            verify(clock, never()).setAmount(anyInt());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void onlyTheOwnerCanSeeANautilusSaddleOrItsVisibleRiders(boolean undead) {
        var mount = aimedAnimal(undead ? mock(ZombieNautilus.class) : mock(Nautilus.class), Material.SADDLE);
        var type = undead ? EntityType.ZOMBIE_NAUTILUS : EntityType.NAUTILUS;
        when(mount.getType()).thenReturn(type);
        when(mount.isAdult()).thenReturn(true);
        when(mount.isTamed()).thenReturn(true);
        when(mount.getOwnerUniqueId()).thenReturn(UUID.randomUUID(), viewerId);
        var gear = mock(EntityEquipment.class);
        when(mount.getEquipment()).thenReturn(gear);
        var saddle = mock(ItemStack.class);
        when(gear.getItem(EquipmentSlot.SADDLE)).thenReturn(null, saddle);
        when(viewer.isValid()).thenReturn(true);
        when(mount.getPassengers()).thenReturn(List.of(viewer));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.permitsSaddle(type)).thenReturn(true);
            components.when(() -> ItemComponents.saddle(clock)).thenReturn(false, true);
            components.when(() -> ItemComponents.saddle(saddle)).thenReturn(false, true);
            labels.inspect(viewer, clock);
            verify(mount, never()).getOwnerUniqueId();
            labels.inspect(viewer, clock);
            verify(mount, never()).getEquipment();
            verify(mount, never()).getPassengers();
            labels.inspect(viewer, clock);
            labels.inspect(viewer, clock);
            labels.inspect(viewer, clock);
            var text = org.mockito.ArgumentCaptor.forClass(Component.class);
            verify(viewer, times(2)).sendActionBar(text.capture());
            var plain = PlainTextComponentSerializer.plainText();
            var name = undead ? "Zombie nautilus" : "Nautilus";
            assertEquals(name + " · Saddle to steer · Visible riders 1/1", plain.serialize(text.getAllValues().getFirst()));
            assertEquals(name + " · Saddled · Visible riders 1/1", plain.serialize(text.getValue()));
            verify(mount, times(2)).getPassengers();
            verify(mount, never()).getInventory();
            verify(gear, never()).getItem(EquipmentSlot.BODY);
        }
    }

    @Test
    void aClockComparesOffhandHorseArmorWithoutOpeningOrChangingTheInventory() {
        var horse = aimedAnimal(mock(Horse.class), Material.CLOCK);
        var gear = mock(EntityEquipment.class);
        var worn = mock(ItemStack.class);
        var sample = viewer.getInventory().getItemInOffHand();
        when(horse.isTamed()).thenReturn(true);
        when(horse.isAdult()).thenReturn(true);
        when(horse.getType()).thenReturn(EntityType.HORSE);
        when(horse.getOwnerUniqueId()).thenReturn(viewerId);
        when(horse.getEquipment()).thenReturn(gear);
        when(gear.getItem(EquipmentSlot.BODY)).thenReturn(worn);
        when(sample.getType()).thenReturn(Material.DIAMOND_HORSE_ARMOR);
        try (var components = mockStatic(ItemComponents.class); var scores = mockStatic(HorseTraits.class)) {
            scores.when(() -> HorseTraits.read(horse)).thenReturn(new HorseTraits(12.5, .25, .7));
            components.when(() -> ItemComponents.mountArmor(sample, EntityType.HORSE)).thenReturn(new ArmorStats(11, 2, 0));
            components.when(() -> ItemComponents.mountArmor(worn, EntityType.HORSE)).thenReturn(new ArmorStats(5, 0, 0));
            new MobLabels(sender, false, true).inspect(viewer, clock);
            verify(horse, never()).getEquipment();
            labels.inspect(viewer, clock);
            var result = org.mockito.ArgumentCaptor.forClass(Component.class);
            verify(viewer).sendActionBar(result.capture());
            assertEquals("Armor 5 → 11 · Toughness 0 → 2", PlainTextComponentSerializer.plainText().serialize(result.getValue()));
            verify(horse, never()).getInventory();
            verify(gear).getItem(EquipmentSlot.BODY);
            verifyNoMoreInteractions(gear);
            verify(sample, never()).setAmount(anyInt());
        }
    }

    @Test
    void aClockChecksWildTamingOddsButSkipsSomeoneElsesPetAndHiddenWolves() {
        var wolf = aimedAnimal(mock(Wolf.class), Material.CLOCK);
        var bones = viewer.getInventory().getItemInOffHand();
        when(bones.getType()).thenReturn(Material.BONE);
        when(bones.getAmount()).thenReturn(3);
        when(wolf.getOwnerUniqueId()).thenReturn(UUID.randomUUID());
        try (var components = mockStatic(ItemComponents.class)) {
            new MobLabels(sender, false, true).inspect(viewer, clock);
            when(viewer.canSee(wolf)).thenReturn(false, true);
            labels.inspect(viewer, clock);
            verify(wolf, never()).isTamed();
            labels.inspect(viewer, clock);
            when(wolf.isTamed()).thenReturn(true);
            labels.inspect(viewer, clock);
            var result = org.mockito.ArgumentCaptor.forClass(Component.class);
            verify(viewer).sendActionBar(result.capture());
            assertEquals("Taming · 1 in 3 per try · ≈70% in 3 tries",
                    PlainTextComponentSerializer.plainText().serialize(result.getValue()));
            verify(wolf, never()).getHealth();
            components.verify(() -> ItemComponents.hidesName(bones));
            verify(wolf, never()).setTamed(anyBoolean());
            verify(bones, never()).setAmount(anyInt());
        }
    }

    @Test
    void aWildNautilusUsesItsCurrentTamingRulesAndNeverShowsGear() {
        var mount = mock(Nautilus.class);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Nautilus · Wait until grown", plain.serialize(MountCheck.nautilus(viewer, mount)));
        verify(mount, never()).isBreedItem(any(Material.class));
        when(mount.isAdult()).thenReturn(true);
        when(mount.isBreedItem(Material.PUFFERFISH)).thenReturn(true, false);
        assertEquals("Nautilus · Tame with pufferfish first", plain.serialize(MountCheck.nautilus(viewer, mount)));
        assertEquals("Nautilus · Tame before saddling", plain.serialize(MountCheck.nautilus(viewer, mount)));
        verify(mount, never()).getInventory();
        verify(mount, never()).getEquipment();
        verify(mount, never()).getOwnerUniqueId();
        verify(mount, never()).getPassengers();
    }

    @Test
    void youngAndConcealedSaddlesSkipThePassengerList() {
        var camel = mock(CamelHusk.class);
        when(camel.getType()).thenReturn(EntityType.CAMEL_HUSK);
        var gear = mock(EntityEquipment.class);
        var saddle = mock(ItemStack.class);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Camel husk · Wait until grown", plain.serialize(MountCheck.camel(viewer, camel)));
        verify(camel, never()).getEquipment();
        when(camel.isAdult()).thenReturn(true);
        when(camel.getEquipment()).thenReturn(gear);
        when(gear.getItem(EquipmentSlot.SADDLE)).thenReturn(saddle);
        when(camel.isDashing()).thenReturn(true);
        when(viewer.isValid()).thenReturn(true);
        when(camel.getPassengers()).thenReturn(List.of(viewer, mock(Player.class)));
        try (var components = mockStatic(ItemComponents.class)) {
            assertEquals("Camel husk · Saddle unavailable here", plain.serialize(MountCheck.camel(viewer, camel)));
            verify(camel, never()).getEquipment();
            components.when(() -> ItemComponents.permitsSaddle(EntityType.CAMEL_HUSK)).thenReturn(true);
            components.when(() -> ItemComponents.saddle(saddle)).thenReturn(false, true);
            assertNull(MountCheck.camel(viewer, camel));
            verify(camel, never()).getPassengers();
            assertEquals("Camel husk · Saddled · Dashing · Visible riders 1/2", plain.serialize(MountCheck.camel(viewer, camel)));
            verify(camel, never()).setDashing(anyBoolean());
        }
    }

    @Test
    void transportChecksUseOnlyVisibleMobsAndLeaveTheBoatInHand() {
        var cow = aimedAnimal(mock(Cow.class), Material.BAMBOO_RAFT);
        when(cow.getType()).thenReturn(EntityType.COW);
        when(cow.getWidth()).thenReturn(.9);
        try (var components = mockStatic(ItemComponents.class)) {
            new MobLabels(sender, false, true).inspect(viewer, clock);
            components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true, false);
            labels.inspect(viewer, clock);
            when(viewer.canSee(cow)).thenReturn(false, true);
            labels.inspect(viewer, clock);
            verify(cow, never()).getWidth();
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Width fits · 2 seats · Load the mob first", NamedTextColor.GREEN));
            verify(clock, never()).setAmount(anyInt());
            verify(cow, never()).addPassenger(any());
        }
    }

    @Test
    void steeringChecksRespectAgePrivacyTheAnimalSettingAndCreativeMode() {
        var pig = aimedAnimal(mock(Pig.class), Material.WARPED_FUNGUS_ON_A_STICK);
        when(pig.getSteerMaterial()).thenReturn(Material.CARROT_ON_A_STICK);
        try (var components = mockStatic(ItemComponents.class)) {
            new MobLabels(sender, false, true).inspect(viewer, clock);
            components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true, false);
            labels.inspect(viewer, clock);
            when(pig.isTrackedBy(viewer)).thenReturn(false, true);
            labels.inspect(viewer, clock);
            verify(pig, never()).getSteerMaterial();
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Piglet · Wait until grown", NamedTextColor.YELLOW));
            when(pig.isAdult()).thenReturn(true);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Pig · Use a carrot on a stick", NamedTextColor.YELLOW));
            verify(pig, never()).hasSaddle();
            when(clock.getType()).thenReturn(Material.CARROT_ON_A_STICK);
            var plain = PlainTextComponentSerializer.plainText();
            assertEquals("Pig · No saddle · No wear in Creative", plain.serialize(MountBoost.reading(pig, clock, true)));
            components.verify(() -> ItemComponents.toolWear(clock), never());
            assertEquals("Pig · No saddle", plain.serialize(MountBoost.reading(pig, clock, false)));
            verify(pig, never()).getBoostTicks();
        }
    }

    @Test
    void harnessInspectionDistinguishesYoungBareAndConcealedWithoutEquippingAnything() {
        var ghast = aimedAnimal(mock(HappyGhast.class), Material.RED_HARNESS);
        var gear = mock(EntityEquipment.class);
        var worn = mock(ItemStack.class);
        when(ghast.isAdult()).thenReturn(false, true);
        when(ghast.getEquipment()).thenReturn(gear);
        when(gear.getItem(EquipmentSlot.BODY)).thenReturn(worn);
        when(worn.isEmpty()).thenReturn(true, false);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.harness(clock)).thenReturn(false, true);
            labels.inspect(viewer, clock);
            verify(ghast, never()).isAdult();
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(ghast, never()).getEquipment();
            labels.inspect(viewer, clock);
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Ghastling · Wait until grown", NamedTextColor.YELLOW));
            verify(viewer).sendActionBar(Component.text("Happy ghast · No harness", NamedTextColor.YELLOW));
            verify(viewer, times(2)).sendActionBar(any(Component.class));
            verify(ghast, never()).getPassengers();
            verify(gear, never()).setItem(any(), any());
            verify(clock, never()).setAmount(anyInt());
        }
    }

    @Test
    void harnessCountsOnlyVisiblePassengersAndNeverDisclosesTheirNames() {
        var ghast = mock(HappyGhast.class);
        var gear = mock(EntityEquipment.class);
        var worn = mock(ItemStack.class);
        var red = mock(Material.class);
        when(red.translationKey()).thenReturn("item.minecraft.red_harness");
        when(worn.getType()).thenReturn(red);
        when(ghast.isAdult()).thenReturn(true);
        when(ghast.getEquipment()).thenReturn(gear);
        when(gear.getItem(EquipmentSlot.BODY)).thenReturn(worn);
        var rider = mock(Player.class);
        when(rider.isValid()).thenReturn(true);
        when(rider.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.canSee((Entity) rider)).thenReturn(true);
        when(ghast.getPassengers()).thenReturn(List.of(rider, animal));
        var plain = PlainTextComponentSerializer.plainText();
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.harness(worn)).thenReturn(true);
            assertEquals("item.minecraft.red_harness · Match · Visible riders 2/4",
                    plain.serialize(GhastCare.flight(viewer, ghast, red)));
            when(rider.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
            when(animal.isInvisible()).thenReturn(true);
            String hidden = "item.minecraft.red_harness · Different · Visible riders 0/4";
            assertEquals(hidden, plain.serialize(GhastCare.flight(viewer, ghast, Material.BLUE_HARNESS)));
            when(rider.isInvisible()).thenReturn(true, false);
            assertEquals(hidden, plain.serialize(GhastCare.flight(viewer, ghast, Material.BLUE_HARNESS)));
            when(rider.isTrackedBy(viewer)).thenReturn(false);
            assertEquals(hidden, plain.serialize(GhastCare.flight(viewer, ghast, Material.BLUE_HARNESS)));
            when(ghast.getPassengers()).thenReturn(List.of());
            assertEquals(hidden, plain.serialize(GhastCare.flight(viewer, ghast, Material.BLUE_HARNESS)));
            verify(rider, never()).getName();
            verify(ghast, never()).eject();
        }
    }

    @Test
    void snowballsCheckOnlySentDriedGhastsAndCountTheFinalSpawnStep() {
        when(clock.getType()).thenReturn(Material.SNOWBALL);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var block = mock(Block.class);
        var dried = mock(DriedGhast.class);
        when(block.getType()).thenReturn(Material.STONE, Material.DRIED_GHAST);
        when(block.getBlockData()).thenReturn(dried);
        when(dried.getHydration()).thenReturn(0, 2, 0, 3);
        when(dried.getMaximumHydration()).thenReturn(3);
        when(dried.isWaterlogged()).thenReturn(false, false, true, true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 5), block, BlockFace.UP));
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true, false);
            labels.inspect(viewer, clock);
            when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false, true);
            labels.inspect(viewer, clock);
            verify(block, never()).getType();
            labels.inspect(viewer, clock);
            verify(block, never()).getBlockData();
            for (int i = 0; i < 4; i++) tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(viewer).sendActionBar(Component.text("Hydration 0/3 · Add water", NamedTextColor.YELLOW));
            verify(viewer).sendActionBar(Component.text("Hydration 2/3 · Drying · Add water", NamedTextColor.YELLOW));
            verify(viewer).sendActionBar(Component.text("Hydration 0/3 · 4 steps to ghastling", NamedTextColor.AQUA));
            verify(viewer).sendActionBar(Component.text("Hydration 3/3 · Ghastling next", NamedTextColor.GREEN));
            verify(block, never()).setBlockData(any());
        }
    }

    @Test
    void snowballForecastChecksActualFoodAndNeverFeedsTheGhastling() {
        var ghast = aimedAnimal(mock(HappyGhast.class), Material.SNOWBALL);
        when(ghast.isInvisible()).thenReturn(true, false);
        when(ghast.getAge()).thenReturn(-24_000, -24_000, -199, -1, 0);
        when(ghast.getAgeLock()).thenReturn(false, false, false, true);
        when(ghast.isBreedItem(clock)).thenReturn(true, false, true);
        when(clock.getAmount()).thenReturn(8);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(clock)).thenReturn(false);
            labels.inspect(viewer, clock);
            verify(ghast, never()).getAge();
            for (int i = 0; i < 5; i++) labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Adult in 20m 0s · 1 → 18m 0s · 8 → 8m 39s", NamedTextColor.AQUA));
            verify(viewer).sendActionBar(Component.text("Adult in 20m 0s", NamedTextColor.GRAY));
            verify(viewer).sendActionBar(Component.text("Adult in 10s · Save your snowballs", NamedTextColor.GRAY));
            verify(viewer).sendActionBar(Component.text("Ghastling · Age locked", NamedTextColor.GRAY));
            verify(viewer).sendActionBar(Component.text("Happy ghast · Adult", NamedTextColor.GREEN));
            verify(ghast, times(3)).isBreedItem(clock);
            verify(ghast, never()).setAge(anyInt());
            verify(clock, never()).setAmount(anyInt());
        }
    }

    @Test
    void goldenDandelionWarnsOfBothGrowthResetsWithoutChangingTheBaby() {
        var calf = aimedAnimal(mock(Cow.class), Material.GOLDEN_DANDELION);
        when(calf.getType()).thenReturn(EntityType.COW);
        when(calf.getAge()).thenReturn(-1201);
        when(calf.isAdult()).thenReturn(false, false, true);
        when(calf.getAgeLock()).thenReturn(false, true);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.permitsAgeLock(EntityType.COW)).thenReturn(true);
            for (int i = 0; i < 3; i++) tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(viewer).sendActionBar(Component.text("Growing · 1m 1s · Locking resets progress", NamedTextColor.YELLOW));
            verify(viewer).sendActionBar(Component.text("Age locked · Unlocking restarts growth", NamedTextColor.AQUA));
            verify(viewer).sendActionBar(Component.text("Golden dandelion · Babies only", NamedTextColor.GRAY));
        }
        verify(calf, never()).setAgeLock(anyBoolean());
        verify(calf, never()).setAge(anyInt());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void dandelionsRespectVisibilityExclusionsAndTheOppositeTadpoleTimer() {
        var villager = aimedAnimal(mock(Villager.class), Material.GOLDEN_DANDELION);
        when(villager.getType()).thenReturn(EntityType.VILLAGER);
        try (var components = mockStatic(ItemComponents.class)) {
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Golden dandelion · Cannot lock this species", NamedTextColor.GRAY));
            verify(villager, never()).getAge();
            verify(villager, never()).getAgeLock();
            var tadpole = aimedAnimal(mock(Tadpole.class), Material.GOLDEN_DANDELION);
            when(tadpole.getType()).thenReturn(EntityType.TADPOLE);
            when(tadpole.getAge()).thenReturn(23_999);
            when(tadpole.isInvisible()).thenReturn(true, false);
            components.when(() -> ItemComponents.permitsAgeLock(EntityType.TADPOLE)).thenReturn(true);
            labels.inspect(viewer, clock);
            verify(tadpole, never()).getAge();
            labels.inspect(viewer, clock);
            verify(viewer).sendActionBar(Component.text("Growing · 1s · Locking resets progress", NamedTextColor.YELLOW));
            verify(tadpole, never()).setAgeLock(anyBoolean());
        }
        assertFalse(AnimalGrowth.ageTarget(mock(ZombieVillager.class)));
    }

    @Test
    void capturedCubeNeedsNoTargetAndRespectsAnimalSettings() {
        when(clock.getType()).thenReturn(Material.SULFUR_CUBE_BUCKET);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.sulfurBlock(clock)).thenReturn(Material.AIR);
            new MobLabels(sender, false, false).inspect(viewer, clock);
            components.verifyNoInteractions();
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
            verify(viewer).sendActionBar(Component.text("Bucket · No block", NamedTextColor.AQUA));
            verify(viewer, never()).getEyeLocation();
            verify(clock, never()).setAmount(anyInt());
        }
    }

    @Test
    void sulfurInspectsOnlyAVisibleAdultAndUsesThePlayersOffhand() {
        var cube = aimedAnimal(mock(SulfurCube.class), Material.SULFUR);
        when(cube.getFuseTicks()).thenReturn(-1);
        when(cube.isAdult()).thenReturn(true);
        when(cube.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(cube, never()).getEquipped();
        var empty = viewer.getInventory().getItemInOffHand();
        when(empty.isEmpty()).thenReturn(true);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        verify(viewer).sendActionBar(Component.text("Sulfur cube · Empty", NamedTextColor.AQUA));
        verify(cube, never()).swallow(any());
    }

    @Test
    void slimeballsCheckTheCubesFoodTagAndGivePickupAdviceOnlyForAnUnprimedAdult() {
        var cube = aimedAnimal(mock(SulfurCube.class), Material.SLIME_BALL);
        when(cube.getFuseTicks()).thenReturn(0, -1);
        when(cube.getAge()).thenReturn(-24_000, -200, 0);
        when(clock.getAmount()).thenReturn(8);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.sulfurFood(clock)).thenReturn(true, false);
            labels.inspect(viewer, clock);
            verify(cube, never()).getAge();
            for (int i = 0; i < 3; i++) labels.inspect(viewer, clock);
            components.verify(() -> ItemComponents.sulfurFood(clock), times(2));
            components.verify(() -> ItemComponents.frogFood(clock), never());
        }
        verify(viewer).sendActionBar(Component.text("Sulfur cube · Fuse lit", NamedTextColor.RED));
        verify(viewer).sendActionBar(Component.text("Adult in 20m 0s · 1 → 18m 0s · 8 → 8m 39s", NamedTextColor.AQUA));
        verify(viewer).sendActionBar(Component.text("Adult in 10s", NamedTextColor.GRAY));
        verify(viewer).sendActionBar(Component.text("Sulfur cube · Adult · Use an empty bucket", NamedTextColor.GREEN));
        verify(viewer, times(4)).getEyeLocation();
        verify(cube, never()).setAge(anyInt());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void untrackedLockedAndCustomAgeCubesCannotGiveFeedingAdvice() {
        var cube = aimedAnimal(mock(SulfurCube.class), Material.SLIME_BALL);
        when(cube.isTrackedBy(viewer)).thenReturn(false, true);
        when(cube.getFuseTicks()).thenReturn(-1);
        when(cube.getAge()).thenReturn(-300, Integer.MIN_VALUE);
        when(cube.getAgeLock()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(cube, never()).getFuseTicks();
        labels.inspect(viewer, clock);
        labels.inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Sulfur cube · Age locked", NamedTextColor.GRAY));
        verify(viewer).sendActionBar(Component.text("Sulfur cube · Custom age", NamedTextColor.GRAY));
        verify(clock, never()).getAmount();
    }

    @Test
    void lockedAndHiddenTadpolesAndUnrecognizedSlimeCannotGiveFeedingAdvice() {
        var tadpole = aimedAnimal(mock(Tadpole.class), Material.SLIME_BALL);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(tadpole.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(tadpole, never()).getAgeLock();
        when(tadpole.getAgeLock()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        verify(tadpole, never()).getAge();
        try (var components = mockStatic(ItemComponents.class)) {
            labels.inspect(viewer, clock);
            components.verify(() -> ItemComponents.frogFood(clock));
        }
        verify(viewer).sendActionBar(Component.text("Tadpole · Age locked", NamedTextColor.GRAY));
        verify(viewer).sendActionBar(Component.text("Frog in 20m 0s", NamedTextColor.GRAY));
        verify(viewer, times(2)).sendActionBar(any(Component.class));
        verify(tadpole, never()).setAgeLock(anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({"6000,about 5m 0s", "1201,about 1m 1s", "1,about 1s", "0,nearly done", "-1,nearly done"})
    void aGoldenAppleReadsTheActiveCureWithoutLookingUpTheHealer(int remaining, String text) {
        var zombie = aimedAnimal(mock(ZombieVillager.class), Material.GOLDEN_APPLE);
        when(zombie.isConverting()).thenReturn(true);
        when(zombie.getConversionTime()).thenReturn(remaining);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        verify(viewer).sendActionBar(Component.text("Curing · " + text, NamedTextColor.GREEN));
        verify(zombie, never()).getConversionPlayer();
        verify(zombie, never()).getPotionEffect(any());
        verify(zombie, never()).setConversionTime(anyInt());
        verify(clock, never()).setAmount(anyInt());
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @CsvSource({"ready,Ready to barter gold", "busy,Admiring an item", "disabled,Bartering paused",
            "false-disabled,Bartering paused", "baby,Baby · No bartering", "no-ai,Inactive · Keep your gold",
            "unaware,Inactive · Keep your gold"})
    void checkGoldBeforeSpendingItWithoutOpeningThePiglinsInventory(String state, String text) {
        var piglin = aimedAnimal(mock(Piglin.class), Material.GOLD_INGOT);
        when(piglin.isAdult()).thenReturn(!state.equals("baby"));
        when(piglin.hasAI()).thenReturn(!state.equals("no-ai"));
        when(piglin.isAware()).thenReturn(!state.equals("unaware"));
        if (state.equals("busy")) when(piglin.getMemory(MemoryKey.ADMIRING_ITEM)).thenReturn(true);
        if (state.endsWith("disabled")) when(piglin.getMemory(MemoryKey.ADMIRING_DISABLED)).thenReturn(state.equals("disabled"));
        new MobLabels(sender, false, true).inspect(viewer, clock);
        var capture = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendActionBar(capture.capture());
        assertEquals(text, PlainTextComponentSerializer.plainText().serialize(capture.getValue()));
        verify(piglin, never()).getInventory();
        verify(piglin, never()).setMemory(any(), any());
        verify(clock, never()).setAmount(anyInt());
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @CsvSource({"barter,Barter item", "both,Barter item", "tag,Valued · No barter",
            "interest,Valued · No barter", "ordinary,No barter"})
    void aNuggetTestsTheSampleAgainstThatPiglinsRules(String kind, String text) {
        var piglin = aimedAnimal(mock(Piglin.class), Material.GOLD_NUGGET);
        when(piglin.isAdult()).thenReturn(true);
        var sample = viewer.getInventory().getItemInOffHand();
        var type = mock(Material.class);
        when(type.translationKey()).thenReturn("item.sample");
        when(sample.getType()).thenReturn(type);
        if (kind.equals("barter") || kind.equals("both")) when(piglin.getBarterList()).thenReturn(Set.of(type));
        if (kind.equals("interest") || kind.equals("both")) when(piglin.getInterestList()).thenReturn(Set.of(type));
        try (var items = mockStatic(ItemComponents.class)) {
            items.when(() -> ItemComponents.piglinLoved(type)).thenReturn(kind.equals("tag"));
            labels.inspect(viewer, clock);
        }
        var capture = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendActionBar(capture.capture());
        assertEquals("item.sample · " + text, PlainTextComponentSerializer.plainText().serialize(capture.getValue()));
        verify(piglin, never()).getInventory();
        verify(piglin, never()).getMemory(any());
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void skipMissingAndHiddenBarterSamplesBeforeLookingUpInterest() {
        var piglin = aimedAnimal(mock(Piglin.class), Material.GOLD_NUGGET);
        when(piglin.isAdult()).thenReturn(true);
        var sample = viewer.getInventory().getItemInOffHand();
        when(sample.isEmpty()).thenReturn(true, false);
        try (var items = mockStatic(ItemComponents.class)) {
            items.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
            labels.inspect(viewer, clock);
            labels.inspect(viewer, clock);
            items.verify(() -> ItemComponents.piglinLoved(any()), never());
        }
        verify(viewer, times(2)).sendActionBar(Component.text("Hold a visible offhand sample", NamedTextColor.GRAY));
        verify(piglin, never()).getBarterList();
        verify(piglin, never()).getInterestList();
    }

    @Test
    void goldCannotBuyFromABrute() {
        var brute = aimedAnimal(mock(PiglinBrute.class), Material.GOLD_INGOT);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        verify(viewer).sendActionBar(Component.text("Brute · No bartering", NamedTextColor.GRAY));
        verify(brute, never()).getMemory(any());
    }

    @Test
    void aPiglinCheckRequiresGoldATrackedTargetAndTraderChecks() {
        var piglin = aimedAnimal(mock(Piglin.class), Material.GOLD_BLOCK);
        labels.inspect(viewer, clock);
        when(clock.getType()).thenReturn(Material.GOLD_INGOT);
        new MobLabels(sender, true, false).inspect(viewer, clock);
        when(piglin.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        when(piglin.isTrackedBy(viewer)).thenReturn(false, true);
        labels.inspect(viewer, clock);
        when(viewer.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false);
        labels.inspect(viewer, clock);
        verify(piglin, never()).isAdult();
        verify(piglin, never()).getMemory(any());
        verify(viewer, never()).sendActionBar(any(Component.class));
    }

    @Test
    void anEmeraldChecksCureProgressAfterUsingTheLastAppleInOneTrace() {
        var zombie = aimedAnimal(mock(ZombieVillager.class), Material.EMERALD);
        when(zombie.isConverting()).thenReturn(true);
        when(zombie.getConversionTime()).thenReturn(81);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        verify(viewer).sendActionBar(Component.text("Curing · about 5s", NamedTextColor.GREEN));
        verify(world).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
        verifyNoInteractions(sender);
    }

    @Test
    void aCureCheckRequiresAVisibleTrackedZombieVillagerAndSkipsEnchantedApples() {
        var zombie = aimedAnimal(mock(ZombieVillager.class), Material.ENCHANTED_GOLDEN_APPLE);
        labels.inspect(viewer, clock);
        when(clock.getType()).thenReturn(Material.GOLDEN_APPLE);
        new MobLabels(sender, true, false).inspect(viewer, clock);
        when(zombie.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        when(zombie.isTrackedBy(viewer)).thenReturn(false, true);
        labels.inspect(viewer, clock);
        when(viewer.canSee(zombie)).thenReturn(false);
        labels.inspect(viewer, clock);
        verify(zombie, never()).isConverting();
        verify(zombie, never()).getPotionEffect(any());
        verify(viewer, never()).sendActionBar(any(Component.class));
    }

    @ParameterizedTest
    @CsvSource({
        "true,true,0,Dancing · Duplication ready,green",
        "false,true,0,Needs music · Off cooldown,aqua",
        "true,true,80,Dancing · Duplication ready,green",
        "true,false,0,Dancing · Duplication unavailable,yellow",
        "false,false,-1,Needs music · Duplication unavailable,yellow",
        "true,false,1,Dancing · 1s cooldown,yellow",
        "false,false,1181,Needs music · 1m 0s cooldown,yellow",
        "true,false,6000,Dancing · 5m 0s cooldown,yellow"
    })
    void aShardChecksTheActualDuplicationFlagAndRoundsUpTheCooldown(
            boolean dancing, boolean allowed, long ticks, String text, String color) {
        var allay = aimedAnimal(mock(Allay.class), Material.AMETHYST_SHARD);
        when(allay.isDancing()).thenReturn(dancing);
        when(allay.canDuplicate()).thenReturn(allowed);
        when(allay.getDuplicationCooldown()).thenReturn(ticks);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        verify(viewer).sendActionBar(Component.text("Allay · " + text, NamedTextColor.NAMES.value(color)));
        verify(allay, never()).duplicateAllay();
        verify(allay, never()).getInventory();
        verify(allay, never()).getJukebox();
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void hiddenDisabledOrStaleAllaysGiveNoDuplicationReading() {
        var allay = aimedAnimal(mock(Allay.class), Material.AMETHYST_SHARD);
        new MobLabels(sender, false, true).inspect(viewer, clock);
        when(allay.isInvisible()).thenReturn(true, false);
        labels.inspect(viewer, clock);
        when(allay.isTrackedBy(viewer)).thenReturn(false, true);
        labels.inspect(viewer, clock);
        when(allay.isValid()).thenReturn(false);
        labels.inspect(viewer, clock);
        verify(allay, never()).canDuplicate();
        verify(allay, never()).getDuplicationCooldown();
        verify(viewer, never()).sendActionBar(any(Component.class));
    }

    @Test
    void aNoteBlockComparesOnlyVisibleSamplesWithTheAllaysMainHand() {
        var allay = aimedAnimal(mock(Allay.class), Material.NOTE_BLOCK);
        var sample = viewer.getInventory().getItemInOffHand();
        var equipment = mock(EntityEquipment.class);
        var filter = mock(ItemStack.class);
        when(allay.getEquipment()).thenReturn(equipment);
        when(equipment.getItemInMainHand()).thenReturn(filter);
        var press = new PlayerToggleSneakEvent(viewer, true);
        try (var items = mockStatic(ItemComponents.class)) {
            tools.onSneak(press);
            verify(allay, never()).getEquipment();
            items.when(() -> ItemComponents.allaySample(sample)).thenReturn(true);
            tools.onSneak(press);
            verify(viewer, never()).sendActionBar(any(Component.class));
            items.verify(() -> ItemComponents.matchesAllay(filter, sample), never());

            when(filter.isEmpty()).thenReturn(true, false);
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Allay · Give it a filter item first", NamedTextColor.GRAY));
            items.when(() -> ItemComponents.allaySample(filter)).thenReturn(true);
            items.when(() -> ItemComponents.matchesAllay(filter, sample)).thenReturn(false, true);
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Allay · Different filter", NamedTextColor.YELLOW));
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Allay · Offhand matches filter", NamedTextColor.GREEN));
            when(viewer.canSee(allay)).thenReturn(false);
            tools.onSneak(press);
            items.verify(() -> ItemComponents.matchesAllay(filter, sample), times(2));
        }
        verify(allay, never()).getInventory();
        verify(allay, never()).getJukebox();
        verify(allay, never()).canDuplicate();
        verify(equipment, never()).setItemInMainHand(any());
        verify(sample, never()).setAmount(anyInt());
    }

    private void swapToComparison() {
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.SADDLE);
    }

    @Test
    void marksTheVisibleWoolOnlyAndComparesDifferentAdultsUntilExpiry() {
        var sheep = aimedAnimal(mock(Sheep.class), Material.WHEAT);
        var press = new PlayerToggleSneakEvent(viewer, true);
        when(sheep.isTrackedBy(viewer)).thenReturn(false, true);
        when(sheep.getAge()).thenReturn(-1, 0);
        when(sheep.getColor()).thenReturn(DyeColor.RED, DyeColor.BLUE);
        tools.onSneak(press);
        tools.onSneak(press);
        verify(sheep, never()).getColor();
        tools.onSneak(press);
        verify(viewer).sendActionBar(DyeSwatches.WOOL.of(DyeColor.RED)
                .append(Component.text(" marked · Swap hands to compare for 30s", NamedTextColor.AQUA)));
        verifyNoInteractions(sender);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.WHEAT);
        tools.onSneak(press);
        verify(viewer).sendActionBar(Component.text("Aim at a different adult sheep", NamedTextColor.GRAY));
        when(sheep.getUniqueId()).thenReturn(UUID.randomUUID());
        var expected = Component.text("Purple");
        try (var colors = mockStatic(LambColor.class); var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            colors.when(() -> LambColor.preview(viewer, DyeColor.BLUE, DyeColor.RED)).thenReturn(expected);
            tools.onSneak(press);
            for (int i = 0; i < 299; i++) labels.refresh();
            tools.onSneak(press);
            verify(viewer, times(2)).sendActionBar(expected);
            labels.refresh();
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Swap hands and mark a sheep first", NamedTextColor.GRAY));
            colors.verify(() -> LambColor.preview(viewer, DyeColor.BLUE, DyeColor.RED), times(2));
        }
        verify(sheep, never()).setLoveModeTicks(anyInt());
        verify(sheep, never()).setColor(any());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void markingOneSpeciesKeepsTheOtherComparison() {
        var press = new PlayerToggleSneakEvent(viewer, true);
        var horse = aimedHorse();
        var traits = new HorseTraits(12, .24, .8);
        try (var scores = mockStatic(HorseTraits.class)) {
            scores.when(() -> HorseTraits.read(horse)).thenReturn(traits);
            tools.onSneak(press);
            var first = aimedAnimal(mock(Sheep.class), Material.WHEAT);
            when(first.getColor()).thenReturn(DyeColor.PINK);
            tools.onSneak(press);
            aimedAnimal(horse, Material.CLOCK);
            swapToComparison();
            tools.onSneak(press);
            verify(viewer).sendActionBar(traits.compare(traits));
            var second = aimedAnimal(mock(Sheep.class), Material.CLOCK);
            when(second.getColor()).thenReturn(DyeColor.PURPLE);
            when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.WHEAT);
            var expected = Component.text("Magenta");
            try (var colors = mockStatic(LambColor.class)) {
                colors.when(() -> LambColor.preview(viewer, DyeColor.PURPLE, DyeColor.PINK)).thenReturn(expected);
                tools.onSneak(press);
                verify(viewer).sendActionBar(expected);
            }
        }
    }

    @Test
    void anOffhandFeatherAddsAJumpPreviewForAnAdultHorseWithoutAMark() {
        Horse horse = aimedHorse();
        when(horse.getAge()).thenReturn(-1);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.FEATHER);
        var press = new PlayerToggleSneakEvent(viewer, true);
        try (var scores = mockStatic(HorseTraits.class)) {
            scores.when(() -> HorseTraits.read(horse)).thenReturn(new HorseTraits(11.5, .24, .80551));
            tools.onSneak(press);
            scores.verifyNoInteractions();
            verify(viewer, never()).sendActionBar(any(Component.class));
            when(horse.getAge()).thenReturn(0);
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Full jump ≈ 4.02 blocks", NamedTextColor.AQUA)
                    .append(Component.text(" · Peak in 10 ticks", NamedTextColor.GOLD)));
            verify(horse, never()).getInventory();
            verify(horse, never()).setVelocity(any());
        }
    }

    @Test
    void possibleFoalRangesUseFullParentPrecisionThenRespectTheSpeciesLimits() {
        var first = new HorseTraits(9.1, .20034, .5704);
        var second = new HorseTraits(13.4, .2514, .8147);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Foal · 8.0–14.5 ♥ · Speed 0.167–0.285 · Jump 0.48–0.905", plain.serialize(first.foal(second)));
        assertEquals(second.foal(first), first.foal(second));
        var low = new HorseTraits(0, 0, 0);
        var high = new HorseTraits(100, 10, 10);
        assertEquals("Foal · 7.5–15.0 ♥ · Speed 0.112–0.338 · Jump 0.4–1.0", plain.serialize(low.foal(high)));
        assertEquals("Foal · 7.5–8.6 ♥ · Speed 0.112–0.146 · Jump 0.4–0.49", plain.serialize(low.foal(low)));
        assertEquals("Foal · 13.9–15.0 ♥ · Speed 0.304–0.338 · Jump 0.91–1.0", plain.serialize(high.foal(high)));
    }

    @Test
    void aGoldenCarrotPreviewsADifferentPairWithoutFeedingEitherHorse() {
        Horse horse = aimedHorse();
        var press = new PlayerToggleSneakEvent(viewer, true);
        var first = new HorseTraits(9.1, .20034, .5704);
        var second = new HorseTraits(13.4, .2514, .8147);
        var other = viewer.getInventory().getItemInOffHand();
        try (var scores = mockStatic(HorseTraits.class)) {
            scores.when(() -> HorseTraits.read(horse)).thenReturn(first, second);
            tools.onSneak(press);
            when(clock.getType()).thenReturn(Material.CLOCK);
            when(other.getType()).thenReturn(Material.GOLDEN_CARROT);
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Aim at a different adult horse", NamedTextColor.GRAY));
            when(horse.getUniqueId()).thenReturn(UUID.randomUUID());
            tools.onSneak(press);
            verify(viewer).sendActionBar(second.foal(first));
            labels.clear(viewer);
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Mark a horse with a saddle and offhand clock first", NamedTextColor.GRAY));
            verify(other, never()).setAmount(anyInt());
            verify(horse, never()).setLoveModeTicks(anyInt());
        }
    }

    @Test
    void aPrivateMarkSurvivesRepeatedReadingsWithoutExtendingItsThirtySeconds() {
        Horse horse = aimedHorse();
        var press = new PlayerToggleSneakEvent(viewer, true);
        var first = new HorseTraits(11.5, .241, .806);
        var second = new HorseTraits(12.5, .240, .806);
        try (var scores = mockStatic(HorseTraits.class); var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            scores.when(() -> HorseTraits.read(horse)).thenReturn(first, second);
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Horse marked · Swap hands to compare for 30s", NamedTextColor.AQUA));
            verifyNoInteractions(sender);
            swapToComparison();
            tools.onSneak(press);
            verify(viewer).sendActionBar(second.compare(first));
            for (int i = 0; i < 299; i++) labels.refresh();
            tools.onSneak(press);
            verify(viewer, times(2)).sendActionBar(second.compare(first));
            labels.refresh();
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Swap hands and mark a horse first", NamedTextColor.GRAY));
            verify(horse, never()).getInventory();
            verify(clock, never()).setAmount(anyInt());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"death", "world", "quit", "clear", "disable"})
    void marksEndWithTheViewersSessionOrVisibility(String reason) {
        var press = new PlayerToggleSneakEvent(viewer, true);
        var sheep = aimedAnimal(mock(Sheep.class), Material.WHEAT);
        when(sheep.getColor()).thenReturn(DyeColor.RED);
        tools.onSneak(press);
        Horse horse = aimedHorse();
        try (var scores = mockStatic(HorseTraits.class)) {
            scores.when(() -> HorseTraits.read(horse)).thenReturn(new HorseTraits(11.5, .241, .806));
            tools.onSneak(press);
            switch (reason) {
                case "death" -> {
                    var death = mock(PlayerDeathEvent.class);
                    when(death.getEntity()).thenReturn(viewer);
                    labels.onDeath(death);
                }
                case "world" -> {
                    var change = mock(PlayerChangedWorldEvent.class);
                    when(change.getPlayer()).thenReturn(viewer);
                    labels.changeWorld(change);
                }
                case "quit" -> {
                    var quit = mock(PlayerQuitEvent.class);
                    when(quit.getPlayer()).thenReturn(viewer);
                    labels.quit(quit);
                }
                case "clear" -> labels.clear(viewer);
                case "disable" -> labels.disable();
                default -> throw new AssertionError(reason);
            }
            swapToComparison();
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Swap hands and mark a horse first", NamedTextColor.GRAY));
            aimedAnimal(sheep, Material.CLOCK);
            when(viewer.getInventory().getItemInOffHand().getType()).thenReturn(Material.WHEAT);
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Swap hands and mark a sheep first", NamedTextColor.GRAY));
        }
    }

    @Test
    void aHorseMustBeVisibleAdultAndHaveAllItsAttributesToBeMarked() {
        Horse horse = aimedHorse();
        var press = new PlayerToggleSneakEvent(viewer, true);
        try (var scores = mockStatic(HorseTraits.class)) {
            new MobLabels(sender, false, true).inspect(viewer, clock);
            when(viewer.isChunkSent(0L)).thenReturn(false, true);
            tools.onSneak(press);
            when(horse.isTrackedBy(viewer)).thenReturn(false, true);
            tools.onSneak(press);
            when(horse.isInvisible()).thenReturn(true, false);
            tools.onSneak(press);
            when(horse.getAge()).thenReturn(-1, 0);
            tools.onSneak(press);
            scores.verifyNoInteractions();
            tools.onSneak(press);
            scores.verify(() -> HorseTraits.read(horse));
            verify(viewer, never()).sendActionBar(any(Component.class));
            verifyNoInteractions(sender);
            swapToComparison();
            tools.onSneak(press);
            verify(viewer).sendActionBar(Component.text("Swap hands and mark a horse first", NamedTextColor.GRAY));
        }
    }

    @Test
    void foalsOnlyShowGrowthAndHorseComparisonsUseBaseTraits() {
        Horse foal = mock(Horse.class);
        when(foal.getAge()).thenReturn(-59);
        assertEquals(Component.text("Growing · 3s", NamedTextColor.GOLD), MobLabels.status(foal));
        verify(foal, never()).getAttribute(any());
        var health = mock(AttributeInstance.class);
        var speed = mock(AttributeInstance.class);
        var jump = mock(AttributeInstance.class);
        when(health.getBaseValue()).thenReturn(25.0);
        when(speed.getBaseValue()).thenReturn(.279877);
        when(jump.getBaseValue()).thenReturn(.6987);
        assertEquals("12.5 ♥\nSpeed 0.28 · Jump 0.699", HorseTraits.from(health, speed, jump).description());
        assertNull(HorseTraits.from(null, speed, jump));
        verify(speed, never()).getValue();
    }

    @Test
    void emeraldsAndClocksUseIndependentSettingsAndOnlyTrackTheRequestedKindOfMob() {
        var baby = mock(Villager.class);
        when(baby.getAge()).thenReturn(-20);
        when(baby.getWorld()).thenReturn(world);
        when(baby.isValid()).thenReturn(true);
        when(baby.getLocation()).thenAnswer(call -> new Location(world, 3, 64, 2));
        when(baby.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.canSee(baby)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    assertFalse(filter.test(animal));
                    return filter.test(baby) ? new RayTraceResult(new Vector(4, 65, 5), baby) : null;
                });
        var tradersOnly = new MobLabels(sender, false, true);
        var traders = new SneakInspections(List.of(tradersOnly));
        var animals = new SneakInspections(List.of(new MobLabels(sender, true, false)));
        var sneak = new PlayerToggleSneakEvent(viewer, true);
        tradersOnly.onInspect(event);
        traders.onSneak(sneak);
        when(clock.getType()).thenReturn(Material.EMERALD);
        animals.onSneak(sneak);
        verify(world, never()).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
        when(baby.isInvisible()).thenReturn(true, false);
        traders.onSneak(sneak);
        verifyNoInteractions(sender);
        traders.onSneak(sneak);
        verify(sender).spawnText(same(viewer), eq(11), any(), any(), eq(Component.text("Growing · 1s", NamedTextColor.GOLD)),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(baby, never()).getRecipes();
        verify(baby, never()).getInventory();
    }

    @Test
    void hidesPetConditionFromNonOwnersAndNeverLooksUpAnOfflineOwner() {
        for (var pet : List.of(mock(Wolf.class), mock(Cat.class), mock(Parrot.class))) {
            when(pet.isTamed()).thenReturn(false, true);
            when(pet.getOwnerUniqueId()).thenReturn(UUID.randomUUID(), (UUID) null);
            for (int i = 0; i < 3; i++) {
                assertEquals(Component.text("Adult", NamedTextColor.GREEN), MobLabels.statusFor(pet, viewerId));
            }
            verify(pet, never()).getOwner();
            verify(pet, never()).getHealth();
            verify(pet, never()).getAttribute(any());
            verify(pet, never()).setSitting(anyBoolean());
        }
    }

    @Test
    void petHeartsUseTheEffectiveMaximumAndWarnAtOneQuarter() {
        assertEquals(Component.text("3.5/10.0 ♥", NamedTextColor.AQUA), MobLabels.petCondition(7, 20, false));
        assertEquals(Component.text("5.0/20.0 ♥ · Sitting", NamedTextColor.RED), MobLabels.petCondition(10, 40, true));
        assertEquals(Component.text("0.1/3.0 ♥", NamedTextColor.RED), MobLabels.petCondition(.2, 6, false));
        assertEquals(Component.text("5.1/20.2 ♥", NamedTextColor.RED), MobLabels.petCondition(10.1f, 40.4, false));
    }

    @Test
    void pressingSneakWithAClockInspectsTheFirstVisibleAnimalWithoutClickingIt() {
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(animal) ? new RayTraceResult(new Vector(4, 65, 5), animal) : null;
                });
        var sneak = new PlayerToggleSneakEvent(viewer, true);
        when(animal.isTrackedBy(viewer)).thenReturn(false, true);
        when(viewer.canSee(animal)).thenReturn(false, true);
        tools.onSneak(sneak);
        tools.onSneak(sneak);
        verifyNoInteractions(sender);
        verify(animal, never()).getAge();
        tools.onSneak(sneak);
        verify(sender).spawnText(same(viewer), eq(11), any(), any(), eq(Component.text("Adult", NamedTextColor.GREEN)),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(viewer, never()).openInventory(any(org.bukkit.inventory.Inventory.class));
    }

    @Test
    void clockShortcutSkipsIneligibleGesturesUnsentChunksAndWalls() {
        var sneak = new PlayerToggleSneakEvent(viewer, true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        tools.onSneak(new PlayerToggleSneakEvent(viewer, false));
        when(clock.getType()).thenReturn(Material.COMPASS, Material.CLOCK);
        tools.onSneak(sneak);
        when(viewer.isChunkSent(anyLong())).thenReturn(false, true);
        tools.onSneak(sneak);
        when(world.rayTrace(any(), any(), anyDouble(), any(), eq(false), anyDouble(), any()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 4)));
        tools.onSneak(sneak);
        verify(world).rayTrace(any(), any(), anyDouble(), any(), eq(false), anyDouble(), any());
        verifyNoInteractions(sender);
    }

    @Test
    void bowlForecastReusesOneScanAndExcludesConcealedAndUnsuitableFood() {
        var calf = aimedAnimal(mock(Cow.class), Material.CLOCK);
        when(calf.getAge()).thenReturn(-24000);
        var storage = viewer.getInventory();
        when(storage.getItemInOffHand().getType()).thenReturn(Material.BOWL);
        var food = mock(ItemStack.class);
        var hidden = mock(ItemStack.class);
        var grain = mock(Material.class);
        when(grain.translationKey()).thenReturn("item.minecraft.wheat");
        when(food.getType()).thenReturn(grain);
        when(food.getAmount()).thenReturn(4);
        when(calf.isBreedItem(food)).thenReturn(true);
        when(calf.isBreedItem(hidden)).thenReturn(true);
        when(storage.getStorageContents()).thenReturn(new ItemStack[]{food, clock, hidden, food});
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
            tools.onSneak(new PlayerToggleSneakEvent(viewer, true));
        }
        verify(viewer).sendActionBar(Component.text("Adult in 20m 0s · 1 → 18m 0s · 8 → 8m 39s", NamedTextColor.AQUA));
        verify(storage).getStorageContents();
        verify(calf, times(2)).isBreedItem(food);
        verify(calf, never()).isBreedItem(hidden);
        verify(calf, never()).setAge(anyInt());
        verify(food, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @ValueSource(classes = {Cow.class, MushroomCow.class, Chicken.class, Goat.class, Pig.class, Rabbit.class, Sheep.class})
    void standardFarmGrowthStopsAtTheLastUsefulFeeding(Class<? extends Animals> type) {
        var baby = mock(type);
        when(baby.getAge()).thenReturn(-24000, -200, -199, -1);
        assertNull(AnimalGrowth.farm(baby, 0));
        assertEquals(Component.text("Adult in 20m 0s · 1 → 18m 0s · 51 → 9s", NamedTextColor.AQUA),
                AnimalGrowth.farm(baby, Long.MAX_VALUE));
        assertEquals(Component.text("Adult in 10s · 1 → 9s", NamedTextColor.AQUA), AnimalGrowth.farm(baby, 2));
        assertEquals(Component.text("Adult in 10s · Save your food", NamedTextColor.GRAY), AnimalGrowth.farm(baby, 1));
        when(baby.getAgeLock()).thenReturn(true);
        assertNull(AnimalGrowth.farm(baby, 1), "locked baby");
        when(baby.getAgeLock()).thenReturn(false);
        for (int age : List.of(0, 100, Integer.MIN_VALUE)) {
            when(baby.getAge()).thenReturn(age);
            assertNull(AnimalGrowth.farm(baby, 1), "age " + age);
        }
    }

    @Test
    void mountsAndPetsKeepTheirOwnFeedingRules() {
        for (var pet : List.of(mock(Horse.class), mock(Wolf.class), mock(Cat.class))) {
            assertNull(AnimalGrowth.farm(pet, 4));
            verify(pet, never()).getAge();
        }
    }

    @Test
    void anOffhandBowlCountsOnlyVisibleSpeciesFoodOnceAndKeepsTheAnimalTimerLive() {
        var inventory = viewer.getInventory();
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.BOWL);
        var wheat = mock(ItemStack.class);
        var other = mock(ItemStack.class);
        var hidden = mock(ItemStack.class);
        var renamed = mock(ItemStack.class);
        var grain = mock(Material.class);
        when(grain.translationKey()).thenReturn("item.minecraft.wheat");
        when(wheat.getType()).thenReturn(grain);
        when(renamed.getType()).thenReturn(grain);
        when(wheat.getAmount()).thenReturn(63);
        when(renamed.getAmount()).thenReturn(2);
        when(animal.isBreedItem(wheat)).thenReturn(true);
        when(animal.isBreedItem(renamed)).thenReturn(true);
        when(animal.isBreedItem(hidden)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{clock, wheat, null, hidden, other, renamed});
        when(animal.getAge()).thenReturn(-40);
        try (var components = mockStatic(ItemComponents.class); var bukkit = mockStatic(Bukkit.class)) {
            components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            labels.onInspect(event);
            var list = Component.text("Food on hand", NamedTextColor.GOLD)
                    .appendNewline().append(Component.translatable("item.minecraft.wheat", NamedTextColor.WHITE))
                    .append(Component.text(" × 65", NamedTextColor.GREEN));
            verify(sender).spawnText(same(viewer), eq(11), any(), any(),
                    eq(Component.text("Growing · 2s", NamedTextColor.GOLD).appendNewline().append(list)),
                    anyInt(), eq(0f), anyFloat(), eq(Display.Billboard.CENTER));
            labels.refresh();
            when(animal.getAge()).thenReturn(0);
            labels.refresh();
            verify(sender).updateText(viewer, 11, Component.text("Adult", NamedTextColor.GREEN).appendNewline().append(list));
            verify(inventory).getStorageContents();
            verify(animal).isBreedItem(wheat);
            verify(animal, never()).isBreedItem(hidden);
            verify(inventory, never()).getArmorContents();
            verify(renamed, never()).getItemMeta();
            verify(wheat, never()).setAmount(anyInt());
        }
    }

    @Test
    void theFoodListIsShortEvenWhenAnAnimalHasManyOptions() {
        var items = new ItemStack[5];
        for (int i = 0; i < items.length; i++) {
            var food = mock(Material.class);
            when(food.translationKey()).thenReturn("crop." + i);
            items[i] = mock(ItemStack.class);
            when(items[i].getType()).thenReturn(food);
            when(items[i].getAmount()).thenReturn(i + 1);
        }
        try (var components = mockStatic(ItemComponents.class)) {
            var empty = MobLabels.foodOnHand(animal, items);
            assertEquals(Component.text("No matching food on hand", NamedTextColor.GRAY), empty.list());
            assertEquals(0, empty.portions());
            components.verify(() -> ItemComponents.hidesName(items[0]));
            when(animal.isBreedItem(any(ItemStack.class))).thenReturn(true);
            var supplies = MobLabels.foodOnHand(animal, items);
            assertEquals(15, supplies.portions());
            var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
            assertEquals("Food on hand\ncrop.0 × 1\ncrop.1 × 2\ncrop.2 × 3\n+2 more", plain.serialize(supplies.list()));
        }
    }

    @Test
    void ordinaryClockAndUntrackedAnimalsDoNotReadThePlayersSupplies() {
        var inventory = viewer.getInventory();
        labels.onInspect(event);
        when(inventory.getItemInOffHand().getType()).thenReturn(Material.BOWL);
        when(animal.isTrackedBy(viewer)).thenReturn(false);
        labels.onInspect(event);
        verify(inventory, never()).getStorageContents();
        verify(animal, never()).isBreedItem(any(ItemStack.class));
    }

    @Test
    void followsOnlyTheInspectedAnimalUntilExpiryWithoutRepeatingPackets() {
        when(animal.getAge()).thenReturn(-21);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            labels.onInspect(event);
            verify(sender).spawnText(same(viewer), eq(11), any(), eq(new Location(world, 3, 65, 2)),
                    eq(Component.text("Growing · 2s", NamedTextColor.GOLD)), anyInt(), eq(0f), anyFloat(),
                    eq(Display.Billboard.CENTER));
            clearInvocations(sender);
            labels.refresh();
            verifyNoInteractions(sender);
            when(animal.getAge()).thenReturn(0);
            when(animal.getLocation()).thenAnswer(i -> new Location(world, 2, 64, 2));
            for (int i = 0; i < 18; i++) labels.refresh();
            verify(sender).teleport(viewer, 11, new Location(world, 2, 65, 2));
            verify(sender).updateText(viewer, 11, Component.text("Adult", NamedTextColor.GREEN));
            verifyNoMoreInteractions(sender);
            labels.refresh();
            verify(sender).destroy(viewer, 11);
            labels.disable();
            verifyNoMoreInteractions(sender);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aNewClientSessionDoesNotReceivePacketsForAnOldReading(boolean disconnect) {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            labels.onInspect(event);
            verify(sender).nextEntityId();
            clearInvocations(sender);
            if (disconnect) {
                var quit = mock(PlayerQuitEvent.class);
                when(quit.getPlayer()).thenReturn(viewer);
                labels.quit(quit);
            } else {
                var change = mock(PlayerChangedWorldEvent.class);
                when(change.getPlayer()).thenReturn(viewer);
                labels.changeWorld(change);
            }
            when(animal.getAge()).thenReturn(-300);
            labels.refresh();
            labels.disable();
            verifyNoInteractions(sender);
        }
    }

    @Test
    void instantRespawnEndsTheReadingEvenWhenAnotherRefreshNeverSeesTheDeath() {
        labels.onInspect(event);
        var death = mock(PlayerDeathEvent.class);
        when(death.getEntity()).thenReturn(viewer);
        labels.onDeath(death);
        verify(sender).destroy(viewer, 11);
        clearInvocations(sender);
        labels.refresh();
        verifyNoInteractions(sender);
    }

    @Test
    void aDeadViewerCannotStartOrContinueAnInspection() {
        when(viewer.isDead()).thenReturn(true, false, true);
        labels.onInspect(event);
        verifyNoInteractions(sender);
        labels.onInspect(event);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
            labels.refresh();
            verify(sender).destroy(viewer, 11);
            clearInvocations(sender);
            labels.disable();
            verifyNoInteractions(sender);
        }
    }

    @Test
    void requiresGestureAndVisibleTrackedAnimal() {
        when(event.getHand()).thenReturn(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
        labels.onInspect(event);
        when(viewer.isSneaking()).thenReturn(false, true);
        labels.onInspect(event);
        when(clock.getType()).thenReturn(Material.COMPASS, Material.CLOCK);
        labels.onInspect(event);
        when(animal.isTrackedBy(viewer)).thenReturn(false, true);
        labels.onInspect(event);
        when(viewer.canSee(animal)).thenReturn(false, true);
        labels.onInspect(event);
        when(animal.isInvisible()).thenReturn(true, false);
        labels.onInspect(event);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 20, 65, 2));
        labels.onInspect(event);
        verifyNoInteractions(sender);
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test
    void replacesPreviousReadingAndRespectsVisibilityChangesAndShutdown() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(viewerId)).thenReturn(viewer);
            labels.onInspect(event);
            labels.onInspect(event);
            verify(sender).destroy(viewer, 11);
            HologramGroup.GLOBAL.setHidden(viewer, true);
            labels.refresh();
            verify(sender).destroy(viewer, 12);
            clearInvocations(sender);
            labels.onInspect(event);
            verifyNoInteractions(sender);
            HologramGroup.GLOBAL.setHidden(viewer, false);
            labels.onInspect(event);
            labels.disable();
            verify(sender).destroy(viewer, 12);
        } finally {
            HologramGroup.GLOBAL.setHidden(viewer, false);
        }
    }
}
