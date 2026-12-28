package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Beehive;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Hatchable;
import org.bukkit.block.data.type.CaveVinesPlant;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.block.data.type.PitcherCrop;
import org.bukkit.block.data.type.TurtleEgg;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

class FarmInspectionTest {
    private final World world = mock(World.class);
    private final Block plant = mock(Block.class);
    private final Block ground = mock(Block.class);
    private final Ageable crop = mock(Ageable.class);
    private final Farmland soil = mock(Farmland.class);
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final FarmInspection inspections = new FarmInspection(labels);
    private final Player viewer = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);
    private final ItemStack offhand = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(plant.getType()).thenReturn(Material.WHEAT);
        when(plant.getWorld()).thenReturn(world);
        when(plant.getLocation()).thenAnswer(call -> new Location(world, -1, 65, 4));
        when(plant.getX()).thenReturn(-1);
        when(plant.getY()).thenReturn(65);
        when(plant.getZ()).thenReturn(4);
        when(plant.getBlockData()).thenReturn(crop);
        when(plant.getRelative(BlockFace.DOWN)).thenReturn(ground);
        when(crop.getAge()).thenReturn(4);
        when(crop.getMaximumAge()).thenReturn(7);
        when(ground.getType()).thenReturn(Material.FARMLAND);
        when(ground.getBlockData()).thenReturn(soil);
        when(soil.getMoisture()).thenReturn(5);
        when(soil.getMaximumMoisture()).thenReturn(7);
        when(viewer.getUniqueId()).thenReturn(id);
        when(viewer.isSneaking()).thenReturn(true);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(true);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.isEmpty()).thenReturn(true);
        when(click.getPlayer()).thenReturn(viewer);
        when(click.getHand()).thenReturn(EquipmentSlot.HAND);
        when(click.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(click.getClickedBlock()).thenReturn(plant);
        when(sender.nextEntityId()).thenReturn(88, 89);
    }

    private Beehive hive(Material material, BlockFace facing) {
        var hive = mock(Beehive.class);
        var data = mock(org.bukkit.block.data.type.Beehive.class);
        when(plant.getType()).thenReturn(material);
        when(plant.getState(false)).thenReturn(hive);
        when(hive.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(facing);
        when(data.getHoneyLevel()).thenReturn(2);
        when(data.getMaximumHoneyLevel()).thenReturn(5);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        return hive;
    }

    @ParameterizedTest
    @CsvSource({"BEE_NEST,SHEARS,NORTH,true,false,true", "BEEHIVE,GLASS_BOTTLE,EAST,false,true,true",
            "BEE_NEST,GLASS_BOTTLE,SOUTH,false,false,false", "BEEHIVE,SHEARS,WEST,true,true,false"})
    void checksSmokeBeforeHarvestAndMarksTheHivesFront(Material type, Material tool, BlockFace face,
                                                       boolean smoke, boolean clear, boolean animals) {
        var hive = hive(type, face);
        when(hive.isSedated()).thenReturn(smoke);
        var exit = mock(Block.class);
        when(plant.getRelative(face)).thenReturn(exit);
        when(exit.isPassable()).thenReturn(clear);
        var held = mock(ItemStack.class);
        when(held.getType()).thenReturn(tool);
        when(viewer.getInventory().getItemInMainHand()).thenReturn(held);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -.5, 67, 2));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        var hit = new RayTraceResult(new Vector(-.5, 66, 4.5), plant, BlockFace.UP);
        if (animals && tool == Material.SHEARS) {
            when(world.rayTrace(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any())).thenReturn(hit);
        } else {
            when(world.rayTraceBlocks(any(), any(), eq(6d), eq(FluidCollisionMode.NEVER), eq(false))).thenReturn(hit);
        }
        new SneakInspections(List.of(inspections, new HarvestInspection(animals, true)))
                .onSneak(new PlayerToggleSneakEvent(viewer, true));
        var text = ArgumentCaptor.forClass(Component.class);
        verify(viewer).sendActionBar(text.capture());
        assertEquals("Honey 2/5 · " + (smoke ? "Smoke detected" : "No smoke") + " · Exit "
                + face.name().toLowerCase(Locale.ROOT) + (clear ? " clear" : " blocked"),
                PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        var points = ArgumentCaptor.forClass(Location.class);
        var colors = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(viewer, times(3)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d), eq(0d), eq(0d),
                colors.capture());
        var tip = points.getAllValues().getFirst().toVector().subtract(new Vector(-.5, 66.08, 4.5));
        assertEquals(.45, tip.dot(face.getDirection()), 1e-6);
        assertTrue(colors.getAllValues().stream().allMatch(p -> p.getColor().equals(clear ? Color.LIME : Color.ORANGE)));
        verify(exit).isPassable();
        verify(hive, never()).getFlower();
        verify(hive, never()).releaseEntities();
        verify(held, never()).setAmount(anyInt());
        verifyNoInteractions(sender);
    }

    @Test
    void skipsOnlyTheExitWhenTheNextColumnIsUnloadedOrUnsent() {
        hive(Material.BEEHIVE, BlockFace.EAST);
        when(world.isChunkLoaded(0, 0)).thenReturn(false, true);
        HiveReading.inspect(viewer, plant);
        HiveReading.inspect(viewer, plant);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(viewer, times(2)).sendActionBar(text.capture());
        text.getAllValues().forEach(line -> assertEquals("Honey 2/5 · No smoke",
                PlainTextComponentSerializer.plainText().serialize(line)));
        verify(plant, never()).getRelative(BlockFace.EAST);
        verify(viewer, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(), anyDouble(),
                anyDouble(), any(Particle.DustOptions.class));
    }

    private ItemStack waterBucket(Material center) {
        var bucket = mock(ItemStack.class);
        when(bucket.getType()).thenReturn(Material.WATER_BUCKET);
        when(plant.getType()).thenReturn(center);
        when(viewer.getInventory().getItemInMainHand()).thenReturn(bucket);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -.5, 67, 2));
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(viewer.isChunkSent(anyLong())).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.ALWAYS), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(-.5, 66, 4.5), plant, BlockFace.UP));
        return bucket;
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"FARMLAND", "DIRT", "DIRT_PATH", "GRASS_BLOCK"})
    void waterBucketPreviewsTheFullSquareWithoutCheckingOrChangingNeighboringBlocks(Material center) {
        var bucket = waterBucket(center);
        var press = new PlayerToggleSneakEvent(viewer, true);
        new SneakInspections(List.of(inspections)).onSneak(press);
        var points = ArgumentCaptor.forClass(Location.class);
        verify(viewer, times(36)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(36, points.getAllValues().stream().distinct().count());
        for (var point : points.getAllValues()) {
            assertTrue(point.getX() >= -5 && point.getX() <= 4);
            assertTrue(point.getZ() >= 0 && point.getZ() <= 9);
            assertTrue(point.getX() == -5 || point.getX() == 4 || point.getZ() == 0 || point.getZ() == 9);
            assertEquals(66.05, point.getY(), .00001);
        }
        var text = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(viewer), eq(88), any(), eq(new Location(world, -.5, 66.1, 4.5)),
                text.capture(), anyInt(), anyFloat(), anyFloat(), any());
        assertTrue(text.getValue().toString().contains("9 × 9"));
        assertTrue(text.getValue().toString().contains("80"));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(plant, never()).getRelative(any(BlockFace.class));
        verify(plant, never()).setType(any());
        verify(bucket, never()).setAmount(anyInt());
        assertFalse(press.isCancelled());
    }

    @Test
    void emptyBucketOutlinesTheAimedWaterWithoutScoopingItOrCheckingSoilBehindIt() {
        var bucket = waterBucket(Material.OAK_SLAB);
        when(bucket.getType()).thenReturn(Material.BUCKET);
        try (var fluids = mockStatic(FarmInspection.class)) {
            fluids.when(() -> FarmInspection.hasWater(plant)).thenReturn(false, true);
            inspections.inspect(viewer, bucket);
            verifyNoInteractions(sender);
            inspections.inspect(viewer, bucket);
            fluids.verify(() -> FarmInspection.hasWater(plant), times(2));
        }
        var text = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(viewer), eq(88), any(), eq(new Location(world, -.5, 66.1, 4.5)),
                text.capture(), anyInt(), anyFloat(), anyFloat(), any());
        assertTrue(text.getValue().toString().contains("9 × 9"));
        assertTrue(text.getValue().toString().contains("one below"));
        verify(viewer, times(36)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), eq(FluidCollisionMode.NEVER), anyBoolean());
        verify(plant, never()).getState(anyBoolean());
        verify(plant, never()).setType(any());
        verify(bucket, never()).setAmount(anyInt());
    }

    @Test
    void noFluidLookupPastAnUnsentTargetOrForAFullBucketOverWater() {
        var bucket = waterBucket(Material.WATER);
        inspections.inspect(viewer, bucket);
        when(bucket.getType()).thenReturn(Material.BUCKET);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(false);
        inspections.inspect(viewer, bucket);
        verify(world, never()).getFluidData(anyInt(), anyInt(), anyInt());
        verifyNoInteractions(sender);
    }

    @Test
    void theFarmPlanOmitsDotsOutsideReceivedChunks() {
        var bucket = waterBucket(Material.DIRT);
        when(viewer.isChunkSent(0L)).thenReturn(false);
        inspections.inspect(viewer, bucket);
        var points = ArgumentCaptor.forClass(Location.class);
        verify(viewer, times(18)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertTrue(points.getAllValues().stream().allMatch(point -> point.getX() < 0));
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void theWaterPreviewRequiresSoilAndSkipsTheNetherAndUnsentTargets() {
        var bucket = waterBucket(Material.STONE);
        inspections.inspect(viewer, bucket);
        when(plant.getType()).thenReturn(Material.DIRT);
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER, World.Environment.NORMAL);
        inspections.inspect(viewer, bucket);
        when(viewer.isChunkSent(Chunk.getChunkKey(-1, 0))).thenReturn(false);
        inspections.inspect(viewer, bucket);
        verifyNoInteractions(sender);
        verify(viewer, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void readsRemainingLayersOfAComposterWithoutEmptyingItOrUsingBoneMeal() {
        var meal = mock(ItemStack.class);
        when(meal.getType()).thenReturn(Material.BONE_MEAL);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -.5, 65.5, 2));
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(-.5, 65.5, 4), plant, BlockFace.NORTH));
        var compost = mock(Levelled.class);
        when(plant.getType()).thenReturn(Material.COMPOSTER);
        when(plant.getBlockData()).thenReturn(compost);
        when(compost.getLevel()).thenReturn(6, 7, 8);
        when(compost.getMaximumLevel()).thenReturn(8);
        inspections.inspect(viewer, meal);
        verify(sender).spawnText(same(viewer), eq(88), any(), eq(new Location(world, -.5, 65.5, 3.9)),
                eq(Component.text("Compost · 1 layer left", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
        assertEquals(Component.text("Compost settling · Bone meal soon", NamedTextColor.GOLD),
                CompostReading.inspect(plant, offhand));
        assertEquals(ActivityLabels.composterText(8, 8), CompostReading.inspect(plant, offhand));
        verify(plant, never()).setBlockData(any());
        verify(meal, never()).setAmount(anyInt());
        verify(offhand, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"0,6,0.30,100%,0%", "0,7,0.30,100%,<1%", "0,7,0.50,100%,2%", "0,8,0.50,100%,6%",
            "6,1,0.30,30%,30%", "6,2,0.30,30%,51%", "6,64,0.85,85%,>99%", "5,3,0.50,50%,50%",
            "3,3,1.0,100%,0%", "3,4,1.0,100%,100%", "1,64,0.30,30%,>99%"})
    void separatesNextLayerFromWholeStackOdds(int level, int count, double chance, String next, String stack) {
        var text = Component.text("Next layer · " + next, NamedTextColor.GREEN)
                .appendNewline().append(Component.text("Fill with " + count + " · " + stack, NamedTextColor.GOLD));
        assertEquals(text, CompostReading.odds(level, 7, count, chance));
    }

    @Test
    void boneMealAllowsACropCheckWithoutAUseOrClick() {
        ItemStack meal = mock(ItemStack.class);
        when(viewer.getInventory().getItemInMainHand()).thenReturn(meal);
        when(meal.getType()).thenReturn(Material.BONE_MEAL);
        when(viewer.getEyeLocation()).thenReturn(new Location(world, -.5, 65.5, 2));
        when(world.isChunkLoaded(-1, 0)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(-.5, 65.5, 4), plant, BlockFace.NORTH));
        var tools = new SneakInspections(List.of(inspections));
        var press = new PlayerToggleSneakEvent(viewer, true);
        Component expected = FarmInspection.text(plant);
        tools.onSneak(press);
        verify(sender).spawnText(same(viewer), eq(88), any(), eq(new Location(world, -.5, 65.5, 3.9)),
                eq(expected), anyInt(), anyFloat(), anyFloat(), any());
        assertFalse(press.isCancelled());
        verify(meal, never()).setAmount(anyInt());
        verify(plant, never()).setBlockData(any());
        tools.onSneak(new PlayerToggleSneakEvent(viewer, false));
        when(viewer.hasActiveItem()).thenReturn(true, false);
        tools.onSneak(press);
        when(meal.getType()).thenReturn(Material.BONE);
        tools.onSneak(press);
        when(meal.getType()).thenReturn(Material.BONE_MEAL);
        when(viewer.isChunkSent(anyLong())).thenReturn(false);
        tools.onSneak(press);
        verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,false", "2,true", "3,true"})
    void sweetBerriesCanBePickedBeforeFullGrowth(int age, boolean ready) {
        when(plant.getType()).thenReturn(Material.SWEET_BERRY_BUSH);
        when(crop.getAge()).thenReturn(age);
        when(crop.getMaximumAge()).thenReturn(3);
        var expected = Component.text("Sweet berries · " + (ready ? "Ready " : "Growing ") + age + "/3",
                ready ? NamedTextColor.GREEN : NamedTextColor.GOLD);
        assertEquals(expected, FarmInspection.aimedText(plant));
        assertNull(FarmInspection.text(plant));
        verify(crop, never()).setAge(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"CAVE_VINES", "CAVE_VINES_PLANT"})
    void checksTheAimedVineSegmentWithoutHarvestingIt(Material type) {
        when(plant.getType()).thenReturn(type);
        var vine = mock(CaveVinesPlant.class);
        when(plant.getBlockData()).thenReturn(vine);
        when(vine.hasBerries()).thenReturn(true, false);
        assertEquals(Component.text("Glow berries · Ready", NamedTextColor.GREEN), FarmInspection.aimedText(plant));
        assertEquals(Component.text("No glow berries", NamedTextColor.GOLD), FarmInspection.aimedText(plant));
        verify(vine, never()).setBerries(anyBoolean());
        verify(plant, never()).getRelative(any(BlockFace.class));
        assertNull(FarmInspection.text(plant));
    }

    @Test
    void inspectingASnifferEggShowsItsCurrentStageOnlyToTheViewer() {
        var egg = mock(Hatchable.class);
        when(plant.getType()).thenReturn(Material.SNIFFER_EGG);
        when(plant.getBlockData()).thenReturn(egg);
        when(egg.getHatch()).thenReturn(1);
        when(egg.getMaximumHatch()).thenReturn(2);
        inspections.onFarmInspect(click);
        verify(sender).spawnText(same(viewer), eq(88), any(), eq(new Location(world, -.5, 66.1, 4.5)),
                eq(Component.text("Sniffer egg", NamedTextColor.AQUA)
                        .append(Component.text(" · Hatch stage 2/3", NamedTextColor.GOLD))),
                anyInt(), anyFloat(), anyFloat(), any());
        verify(world, never()).getPlayers();
        verify(egg, never()).setHatch(anyInt());
        verify(click, never()).setCancelled(anyBoolean());
    }

    @ParameterizedTest
    @CsvSource({"1,0,1 turtle egg,1", "4,2,4 turtle eggs,3"})
    void reportsTheNumberOfTurtleEggsSeparatelyFromTheirHatchStage(int count, int hatch, String name, int stage) {
        var eggs = mock(TurtleEgg.class);
        when(plant.getType()).thenReturn(Material.TURTLE_EGG);
        when(plant.getBlockData()).thenReturn(eggs);
        when(eggs.getEggs()).thenReturn(count);
        when(eggs.getHatch()).thenReturn(hatch);
        when(eggs.getMaximumHatch()).thenReturn(2);
        assertEquals(Component.text(name, NamedTextColor.AQUA)
                .append(Component.text(" · Hatch stage " + stage + "/3", NamedTextColor.GOLD)),
                FarmInspection.text(plant));
        verify(plant, never()).getRelative(any(BlockFace.class));
        verify(eggs, never()).setEggs(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"TURTLE_EGG, RED_SAND, true, On sand", "TURTLE_EGG, MOSS_BLOCK, false, Needs sand to hatch",
            "SNIFFER_EGG, MOSS_BLOCK, true, On hatch boost block", "SNIFFER_EGG, SAND, false, No hatch boost block"})
    void boneMealChecksTheBlockUnderEachKindOfEgg(Material type, Material below, boolean match, String line) {
        boolean turtle = type == Material.TURTLE_EGG;
        Hatchable egg = turtle ? mock(TurtleEgg.class) : mock(Hatchable.class);
        when(plant.getType()).thenReturn(type);
        when(plant.getBlockData()).thenReturn(egg);
        when(ground.getType()).thenReturn(below);
        var status = FarmInspection.text(plant);
        try (var tags = mockStatic(ItemComponents.class)) {
            tags.when(() -> ItemComponents.hatchGround(below, turtle)).thenReturn(match).thenReturn(null);
            assertEquals(status.appendNewline().append(Component.text(line, match ? NamedTextColor.GREEN : NamedTextColor.GOLD)),
                    FarmInspection.aimedText(plant));
            assertEquals(status, FarmInspection.aimedText(plant));
        }
        verify(egg, never()).setHatch(anyInt());
        verify(ground, never()).getState();
    }

    @Test
    void aSnifferEggAtMinimumHeightHasNoBoostBlock() {
        when(world.getMinHeight()).thenReturn(65);
        when(plant.getType()).thenReturn(Material.SNIFFER_EGG);
        when(plant.getBlockData()).thenReturn(mock(Hatchable.class));
        try (var tags = mockStatic(ItemComponents.class)) {
            tags.when(() -> ItemComponents.hatchGround(Material.AIR, false)).thenReturn(false);
            assertEquals(FarmInspection.text(plant).appendNewline()
                    .append(Component.text("No hatch boost block", NamedTextColor.GOLD)), FarmInspection.aimedText(plant));
            tags.verify(() -> ItemComponents.hatchGround(Material.AIR, false));
        }
        verify(plant, never()).getRelative(any(BlockFace.class));
    }

    @Test
    void theLastTorchflowerCropStageStillNeedsToBloom() {
        when(plant.getType()).thenReturn(Material.TORCHFLOWER_CROP);
        when(crop.getAge()).thenReturn(1);
        when(crop.getMaximumAge()).thenReturn(1);
        var moisture = Component.text("Moisture 5/7", NamedTextColor.AQUA);
        assertEquals(Component.text("Growth 1/2", NamedTextColor.GOLD)
                .append(Component.text(" · ", NamedTextColor.GRAY)).append(moisture), FarmInspection.text(plant));
        when(plant.getType()).thenReturn(Material.TORCHFLOWER);
        assertEquals(Component.text("Fully grown", NamedTextColor.GREEN)
                .append(Component.text(" · ", NamedTextColor.GRAY)).append(moisture), FarmInspection.text(plant));
    }

    @Test
    void bothHalvesOfAPitcherCropUseTheSoilBelowTheLowerHalf() {
        var lower = mock(Block.class);
        var topData = mock(PitcherCrop.class);
        var bottomData = mock(PitcherCrop.class);
        when(plant.getType()).thenReturn(Material.PITCHER_CROP);
        when(plant.getBlockData()).thenReturn(topData);
        when(plant.getRelative(BlockFace.DOWN)).thenReturn(lower);
        when(lower.getType()).thenReturn(Material.PITCHER_CROP);
        when(lower.getY()).thenReturn(64);
        when(lower.getWorld()).thenReturn(world);
        when(lower.getRelative(BlockFace.DOWN)).thenReturn(ground);
        when(lower.getBlockData()).thenReturn(bottomData);
        when(topData.getHalf()).thenReturn(Bisected.Half.TOP);
        when(bottomData.getHalf()).thenReturn(Bisected.Half.BOTTOM);
        for (var half : List.of(topData, bottomData)) {
            when(half.getAge()).thenReturn(3);
            when(half.getMaximumAge()).thenReturn(4);
        }
        var expected = Component.text("Growth 3/4", NamedTextColor.GOLD)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text("Moisture 5/7", NamedTextColor.AQUA));
        assertEquals(expected, FarmInspection.text(plant));
        assertEquals(expected, FarmInspection.text(lower));
        when(world.getMinHeight()).thenReturn(64);
        assertEquals(Component.text("Growth 3/4", NamedTextColor.GOLD), FarmInspection.text(plant));
    }

    @ParameterizedTest
    @CsvSource({"ATTACHED_MELON_STEM,EAST,Melon to the east", "ATTACHED_PUMPKIN_STEM,NORTH,Pumpkin to the north"})
    void attachedStemsReportFruitDirectionWithoutReadingTheAdjacentChunk(Material type, BlockFace face, String label) {
        Directional data = mock(Directional.class);
        when(plant.getType()).thenReturn(type);
        when(plant.getBlockData()).thenReturn(data);
        when(data.getFacing()).thenReturn(face);
        assertEquals(Component.text(label, NamedTextColor.GREEN)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text("Moisture 5/7", NamedTextColor.AQUA)), FarmInspection.text(plant));
        verify(plant, never()).getRelative(face);
    }

    @Test
    void combinesGrowthAndMoistureAndFlagsDrySoil() {
        assertEquals(Component.text("Growth 4/7", NamedTextColor.GOLD)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text("Moisture 5/7", NamedTextColor.AQUA)), FarmInspection.text(plant));
        when(soil.getMoisture()).thenReturn(0);
        assertEquals(Component.text("Moisture 0/7", NamedTextColor.RED), FarmInspection.text(ground));
        when(ground.getBlockData()).thenReturn(null);
        assertEquals(Component.text("Growth 4/7", NamedTextColor.GOLD), FarmInspection.text(plant));
    }

    @Test
    void usesTheSpecificCropMaximumAndSkipsUnrelatedAgeableBlocks() {
        when(crop.getAge()).thenReturn(3);
        when(crop.getMaximumAge()).thenReturn(3);
        when(plant.getType()).thenReturn(Material.NETHER_WART);
        assertEquals(Component.text("Fully grown", NamedTextColor.GREEN), FarmInspection.text(plant));
        when(plant.getType()).thenReturn(Material.CACTUS);
        assertNull(FarmInspection.text(plant));
        verify(plant, never()).getRelative(any(BlockFace.class));
    }

    @Test
    void keepsOnePrivateReadingAndCleansItUpAfterFortyTicks() {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(viewer);
            inspections.onFarmInspect(click);
            inspections.onFarmInspect(click);
            verify(sender).destroy(viewer, 88);
            verify(sender).spawnText(same(viewer), eq(89), any(), eq(new Location(world, -.5, 66.1, 4.5)),
                    any(), anyInt(), anyFloat(), anyFloat(), any());
            verify(world, never()).getPlayers();
            verify(click, never()).setCancelled(anyBoolean());
            for (int i = 0; i < 19; i++) labels.refresh();
            verify(sender, never()).destroy(viewer, 89);
            labels.refresh();
            labels.disable();
            verify(sender).destroy(viewer, 89);
        }
    }

    @Test
    void filtersOrdinaryClicksHeldItemsHiddenPlayersAndUnsentChunksBeforeReadingCrops() {
        when(click.getHand()).thenReturn(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
        when(click.hasItem()).thenReturn(true, false);
        when(viewer.isSneaking()).thenReturn(false, true);
        when(offhand.isEmpty()).thenReturn(false, true);
        when(viewer.isChunkSent(anyLong())).thenReturn(false, true);
        for (int i = 0; i < 5; i++) inspections.onFarmInspect(click);
        HologramGroup.GLOBAL.setHidden(viewer, true);
        try {
            inspections.onFarmInspect(click);
        } finally {
            HologramGroup.GLOBAL.setHidden(viewer, false);
        }
        verify(plant, never()).getBlockData();
        verifyNoInteractions(sender);
    }
}
