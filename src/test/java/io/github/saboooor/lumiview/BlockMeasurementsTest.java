package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Scaffolding;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class BlockMeasurementsTest extends ItemComponentFixture {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final BlockMeasurements measurements = new BlockMeasurements(labels, true);
    private final SneakInspections tool = new SneakInspections(List.of(measurements));
    private final World world = mock(World.class);
    private final World otherWorld = mock(World.class);
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final UUID id = UUID.randomUUID();
    private final ItemStack string = mock(ItemStack.class);
    private final ItemStack sample = mock(ItemStack.class);
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);
    private final Block target = mock(Block.class);
    private final Location first = new Location(world, 2, 66, 7);
    private final Location second = new Location(world, -2, 64, 4);
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[0]);
        when(inventory.getItemInMainHand()).thenReturn(string);
        when(inventory.getItemInOffHand()).thenReturn(sample);
        when(sample.isEmpty()).thenReturn(true);
        components.when(() -> ItemComponents.visibleBlock(sample)).thenCallRealMethod();
        when(string.getType()).thenReturn(Material.STRING);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getEyeLocation()).thenAnswer(call -> new Location(world, 2, 66, 1));
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(target.getLocation()).thenReturn(first, second);
        when(world.rayTraceBlocks(any(), any(), eq(12.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(2, 66, 7), target, BlockFace.NORTH),
                        new RayTraceResult(new Vector(-2, 64, 4), target, BlockFace.DOWN));
        when(sender.nextEntityId()).thenReturn(12, 13, 14, 15);
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
    }

    @AfterEach
    void reset() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void verifyCorner(int entityId) {
        verify(sender).spawnText(same(player), eq(entityId), any(), any(),
                eq(Component.text("◆ First corner", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
    }

    @Test
    void aDistantSpyglassCornerAndLocalStringCornerShareOneMeasurement() {
        var pins = new SpyglassPins(sender, false, measurements);
        var glass = mock(ItemStack.class);
        when(glass.getType()).thenReturn(Material.SPYGLASS);
        when(player.getActiveItem()).thenReturn(glass);
        when(player.hasActiveItem()).thenReturn(true);
        when(inventory.getItemInOffHand()).thenReturn(string);
        var distant = mock(Block.class);
        when(distant.getZ()).thenReturn(48);
        when(distant.getLocation()).thenReturn(new Location(world, 2, 66, 48));
        when(world.rayTraceBlocks(any(), any(), eq(64.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(2, 66, 48), distant, BlockFace.NORTH));
        pins.onSneak(sneak);
        tool.onSneak(sneak);
        verifyCorner(12);
        assertNull(pins.destination(player));
        when(player.hasActiveItem()).thenReturn(false);
        when(inventory.getItemInOffHand()).thenReturn(sample);
        tool.onSneak(sneak);
        verify(sender).destroy(player, 12);
        verify(sender).spawnText(same(player), eq(13), any(), any(),
                eq(Component.text("X 1 · Y 1 · Z 42", NamedTextColor.AQUA).appendNewline()
                        .append(Component.text("42 blocks", NamedTextColor.GREEN))), anyInt(), anyFloat(), anyFloat(), any());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(glass, never()).setAmount(anyInt());
        verify(string, never()).setAmount(anyInt());
    }

    @Test
    void twoMarksGiveAnInclusiveBoxForFiveSecondsWithoutUsingStringOrReadingTheInterior() {
        tool.onSneak(sneak);
        verifyCorner(12);
        tool.onSneak(new PlayerToggleSneakEvent(player, false));
        tool.onSneak(sneak);
        verify(sender).destroy(player, 12);
        verify(sender).spawnText(same(player), eq(13), any(), eq(new Location(world, -2, 63.5, 4)),
                eq(Component.text("X 5 · Y 3 · Z 4", NamedTextColor.AQUA).append(Component.newline())
                        .append(Component.text("60 blocks", NamedTextColor.GREEN))), anyInt(), anyFloat(), anyFloat(), any());
        for (int i = 0; i < 49; i++) labels.refresh();
        verify(sender, never()).destroy(player, 13);
        labels.refresh();
        verify(sender).destroy(player, 13);
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(string, never()).setAmount(anyInt());
        assertFalse(sneak.isCancelled());
    }

    private void loadWorld() {
        UUID worldId = UUID.randomUUID();
        when(world.getUID()).thenReturn(worldId);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
        when(player.getWorld()).thenReturn(world);
    }

    private Player nearbyBuilder() {
        loadWorld();
        labels.measure(player, first, first);
        labels.measure(player, second, second);
        Player friend = mock(Player.class);
        UUID friendId = UUID.randomUUID();
        when(friend.getUniqueId()).thenReturn(friendId);
        when(friend.getWorld()).thenReturn(world);
        when(friend.getEyeLocation()).thenAnswer(call -> new Location(world, 2, 66, 0));
        when(friend.isChunkSent(anyLong())).thenReturn(true);
        when(friend.isTrackedBy(player)).thenReturn(true);
        when(player.isTrackedBy(friend)).thenReturn(true);
        when(friend.canSee((Entity) player)).thenReturn(true);
        when(player.canSee(friend)).thenReturn(true);
        bukkit.when(() -> Bukkit.getPlayer(friendId)).thenReturn(friend);
        when(world.rayTrace(any(), any(), eq(5.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(player) ? new RayTraceResult(new Vector(2, 66, 1), player) : null;
                });
        clearInvocations(player, inventory);
        return friend;
    }

    @Test
    void aStairSampleWithOffhandStringMarksARoofAndRefreshUsesTheNewStairs() {
        loadWorld();
        when(world.getMaxHeight()).thenReturn(320);
        when(inventory.getItemInMainHand()).thenReturn(sample);
        when(inventory.getItemInOffHand()).thenReturn(string);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getType()).thenReturn(Material.OAK_STAIRS);
        when(target.getLocation()).thenReturn(first, first.clone().add(6, 0, 10));
        tool.onSneak(sneak);
        verifyCorner(12);
        tool.onSneak(sneak);
        var plain = PlainTextComponentSerializer.plainText();
        when(sample.getType()).thenReturn(Material.RESIN_BRICK_STAIRS);
        var result = labels.recallMeasurement(player, "lv");
        assertTrue(plain.serialize(result).endsWith("Gable · Ridge N–S · 3.5 high\n66 stairs + 11 slabs"));
        assertTrue(result.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(
                "?66x =resin_brick_stairs\n?11x =resin_brick_slab").equals(c.clickEvent())));
        when(sample.getType()).thenReturn(Material.SMOOTH_STONE_SLAB);
        var lower = labels.recallMeasurement(player, "lv");
        assertTrue(plain.serialize(lower).endsWith("Gable · Ridge N–S · 2 high\n77 slabs"));
        assertTrue(lower.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(
                "?77x =smooth_stone_slab").equals(c.clickEvent())));
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("Gable"));
        verify(sample, never()).setAmount(anyInt());
        assertFalse(sneak.isCancelled());
    }

    @Test
    void aGuestCanDrawARoofWithPersonalStairsWithoutReadingTheBuildersInventory() {
        second.setY(first.getY());
        when(world.getMaxHeight()).thenReturn(320);
        var friend = nearbyBuilder();
        var tools = mock(PlayerInventory.class);
        var stairs = mock(ItemStack.class);
        when(stairs.getType()).thenReturn(Material.BRICK_STAIRS);
        when(friend.getInventory()).thenReturn(tools);
        when(tools.getItemInMainHand()).thenReturn(stairs);
        when(tools.getItemInOffHand()).thenReturn(string);
        labels.shareMeasurement(player, "lv", true);
        var result = labels.viewMeasurement(friend, "lv");
        assertTrue(PlainTextComponentSerializer.plainText().serialize(result).endsWith("Gable · Ridge E–W · 2 high\n20 stairs"));
        verifyNoInteractions(inventory);
        labels.shareMeasurement(player, "lv", false);
        assertNull(labels.viewMeasurement(friend, "lv"));
    }

    @Test
    void aGuestChecksOnlyTheirOwnLineMaterialAndInventory() {
        var friend = nearbyBuilder();
        labels.shareMeasurement(player, "lv", true);
        var bag = mock(PlayerInventory.class);
        when(friend.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(string);
        when(string.getType()).thenReturn(Material.STONE);
        components.when(() -> ItemComponents.visibleBlock(string)).thenReturn(true);
        when(bag.getItemInOffHand()).thenReturn(sample);
        when(sample.getType()).thenReturn(Material.SPECTRAL_ARROW);
        var plan = mock(RequestPlan.class);
        when(plan.packed()).thenReturn(true);
        when(plan.supplies(bag, "alias", java.util.Map.of(Material.STONE, 10L))).thenReturn(Component.text("Private shortages"));
        var report = labels.measurementSupplies(friend, "alias", true, plan);
        var plain = PlainTextComponentSerializer.plainText().serialize(report);
        assertTrue(plain.contains("Connected · 10 blocks"));
        assertTrue(plain.contains("Private shortages"));
        assertEquals(ClickEvent.runCommand("/alias measure view packed"), report.children().getFirst().clickEvent());
        verify(player, never()).getInventory();
        verifyNoInteractions(inventory);
    }

    @Test
    void guestRefreshUsesPersonalSuppliesAndKeepsTheirOwnCorner() {
        Player friend = nearbyBuilder();
        var supplies = mock(PlayerInventory.class);
        var block = mock(ItemStack.class);
        when(friend.getInventory()).thenReturn(supplies);
        when(supplies.getStorageContents()).thenReturn(new ItemStack[0]);
        when(supplies.getItemInOffHand()).thenReturn(block);
        when(block.getType()).thenReturn(Material.STONE);
        when(block.getMaxStackSize()).thenReturn(64);
        when(block.getAmount()).thenReturn(11, 20);
        components.when(() -> ItemComponents.visibleBlock(block)).thenReturn(true);
        labels.measure(friend, first, first);
        assertNull(labels.viewMeasurement(friend, "lv"));
        var offer = labels.shareMeasurement(player, "lv", true);
        assertEquals(ClickEvent.runCommand("/lv measure stop"), offer.children().getLast().clickEvent());
        var plain = PlainTextComponentSerializer.plainText();
        var text = labels.viewMeasurement(friend, "lv");
        assertTrue(plain.serialize(text).startsWith("Shared measurement · 1m 0s left [Refresh]\nX 5 · Y 3 · Z 4\n60 blocks"));
        assertTrue(plain.serialize(text).endsWith("Have 11 · Fill needs 49 · Shell needs 43"));
        assertEquals(ClickEvent.runCommand("/lv measure view"), text.children().getFirst().clickEvent());
        assertTrue(plain.serialize(labels.viewMeasurement(friend, "lv")).endsWith("Have 20 · Fill needs 40 · Shell needs 34"));
        when(block.getType()).thenReturn(Material.GLOW_INK_SAC);
        labels.viewMeasurement(friend, "lv");
        verify(friend, atLeastOnce()).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(player, never()).getInventory();
        verifyNoInteractions(inventory);
        assertNull(labels.lastSize(friend));
        labels.shareMeasurement(player, "lv", false);
        assertNull(labels.viewMeasurement(friend, "lv"));
        assertNotNull(labels.lastSize(player));
        labels.measure(friend, first, first);
        assertEquals(new BlockMeasurements.Size(1, 1, 1), labels.lastSize(friend));
    }

    @ParameterizedTest
    @ValueSource(strings = {"owner hidden", "guest hidden", "spectator", "invisible", "dead", "one way", "unseen",
            "guest untracked", "owner untracked", "other world", "unsent", "replaced", "cleared"})
    void aSharedViewRechecksBothPlayersAndTheCurrentSelection(String change) {
        Player friend = nearbyBuilder();
        labels.shareMeasurement(player, "lv", true);
        switch (change) {
            case "owner hidden" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "guest hidden" -> HologramGroup.ACTIVITY.setHidden(friend, true);
            case "spectator" -> when(friend.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "invisible" -> when(player.isInvisible()).thenReturn(true);
            case "dead" -> when(player.isDead()).thenReturn(true);
            case "one way" -> when(player.canSee(friend)).thenReturn(false);
            case "unseen" -> when(friend.canSee((Entity) player)).thenReturn(false);
            case "guest untracked" -> when(friend.isTrackedBy(player)).thenReturn(false);
            case "owner untracked" -> when(player.isTrackedBy(friend)).thenReturn(false);
            case "other world" -> when(friend.getWorld()).thenReturn(otherWorld);
            case "unsent" -> when(friend.isChunkSent(anyLong())).thenReturn(false);
            case "replaced" -> {
                labels.measure(player, first, first);
                labels.measure(player, second, second);
            }
            case "cleared" -> labels.clearMeasurement(player);
            default -> fail(change);
        }
        assertNull(labels.viewMeasurement(friend, "lv"));
        verify(friend, never()).getInventory();
    }

    @Test
    void swappingStringAndInkRedrawsWithoutTracingOrMovingTheNextCorner() {
        loadWorld();
        labels.measure(player, first, first);
        labels.measure(player, second, second);
        labels.measure(player, first, first);
        when(player.hasPermission("lumiview.toggle")).thenReturn(true);
        when(inventory.getItemInMainHand()).thenReturn(sample);
        when(inventory.getItemInOffHand()).thenReturn(string);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getType()).thenReturn(Material.GLOW_INK_SAC);
        tool.onSneak(sneak);
        verify(player).sendActionBar(Component.text("X 5 · Y 3 · Z 4", NamedTextColor.AQUA));
        verify(player, times(44)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verify(world, never()).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
        verify(sender, never()).destroy(player, 14);
        verify(sample, never()).setAmount(anyInt());
        verify(string, never()).setAmount(anyInt());
        labels.measure(player, first, first);
        assertEquals(new BlockMeasurements.Size(1, 1, 1), labels.lastSize(player));
        labels.clearMeasurement(player);
        tool.onSneak(sneak);
        verify(player).sendActionBar(any(Component.class));
    }

    @Test
    void offhandPaperChecksPermissionAndConsentEveryTimeBeforeDrawingForTheGuestAlone() {
        Player friend = nearbyBuilder();
        var bag = mock(PlayerInventory.class);
        var ink = mock(ItemStack.class);
        var paper = mock(ItemStack.class);
        when(friend.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(ink);
        when(bag.getItemInOffHand()).thenReturn(paper);
        when(ink.getType()).thenReturn(Material.GLOW_INK_SAC);
        when(paper.getType()).thenReturn(Material.PAPER);
        var press = new PlayerToggleSneakEvent(friend, true);
        labels.shareMeasurement(player, "lv", true);
        tool.onSneak(press);
        when(friend.hasPermission("lumiview.toggle")).thenReturn(true);
        new BlockMeasurements(labels, false).inspect(friend, ink);
        verify(friend, never()).getEyeLocation();
        tool.onSneak(press);
        verify(friend).sendActionBar(Component.text("Shared · X 5 · Y 3 · Z 4", NamedTextColor.AQUA));
        labels.shareMeasurement(player, "lv", false);
        tool.onSneak(press);
        verify(friend).sendActionBar(any(Component.class));
        verify(friend, times(44)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(player, never()).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        verify(bag, never()).getStorageContents();
        assertNull(labels.lastSize(friend));
    }

    @Test
    void changingConsentKeepsTheOriginalExpiryAndItsPlaceInTheQueue() {
        Player friend = nearbyBuilder();
        for (int i = 0; i < 50; i++) labels.refresh();
        when(friend.getInventory()).thenReturn(inventory);
        labels.measure(friend, first, first);
        labels.measure(friend, second, second);
        labels.shareMeasurement(player, "lv", true);
        var text = labels.recallMeasurement(player, "lv");
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text)
                .startsWith("Sharing measurement · 55s left [Refresh] [Stop]"));
        labels.shareMeasurement(player, "lv", false);
        labels.shareMeasurement(player, "lv", true);
        for (int i = 50; i < 600; i++) labels.refresh();
        assertNull(labels.lastSize(player));
        assertNotNull(labels.lastSize(friend));
        assertNull(labels.viewMeasurement(friend, "lv"));
    }

    @Test
    void replayUsesCurrentSuppliesAndModifiersWithoutTakingOverANewCornerOrExtendingTheMinute() {
        loadWorld();
        var plain = PlainTextComponentSerializer.plainText();
        var last = first.clone().add(8, 0, 8);
        labels.measure(player, first, first);
        labels.measure(player, last, last);
        for (int i = 0; i < 50; i++) labels.refresh();
        assertEquals(new BlockMeasurements.Size(9, 1, 9), labels.lastSize(player));
        verify(sender).destroy(player, 13);
        when(sample.getType()).thenReturn(Material.LEAD);
        var preview = labels.recallMeasurement(player, "lv");
        assertEquals("Last measurement · 55s left [Refresh]\nX 9 · Y 1 · Z 9\n81 blocks\nCircle · Rim 24 · Filled 69",
                plain.serialize(preview));
        assertEquals(ClickEvent.runCommand("/lv measure"), preview.children().getFirst().clickEvent());
        verify(player, times(24)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (int i = 50; i < 599; i++) labels.refresh();
        labels.measure(player, second, second);
        verifyCorner(14);
        when(sample.getType()).thenReturn(Material.STONE);
        when(sample.getMaxStackSize()).thenReturn(64);
        when(sample.getAmount()).thenReturn(31, 32);
        components.when(() -> ItemComponents.visibleBlock(sample)).thenReturn(true);
        assertTrue(plain.serialize(labels.recallMeasurement(player, "lv")).endsWith("Have 31 · Fill needs 50 · Border needs 1"));
        assertTrue(plain.serialize(labels.recallMeasurement(player, "lv")).endsWith("Have 32 · Fill needs 49 · Border ready"));
        labels.refresh();
        assertTrue(plain.serialize(labels.recallMeasurement(player, "lv")).startsWith("Mark two corners"));
        assertNull(labels.lastSize(player));
        labels.measure(player, first, first);
        assertTrue(plain.serialize(labels.recallMeasurement(player, "lv")).contains("60 blocks"));
        verify(sender).destroy(player, 14);
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"air", "clear", "death", "forget", "disable", "world", "unloaded", "hidden", "other"})
    void clearedOrInaccessibleSurveysCannotReadAnOffhandOrEmitParticles(String reason) {
        loadWorld();
        labels.measure(player, first, first);
        labels.measure(player, second, second);
        clearInvocations(inventory);
        Player viewer = player;
        switch (reason) {
            case "air" -> {
                when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean())).thenReturn(null);
                tool.onSneak(sneak);
            }
            case "clear" -> labels.clearMeasurement(player);
            case "death" -> {
                var event = mock(PlayerDeathEvent.class);
                when(event.getEntity()).thenReturn(player);
                labels.onDeath(event);
            }
            case "forget" -> labels.forgetViewer(id);
            case "disable" -> labels.disable();
            case "world" -> when(player.getWorld()).thenReturn(otherWorld);
            case "unloaded" -> bukkit.when(() -> Bukkit.getWorld(any(UUID.class))).thenReturn(null);
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "other" -> {
                viewer = mock(Player.class);
                when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
            }
        }
        var text = PlainTextComponentSerializer.plainText().serialize(labels.recallMeasurement(viewer, "lv"));
        assertNull(labels.lastSize(viewer));
        assertTrue(text.startsWith(reason.equals("hidden") ? "Show holograms" : "Mark two corners"), text);
        verify(inventory, never()).getItemInOffHand();
        verify(viewer, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void outlinesReuseChunkVisibilityOnlyForOneDrawAndOneViewer() {
        var base = new Location(world, -14, 64, 2);
        long key = Chunk.getChunkKey(-1, 0);
        when(player.isChunkSent(key)).thenReturn(true, false);
        BlockOutline.draw(player, base, 9, 12, 9);
        verify(world).isChunkLoaded(-1, 0);
        verify(player).isChunkSent(key);
        BlockOutline.draw(player, base, 3, 0, 3);
        verify(player, times(2)).isChunkSent(key);
        verify(player, times(68)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        var guest = mock(Player.class);
        when(guest.isChunkSent(key)).thenReturn(true);
        BlockOutline.draw(guest, base, 3, 0, 3);
        verify(guest).isChunkSent(key);
        verify(guest, times(12)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    @Test
    void nearbyPlanDotsShareOneVisibilityCheckUntilTheNextDrawOrChunk() {
        var base = new Location(world, -14, 64, 2);
        var end = base.clone().add(18, 0, 0);
        long west = Chunk.getChunkKey(-1, 0), east = Chunk.getChunkKey(0, 0);
        when(player.isChunkSent(west)).thenReturn(false, true);
        when(world.isChunkLoaded(0, 0)).thenReturn(false, true);
        BlockLine.preview(player, base, end, false, null);
        verify(world).isChunkLoaded(-1, 0);
        verify(world).isChunkLoaded(0, 0);
        verify(player).isChunkSent(west);
        verify(player, never()).isChunkSent(east);
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(),
                anyDouble(), anyDouble(), anyDouble(), anyDouble(), any(Particle.DustOptions.class));

        BlockLine.preview(player, base, end, true, null);
        verify(player, times(2)).isChunkSent(west);
        verify(player).isChunkSent(east);
        verify(player, times(19)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    @Test
    void aFlatOutlineCrossingZeroKeepsUnloadedAndUnsentChunksDark() {
        when(world.isChunkLoaded(-1, -1)).thenReturn(false);
        when(player.isChunkSent(Chunk.getChunkKey(0, -1))).thenReturn(false);
        BlockOutline.draw(player, new Location(world, -1, 65, -1), 3, 0, 3);
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(8)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertTrue(points.getAllValues().stream().allMatch(p -> p.getZ() >= 0));
        verify(player, never()).isChunkSent(Chunk.getChunkKey(-1, -1));
    }

    @Test
    void glowInkOnTheSecondMarkOutlinesTheInclusiveEdgesOnceForThisBuilder() {
        tool.onSneak(sneak);
        verifyNoInteractions(sample);
        when(sample.getType()).thenReturn(Material.GLOW_INK_SAC);
        when(sample.isEmpty()).thenReturn(false);
        tool.onSneak(sneak);
        for (int i = 0; i < 50; i++) labels.refresh();
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(44)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        assertEquals(44, points.getAllValues().stream().distinct().count());
        assertEquals(8, dust.getAllValues().stream().filter(d -> d.getSize() > 1).count());
        assertTrue(points.getAllValues().contains(new Location(world, -2, 64, 4)));
        assertTrue(points.getAllValues().contains(new Location(world, 3, 67, 8)));
        for (var point : points.getAllValues()) {
            int sides = point.getX() == -2 || point.getX() == 3 ? 1 : 0;
            if (point.getY() == 64 || point.getY() == 67) sides++;
            if (point.getZ() == 4 || point.getZ() == 8) sides++;
            assertTrue(sides >= 2);
        }
        verify(inventory, never()).getStorageContents();
        verify(sample, never()).setAmount(anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void aMapWallPricesTheCurrentPanelsAndCartographyTableZoomWithoutOpeningAMap() {
        loadWorld();
        when(target.getLocation()).thenReturn(first, first.clone().add(-2, -1, 0));
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getType()).thenReturn(Material.ITEM_FRAME);
        assertTrue(BlockMeasurements.planningTool(sample));
        tool.onSneak(sneak);
        tool.onSneak(sneak);
        var plain = PlainTextComponentSerializer.plainText();
        var initial = labels.recallMeasurement(player, "lv");
        assertTrue(plain.serialize(initial).endsWith("Map wall · 3 × 2 · 0/4\n384 × 256 blocks\n6 frames · 6 empty maps"));
        assertTrue(initial.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(
                "?6x =item_frame\n?6x =map").equals(c.clickEvent())));
        when(sample.getType()).thenReturn(Material.GLOW_ITEM_FRAME);
        when(string.getType()).thenReturn(Material.PAPER);
        when(string.getAmount()).thenReturn(2, 64);
        var zoomed = labels.recallMeasurement(player, "lv");
        assertTrue(plain.serialize(zoomed).endsWith("Map wall · 3 × 2 · 2/4\n1536 × 1024 blocks\n6 glow frames · 6 empty maps · 12 paper"));
        assertTrue(zoomed.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(
                "?6x =glow_item_frame\n?6x =map\n?12x =paper").equals(c.clickEvent())));
        assertTrue(plain.serialize(labels.recallMeasurement(player, "lv")).contains("6144 × 4096 blocks"));
        components.when(() -> ItemComponents.hidesName(string)).thenReturn(true);
        assertTrue(plain.serialize(labels.recallMeasurement(player, "lv")).contains("384 × 256 blocks"));
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertFalse(BlockMeasurements.planningTool(sample));
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("Map wall"));
        verify(player, never()).getServer();
        verify(string, never()).setAmount(anyInt());
        verify(sample, never()).setAmount(anyInt());
        assertFalse(sneak.isCancelled());
    }

    @ParameterizedTest
    @CsvSource({"0,0,0,1 × 1,1", "0,4,0,1 × 5,5", "0,0,-3,4 × 1,4", "0,-2,6,7 × 3,21", "4,1,0,5 × 2,10"})
    void mapRowsAndColumnsWorkOnEitherAxis(int x, int y, int z, String dimensions, long panels) {
        when(sample.getType()).thenReturn(Material.ITEM_FRAME);
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var result = BlockMeasurements.measure(first.clone().add(x, y, z), first, player, parts);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(result).contains("Map wall · " + dimensions + " · 0/4"));
        assertEquals(java.util.Map.of(Material.ITEM_FRAME, panels, Material.MAP, panels), parts);
    }

    @Test
    void mapWallsRequireASingleVerticalPlaneAndSkipUncopyableTotals() {
        when(sample.getType()).thenReturn(Material.ITEM_FRAME);
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var plain = PlainTextComponentSerializer.plainText();
        for (int y : List.of(0, 1)) {
            var report = BlockMeasurements.measure(first, first.clone().add(2, y, 2), player, parts);
            assertTrue(plain.serialize(report).endsWith("Map wall · mark one vertical wall"));
            assertTrue(parts.isEmpty());
        }
        verify(player, never()).spawnParticle(eq(Particle.DUST), any(Location.class), anyInt(), any(Particle.DustOptions.class));
        var low = new Location(world, Integer.MIN_VALUE, Integer.MIN_VALUE, 0);
        var high = new Location(world, Integer.MAX_VALUE, Integer.MAX_VALUE, 0);
        var huge = BlockMeasurements.measure(low, high, player, parts);
        assertTrue(plain.serialize(huge).contains("18446744073709551616 frames"));
        assertTrue(parts.isEmpty());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void snowballsSelectOneDomeLayerAndPriceAllLayersWithTheCurrentSample() {
        loadWorld();
        when(world.getMaxHeight()).thenReturn(320);
        var end = first.clone().add(-8, 0, -8);
        when(target.getLocation()).thenReturn(first, end);
        when(sample.getType()).thenReturn(Material.SNOWBALL);
        when(sample.getAmount()).thenReturn(1, 3, 16);
        assertTrue(BlockMeasurements.planningTool(sample));
        tool.onSneak(sneak);
        tool.onSneak(sneak);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(player), eq(13), any(), any(), text.capture(), anyInt(), anyFloat(), anyFloat(), any());
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(text.getValue()).endsWith("Dome · 105 blocks\nLayer 1/5 · Y 67 · 24 blocks"));
        var middle = labels.recallMeasurement(player, "lv");
        assertTrue(plain.serialize(middle).endsWith("Layer 3/5 · Y 69 · 20 blocks"));
        assertTrue(middle.children().stream().anyMatch(c -> ClickEvent.copyToClipboard("?105x =snow_block").equals(c.clickEvent())));
        when(string.getType()).thenReturn(Material.GLASS);
        components.when(() -> ItemComponents.visibleBlock(string)).thenReturn(true);
        var top = labels.recallMeasurement(player, "lv");
        assertTrue(plain.serialize(top).endsWith("Layer 5/5 · Y 71 · 13 blocks"));
        assertTrue(top.children().stream().anyMatch(c -> ClickEvent.copyToClipboard("?105x =glass").equals(c.clickEvent())));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(57)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        assertEquals(57, points.getAllValues().stream().distinct().count());
        assertTrue(points.getAllValues().contains(new Location(world, -1.5, 71.5, 3.5)));
        assertTrue(dust.getAllValues().subList(44, 57).stream().allMatch(d -> d.getColor().equals(Color.LIME)));
        verify(sample, never()).setAmount(anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void domeRejectsBadCornersAndTheHeightLimitBeforeSendingMarkersOrOfferingSupplies() {
        when(world.getMaxHeight()).thenReturn(82);
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var plain = PlainTextComponentSerializer.plainText();
        for (var span : List.of(new BlockMeasurements.Size(3, 2, 3), new BlockMeasurements.Size(2, 1, 7),
                new BlockMeasurements.Size(9, 1, 32), new BlockMeasurements.Size(Long.MAX_VALUE, 1, 9))) {
            assertTrue(plain.serialize(BlockDome.preview(player, first, span, 2, parts)).contains("level floor"));
        }
        var large = new BlockMeasurements.Size(31, 1, 31);
        assertTrue(plain.serialize(BlockDome.preview(player, first, large, 16, parts)).contains("height limit"));
        assertTrue(parts.isEmpty());
        when(world.getMaxHeight()).thenReturn(83);
        when(player.isChunkSent(anyLong())).thenReturn(false);
        var result = plain.serialize(BlockDome.preview(player, first, large, 16, parts));
        assertEquals("Dome · 1233 blocks\nLayer 16/16 · Y 82 · 45 blocks", result);
        assertEquals(1233L, parts.get(Material.SNOW_BLOCK));
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void leadAtTheSecondCornerTracesOnePrivateCircleAboveTheFloor() {
        var end = first.clone().add(-8, 0, -8);
        when(target.getLocation()).thenReturn(first, end);
        tool.onSneak(sneak);
        verifyNoInteractions(sample);
        when(sample.getType()).thenReturn(Material.LEAD);
        tool.onSneak(sneak);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(player), eq(13), any(), any(), text.capture(), anyInt(), anyFloat(), anyFloat(), any());
        assertEquals("X 9 · Y 1 · Z 9\n81 blocks\nCircle · Rim 24 · Filled 69",
                PlainTextComponentSerializer.plainText().serialize(text.getValue()));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(24)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        assertEquals(24, points.getAllValues().stream().distinct().count());
        assertTrue(points.getAllValues().stream().allMatch(p -> p.getY() > 67 && p.getY() < 67.25));
        assertTrue(points.getAllValues().contains(new Location(world, -1.5, 67.15, -.5)));
        assertTrue(dust.getAllValues().stream().allMatch(d -> d.getColor().equals(Color.AQUA)));
        verify(sample, never()).setAmount(anyInt());
        verify(inventory, never()).getStorageContents();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @ParameterizedTest
    @CsvSource({"10,0,0,1", "10,0,0,12", "0,10,-2,0", "0,10,12,0"})
    void wallArchesFaceTheBuilderAndIncludeTheMiddleRow(int dx, int dz, int eyeX, int eyeZ) {
        when(player.getEyeLocation()).thenReturn(new Location(world, eyeX, 67, eyeZ));
        when(sample.getType()).thenReturn(Material.LEAD);
        var end = first.clone().add(dx, 6, dz);
        var text = BlockMeasurements.measure(end, first, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).endsWith("Oval · Rim 24 · Filled 61\nArch · 13 blocks"));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(24)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        int upper = 0;
        for (int i = 0; i < 24; i++) {
            var p = points.getAllValues().get(i);
            if (dx == 0) assertEquals(eyeX < 2 ? 1.85 : 3.15, p.getX(), 1e-10);
            else assertEquals(eyeZ < 7 ? 6.85 : 8.15, p.getZ(), 1e-10);
            boolean arch = p.getY() >= 69.5;
            if (arch) upper++;
            assertEquals(arch ? Color.LIME : Color.AQUA, dust.getAllValues().get(i).getColor());
        }
        assertEquals(13, upper);
    }

    @Test
    void circleCountsIncludeAllBlocksEvenAcrossUnsentOrUnloadedChunks() {
        when(sample.getType()).thenReturn(Material.LEAD);
        when(world.isChunkLoaded(-1, 0)).thenReturn(false);
        when(player.isChunkSent(Chunk.getChunkKey(0, -1))).thenReturn(false);
        var a = new Location(world, -4, 72, -4);
        var b = new Location(world, 3, 72, 3);
        var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(a, b, player));
        assertTrue(text.endsWith("Circle · Rim 20 · Filled 52"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(10)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (var point : points.getAllValues()) {
            assertEquals(point.getX() > 0, point.getZ() > 0);
            assertEquals(71.85, point.getY(), 1e-10);
        }
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void unsuitableCircleBoxesGiveAdviceWithoutTracingAnyBlocks() {
        when(sample.getType()).thenReturn(Material.LEAD);
        for (var end : List.of(first, second, first.clone().add(5, 1, 0), first.clone().add(31, 0, 4),
                new Location(world, Integer.MIN_VALUE, first.getY(), Integer.MAX_VALUE))) {
            var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(first, end, player));
            assertTrue(text.endsWith("Mark a flat wall or floor, 3–31 per side"), text);
        }
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(world);
    }

    @Test
    void redstoneAtTheSecondMarkPlansFromTheFirstSupportAndLeavesBothEndsForDust() {
        var end = first.clone().subtract(31, 0, 0);
        when(target.getLocation()).thenReturn(first, end);
        tool.onSneak(sneak);
        verifyNoInteractions(sample);
        when(sample.getType()).thenReturn(Material.REDSTONE);
        tool.onSneak(sneak);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(player), eq(13), any(), any(), result.capture(), anyInt(), anyFloat(), anyFloat(), any());
        assertEquals("X 32 · Y 1 · Z 1\n32 blocks\n30 dust + 2 repeaters\nOn blocks 16 and 31\n15 in → 15 out · 2 redstone ticks",
                PlainTextComponentSerializer.plainText().serialize(result.getValue()));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(2)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(List.of(new Location(world, -12.5, 67.15, 7.5), new Location(world, -27.5, 67.15, 7.5)),
                points.getAllValues());
        assertEquals(new Location(world, 2, 66, 7), first);
        verify(inventory, never()).getStorageContents();
        verify(sample, never()).setAmount(anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @ParameterizedTest
    @CsvSource({"1,1 dust · 15 in → 15 out", "15,15 dust · 15 in → 1 out", "16,On block 15",
            "17,On block 16", "31,15 in → 1 out · 1 redstone tick", "48,Every 16th except last on 47",
            "49,Every 16th block", "64,15 in → 15 out · 4 redstone ticks"})
    void redstoneDoesNotRequireARepeaterUntilTheSignalWouldRunOut(int length, String detail) {
        when(sample.getType()).thenReturn(Material.REDSTONE);
        var end = first.clone().add(0, 0, length - 1);
        var result = BlockMeasurements.measure(first, end, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(result).contains(detail));
        verify(player, times(length / 16)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    @Test
    void arrowMarksTheSameSlopedRooflineFromEitherDirectionIncludingTies() {
        when(sample.getType()).thenReturn(Material.ARROW);
        var roof = first.clone().add(8, -4, 0);
        var result = BlockMeasurements.measure(first, roof, player);
        assertEquals("X 9 · Y 5 · Z 1\n45 blocks\nLine · 9 blocks · 8.94 m",
                PlainTextComponentSerializer.plainText().serialize(result));
        assertEquals(result, BlockMeasurements.measure(roof, first, player));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(18)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        var positions = points.getAllValues();
        assertEquals(positions.subList(0, 9), positions.subList(9, 18).reversed());
        assertEquals(List.of(62, 63, 63, 64, 64, 65, 65, 66, 66),
                positions.stream().limit(9).map(Location::getBlockY).toList());
        assertTrue(positions.stream().allMatch(point -> Math.abs(point.getZ() - 6.85) < 1e-9));
        verify(inventory, never()).getStorageContents();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void aSpectralArrowCreatesAFaceConnectedBorderAndReversesAcrossCornerTies() {
        when(sample.getType()).thenReturn(Material.SPECTRAL_ARROW);
        var end = first.clone().add(4, 0, -4);
        var result = BlockMeasurements.measure(first, end, player);
        assertEquals("X 5 · Y 1 · Z 5\n25 blocks\nConnected · 9 blocks · 5.66 m",
                PlainTextComponentSerializer.plainText().serialize(result));
        assertEquals(result, BlockMeasurements.measure(end, first, player));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(18)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        var row = points.getAllValues().subList(0, 9);
        assertEquals(row, points.getAllValues().subList(9, 18).reversed());
        assertEquals(9, row.stream().distinct().count());
        for (int i = 1; i < row.size(); i++) assertEquals(1, row.get(i).distanceSquared(row.get(i - 1)), 1e-9);
        assertEquals(6.5, row.getFirst().getX());
        assertEquals(3.5, row.getFirst().getZ());
        assertEquals(2.5, row.getLast().getX());
        assertEquals(7.5, row.getLast().getZ());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void arrowRefreshCanReachTheStartingBlockWithoutRedrawingEveryPosition() {
        loadWorld();
        var end = first.clone().add(19_000_000, 0, -13_000_000);
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        when(sample.getType()).thenReturn(Material.SPECTRAL_ARROW);
        when(player.getEyeLocation()).thenReturn(first);
        var report = labels.recallMeasurement(player, "lv");
        assertTrue(PlainTextComponentSerializer.plainText().serialize(report).endsWith("Marked 1–64 from first"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(64)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d), eq(0d),
                eq(0d), any(Particle.DustOptions.class));
        var last = points.getAllValues().getLast();
        assertEquals(first.getBlockX(), last.getBlockX());
        assertEquals(first.getBlockZ(), last.getBlockZ());
    }

    @ParameterizedTest
    @CsvSource({"ARROW,128,66–129", "SPECTRAL_ARROW,200,138–201"})
    void refreshingAtTheMiddleOfARoofShowsAnUnbrokenSliceOfTheOriginalPath(Material type, int distance, String range) {
        loadWorld();
        var end = first.clone().add(192, 96, -48);
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        when(sample.getType()).thenReturn(type);
        when(player.getEyeLocation()).thenReturn(first.clone().add(96, 48, -24));
        var report = labels.recallMeasurement(player, "lv");
        assertTrue(PlainTextComponentSerializer.plainText().serialize(report).endsWith("Marked " + range + " from first"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(64)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d), eq(0d),
                eq(0d), any(Particle.DustOptions.class));
        Location previous = null;
        for (var point : points.getAllValues()) {
            int x = point.getBlockX() - first.getBlockX();
            int y = point.getBlockY() - first.getBlockY();
            int z = point.getBlockZ() - first.getBlockZ();
            if (type == Material.ARROW) {
                assertEquals(distance, x);
                assertEquals(Math.round(x * .5), y);
                assertEquals(Math.round(x * -.25), z);
            } else {
                assertEquals(distance, x + y - z);
                if (previous != null) assertEquals(1, previous.distanceSquared(point));
            }
            distance--;
            previous = point;
        }
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void connectedLineCountsBothEndsIncludingSingleBlocksAndVeryDistantMarks() {
        when(sample.getType()).thenReturn(Material.SPECTRAL_ARROW);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first, player)).endsWith("Connected · 1 block · 0.00 m"));
        var from = new Location(world, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        var to = new Location(world, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        var text = plain.serialize(BlockMeasurements.measure(from, to, player));
        assertTrue(text.contains("Connected · 12884901886 blocks · "));
        assertTrue(text.endsWith("Last 64 marked"));
        verify(player, times(65)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    @Test
    void anArrowDrawsOnlyTheLast64PositionsAcrossAnEnormousVolume() {
        when(sample.getType()).thenReturn(Material.ARROW);
        var from = new Location(world, Integer.MIN_VALUE, -64, Integer.MAX_VALUE);
        var to = new Location(world, Integer.MAX_VALUE, 319, Integer.MIN_VALUE);
        var result = BlockMeasurements.measure(from, to, player);
        var text = PlainTextComponentSerializer.plainText().serialize(result);
        assertTrue(text.contains("Line · 4294967296 blocks · "));
        assertTrue(text.endsWith("Last 64 marked"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(64)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (int i = 0; i < 64; i++) {
            var point = points.getAllValues().get(i);
            assertEquals(Integer.MAX_VALUE - i + .5, point.getX());
            assertEquals(319.5, point.getY());
            assertEquals(Integer.MIN_VALUE + i + .5, point.getZ());
        }
    }

    @Test
    void bambooChecksAScaffoldWithoutChangingTheSavedCorners() {
        loadWorld();
        labels.measure(player, first, first);
        labels.measure(player, second, second);
        var size = labels.lastSize(player);
        assertNotNull(size);
        var scaffold = mock(Scaffolding.class);
        when(scaffold.getDistance()).thenReturn(4);
        when(scaffold.getMaximumDistance()).thenReturn(7);
        when(target.getType()).thenReturn(Material.SCAFFOLDING);
        when(target.getBlockData()).thenReturn(scaffold);
        when(string.getType()).thenReturn(Material.BAMBOO);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(2, 66, 5), target, BlockFace.NORTH)).thenReturn(null);
        tool.onSneak(sneak);
        tool.onSneak(sneak);
        verify(player).sendActionBar(Component.text("Support distance 4 · 2 more horizontally", NamedTextColor.AQUA));
        verify(scaffold, never()).setDistance(anyInt());
        verify(target, never()).setBlockData(any());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        assertEquals(size, labels.lastSize(player));
    }

    @ParameterizedTest
    @CsvSource({"0,7,6 more horizontally,aqua", "5,7,1 more horizontally,yellow",
            "6,7,Add support to extend,gold", "7,7,Unsupported,red", "2,5,2 more horizontally,aqua"})
    void scaffoldReachUsesTheFirstUnstableDistance(int distance, int limit, String hint, String color) {
        var scaffold = mock(Scaffolding.class);
        when(scaffold.getDistance()).thenReturn(distance);
        when(scaffold.getMaximumDistance()).thenReturn(limit);
        assertEquals(Component.text("Support distance " + distance + " · " + hint, NamedTextColor.NAMES.value(color)),
                ScaffoldWalk.reach(scaffold));
    }

    @Test
    void aWalkwayUsesBothEndsAndPricesSharedTowerTopsOnlyOnce() {
        loadWorld();
        when(world.getMaxHeight()).thenReturn(320);
        when(sample.getType()).thenReturn(Material.SCAFFOLDING);
        when(sample.getAmount()).thenReturn(5);
        when(sample.isEmpty()).thenReturn(false);
        components.when(() -> ItemComponents.visibleBlock(sample)).thenReturn(true);
        var end = first.clone().add(14, 0, 0);
        var text = BlockMeasurements.measure(end, first, player);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("X 15 · Y 1 · Z 1\n15 blocks\n3 towers · 5 high · 27 scaffolding\nFrom west · 1, 8, 15", plain.serialize(text));
        assertEquals(text, BlockMeasurements.measure(first, end, player));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(12)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        var marked = points.getAllValues();
        assertEquals(marked.subList(0, 6), marked.subList(6, 12));
        assertEquals(List.of(2, 2, 9, 9, 16, 16), marked.stream().limit(6).map(Location::getBlockX).toList());
        assertEquals(List.of(67, 71, 67, 71, 67, 71), marked.stream().limit(6).map(Location::getBlockY).toList());
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        var report = labels.recallMeasurement(player, "lv");
        assertEquals(ClickEvent.copyToClipboard("?27x =scaffolding"), report.children().get(2).clickEvent());
        when(sample.getAmount()).thenReturn(2);
        assertEquals(ClickEvent.copyToClipboard("?18x =scaffolding"),
                labels.recallMeasurement(player, "lv").children().get(2).clickEvent());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(sample, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"4,5,1,10", "1,5,4,10", "6,8,1,20", "1,23,23,84"})
    void markOnlyRequiredObsidianAcrossBothPortalOrientations(int x, int y, int z, int cost) {
        when(sample.getType()).thenReturn(Material.FLINT_AND_STEEL);
        components.when(ItemComponents::portalSupply).thenReturn(Material.OBSIDIAN);
        assertTrue(BlockMeasurements.planningTool(sample));
        var obsidian = mock(ItemStack.class);
        var hidden = mock(ItemStack.class);
        when(obsidian.getType()).thenReturn(Material.OBSIDIAN);
        when(hidden.getType()).thenReturn(Material.OBSIDIAN);
        when(obsidian.getAmount()).thenReturn(4);
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{obsidian, hidden, null, string, obsidian});
        var end = first.clone().add(x - 1, y - 1, z - 1);
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var text = BlockMeasurements.measure(end, first, player, parts);
        int width = Math.max(x, z);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).endsWith(
                "Portal opening · " + (width - 2) + " × " + (y - 2) + "\n"
                        + cost + " obsidian · " + (cost + 4) + " with corners\nHave 8 · Need " + (cost - 8)));
        assertEquals(ClickEvent.copyToClipboard("?" + cost + "x =obsidian"), RequestPlan.copyList(parts).clickEvent());
        var locations = ArgumentCaptor.forClass(Location.class);
        verify(player, times(cost)).spawnParticle(eq(Particle.DUST), locations.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        var points = locations.getAllValues();
        assertEquals(cost, points.stream().distinct().count());
        for (var point : points) {
            int column = x > 1 ? point.getBlockX() - first.getBlockX() : point.getBlockZ() - first.getBlockZ();
            int row = point.getBlockY() - first.getBlockY();
            assertTrue(column >= 0 && column < width && row >= 0 && row < y);
            assertNotEquals(column == 0 || column == width - 1, row == 0 || row == y - 1);
        }
        assertEquals(text, BlockMeasurements.measure(first, end, player));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(hidden, never()).getAmount();
        verify(sample, never()).setAmount(anyInt());
    }

    @ParameterizedTest
    @CsvSource({"1,5,1", "4,5,2", "4,1,5", "4,4,1", "3,5,1", "1,24,23", "24,23,1", "60000000,5,1"})
    void invalidPortalOutlinesGiveSizeGuidanceWithoutReadingInventoryOrDrawing(int x, int y, int z) {
        when(sample.getType()).thenReturn(Material.FLINT_AND_STEEL);
        var end = first.clone().add(x - 1, y - 1, z - 1);
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var text = BlockMeasurements.measure(first, end, player, parts);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).contains("4–23 wide · 5–23 tall"));
        assertTrue(parts.isEmpty());
        verify(inventory, never()).getStorageContents();
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void portalPricingFollowsTheCurrentTagAndNeverCopiesAnUnavailableMaterial() {
        when(sample.getType()).thenReturn(Material.FLINT_AND_STEEL);
        components.when(ItemComponents::portalSupply).thenReturn(null, Material.CRYING_OBSIDIAN);
        var end = first.clone().add(3, 4, 0);
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var plain = PlainTextComponentSerializer.plainText();
        var empty = BlockMeasurements.measure(first, end, player, parts);
        assertTrue(plain.serialize(empty).contains("No frame item"));
        assertTrue(parts.isEmpty());
        verify(inventory, never()).getStorageContents();
        var stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(Material.CRYING_OBSIDIAN);
        when(stack.getAmount()).thenReturn(10);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stack});
        var custom = BlockMeasurements.measure(first, end, player, parts);
        assertTrue(plain.serialize(custom).endsWith("10 crying obsidian · 14 with corners\nHave 10 · Ready"));
        assertEquals(ClickEvent.copyToClipboard("?10x =crying_obsidian"), RequestPlan.copyList(parts).clickEvent());
    }

    @Test
    void scaffoldMarkersRespectTheBuildCeilingAndHiddenTools() {
        when(world.getMaxHeight()).thenReturn(70);
        when(sample.getType()).thenReturn(Material.SCAFFOLDING);
        when(sample.getAmount()).thenReturn(4);
        when(sample.isEmpty()).thenReturn(false);
        components.when(() -> ItemComponents.visibleBlock(sample)).thenReturn(true);
        var plain = PlainTextComponentSerializer.plainText();
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var end = first.clone().add(0, 0, 13);
        assertTrue(plain.serialize(BlockMeasurements.measure(first, end, player, parts)).contains("height limit"));
        components.when(() -> ItemComponents.visibleBlock(sample)).thenReturn(false);
        assertEquals("X 1 · Y 1 · Z 14\n14 blocks", plain.serialize(BlockMeasurements.measure(first, end, player, parts)));
        assertTrue(parts.isEmpty());
        verify(player, never()).spawnParticle(eq(Particle.DUST), any(Location.class), anyInt(), anyDouble(),
                anyDouble(), anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void longScaffoldWalksFollowTheViewerAndPriceTowersOutsideSentChunks() {
        when(world.getMaxHeight()).thenReturn(320);
        when(sample.getType()).thenReturn(Material.SCAFFOLDING);
        when(sample.getAmount()).thenReturn(2);
        components.when(() -> ItemComponents.visibleBlock(sample)).thenReturn(true);
        var end = first.clone().add(0, 0, 1300);
        var parts = new java.util.LinkedHashMap<Material, Long>();
        var text = BlockMeasurements.measure(first, end, player, parts);
        assertEquals(1402L, parts.get(Material.SCAFFOLDING));
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).contains("Refresh near each section"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(64)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(first.getBlockZ(), points.getAllValues().getFirst().getBlockZ());
        clearInvocations(player);
        when(player.getEyeLocation()).thenReturn(end);
        when(player.isChunkSent(anyLong())).thenReturn(false);
        parts.clear();
        assertEquals(text, BlockMeasurements.measure(end, first, player, parts));
        assertEquals(1402L, parts.get(Material.SCAFFOLDING));
        when(player.isChunkSent(anyLong())).thenReturn(true);
        BlockMeasurements.measure(end, first, player);
        verify(player, times(64)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(end.getBlockZ(), points.getValue().getBlockZ());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void scaffoldSamplesStillPriceWallsAndBoxes() {
        when(sample.getType()).thenReturn(Material.SCAFFOLDING);
        when(sample.getAmount()).thenReturn(5);
        when(sample.getMaxStackSize()).thenReturn(64);
        components.when(() -> ItemComponents.visibleBlock(sample)).thenReturn(true);
        var plain = PlainTextComponentSerializer.plainText();
        String wall = plain.serialize(BlockMeasurements.measure(first, first.clone().add(4, 2, 0), player));
        assertTrue(wall.contains("Border 12"), wall);
        String box = plain.serialize(BlockMeasurements.measure(first, second, player));
        assertTrue(box.contains("Shell 54"), box);
    }

    @Test
    void sticksSpaceTheSamePostsFromEitherEndWithoutRoundingDrift() {
        when(sample.getType()).thenReturn(Material.STICK);
        when(sample.getAmount()).thenReturn(5);
        var far = first.clone().add(17, 0, 0);
        var plain = PlainTextComponentSerializer.plainText();
        var reading = BlockMeasurements.measure(first, far, player);
        assertEquals("X 18 · Y 1 · Z 1\n18 blocks\n5 posts · 3–4 blocks between\nFrom west · 1, 5, 10, 14, 18", plain.serialize(reading));
        assertEquals(reading, BlockMeasurements.measure(far, first, player));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(10)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        var positions = points.getAllValues();
        assertEquals(positions.subList(0, 5), positions.subList(5, 10));
        assertEquals(List.of(2, 6, 11, 15, 19), positions.stream().limit(5).map(Location::getBlockX).toList());
        assertTrue(positions.stream().allMatch(point -> Math.abs(point.getZ() - 6.85) < 1e-9));
        assertEquals(new Location(world, 2, 66, 7), first);
        verify(inventory, never()).getStorageContents();
        verify(sample, never()).setAmount(anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void verticalPostsCanBeReadFromTheSideAndRedrawnWithADifferentCount() {
        when(sample.getType()).thenReturn(Material.STICK);
        when(sample.getAmount()).thenReturn(3, 5);
        when(player.getEyeLocation()).thenReturn(new Location(world, 10, 66, 7));
        var top = first.clone().add(0, 8, 0);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(top, first, player))
                .endsWith("3 posts · 3 blocks between\nFrom bottom · 1, 5, 9"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, top, player))
                .endsWith("5 posts · 1 block between\nFrom bottom · 1, 3, 5, 7, 9"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(8)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(List.of(66, 70, 74, 66, 68, 70, 72, 74),
                points.getAllValues().stream().map(Location::getBlockY).toList());
        assertTrue(points.getAllValues().stream().allMatch(point -> Math.abs(point.getX() - 3.15) < 1e-9));
    }

    @Test
    void ceilingPositionsStayOutsideTheBlocksAndRespectThePlayersSentChunks() {
        when(sample.getType()).thenReturn(Material.STICK);
        when(sample.getAmount()).thenReturn(64);
        when(player.getEyeLocation()).thenReturn(new Location(world, 2, 62, 1));
        when(player.isChunkSent(Chunk.getChunkKey(0, 1))).thenReturn(false);
        when(world.isChunkLoaded(0, 2)).thenReturn(false);
        var row = BlockMeasurements.measure(first, first.clone().add(0, 0, 63), player);
        assertEquals("X 1 · Y 1 · Z 64\n64 blocks\n64 posts · 0 blocks between",
                PlainTextComponentSerializer.plainText().serialize(row));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(32)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (Location point : points.getAllValues()) {
            assertTrue(point.getBlockZ() < 16 || point.getBlockZ() >= 48);
            assertEquals(65.85, point.getY(), 1e-9);
        }
    }

    @Test
    void stickSpacingNeedsAValidLineAndRoomForEveryPost() {
        when(sample.getType()).thenReturn(Material.STICK);
        when(sample.getAmount()).thenReturn(5, 5, 1, 65);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, second, player)).contains("straight row"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(0, 0, 3), player)).contains("at least 5 blocks"));
        for (int i = 0; i < 2; i++) {
            assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(0, 0, 99), player)).contains("2–64 sticks"));
        }
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @ParameterizedTest
    @CsvSource({"OAK_STAIRS,oak_planks", "BAMBOO_STAIRS,bamboo_planks", "BAMBOO_MOSAIC_STAIRS,bamboo_mosaic",
            "DEEPSLATE_TILE_STAIRS,deepslate_tiles", "PURPUR_STAIRS,purpur_block", "QUARTZ_STAIRS,quartz_block",
            "SMOOTH_QUARTZ_STAIRS,smooth_quartz", "WAXED_WEATHERED_CUT_COPPER_STAIRS,waxed_weathered_cut_copper",
            "BRICK_STAIRS,bricks", "CINNABAR_BRICK_STAIRS,cinnabar_bricks", "RED_WOOL_STAIRS,red_wool"})
    void aStairSampleIncludesTheMatchingLandingInEitherDirection(Material stairs, String block) {
        loadWorld();
        when(sample.getType()).thenReturn(Material.LEATHER_BOOTS);
        when(string.getType()).thenReturn(stairs);
        var high = first.clone().add(4, 5, -3);
        for (var start : List.of(first, high)) {
            var end = start == first ? high : first;
            labels.measure(player, start, start);
            labels.measure(player, end, end);
            var report = labels.recallMeasurement(player, "lv");
            var list = "?5x =" + ItemIds.id(stairs) + "\n?1x =" + block;
            assertTrue(report.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(list).equals(c.clickEvent())));
        }
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void straightRunsIncludeAllLevelBlocksAndSkipZeroQuantitiesAndHiddenSamples() {
        loadWorld();
        when(sample.getType()).thenReturn(Material.LEATHER_BOOTS);
        when(string.getType()).thenReturn(Material.BRICK_STAIRS);
        var high = first.clone().add(4, 3, 0);
        labels.measure(player, first, first);
        labels.measure(player, high, high);
        var report = labels.recallMeasurement(player, "lv");
        assertTrue(report.children().stream().anyMatch(c -> ClickEvent.copyToClipboard("?3x =brick_stairs").equals(c.clickEvent())));
        var farther = high.clone().add(70, 0, 0);
        labels.measure(player, first, first);
        labels.measure(player, farther, farther);
        var longer = labels.recallMeasurement(player, "lv");
        assertTrue(longer.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(
                "?3x =brick_stairs\n?70x =bricks").equals(c.clickEvent())));
        components.when(() -> ItemComponents.hidesName(string)).thenReturn(true);
        var plain = PlainTextComponentSerializer.plainText();
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("[Copy list]"));
        components.when(() -> ItemComponents.hidesName(string)).thenReturn(false);
        when(string.getType()).thenReturn(Material.BRICK_SLAB);
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("[Copy list]"));
    }

    @Test
    void stairsKeepExistingFloorBlocksAtBothEndsAndDistributeFullBlocksBetweenSteps() {
        when(sample.getType()).thenReturn(Material.LEATHER_BOOTS);
        var higher = first.clone().add(-7, 3, 0);
        var text = BlockMeasurements.measure(first, higher, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).endsWith("Add 3 stairs · 3 blocks\nFace 3 west"));
        assertEquals(text, BlockMeasurements.measure(higher, first, player));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(12)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        var path = points.getAllValues();
        assertEquals(path.subList(0, 6), path.subList(6, 12));
        for (int i = 0; i < 6; i++) {
            assertEquals(1.5 - i, path.get(i).getX());
            assertEquals(7.5, path.get(i).getZ());
            assertEquals(68.12 + i / 2, path.get(i).getY(), 1e-9);
            assertEquals(i % 2 == 0 ? Color.ORANGE : Color.AQUA, dust.getAllValues().get(i).getColor());
        }
        verify(inventory, never()).getStorageContents();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void reversingAnLShapedStaircaseUsesTheOtherLandingAndReordersTheFlights() {
        when(sample.getType()).thenReturn(Material.LEATHER_BOOTS);
        var high = first.clone().add(4, 5, -3);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, high, player))
                .endsWith("Add 5 stairs · 1 block\nFace 3 east · 2 north"));
        assertTrue(plain.serialize(BlockMeasurements.measure(high, first, player))
                .endsWith("Add 5 stairs · 1 block\nFace 2 north · 3 east"));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(12)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        assertEquals(new Location(world, 6.5, 70.12, 7.5), points.getAllValues().get(3));
        assertEquals(new Location(world, 2.5, 69.12, 4.5), points.getAllValues().get(8));
        for (int i = 0; i < 12; i++) {
            assertEquals(i == 3 || i == 8 ? Color.LIME : Color.ORANGE, dust.getAllValues().get(i).getColor());
        }
    }

    @Test
    void impossibleStairsExplainTheMissingRunBeforeDrawingAnything() {
        when(sample.getType()).thenReturn(Material.LEATHER_BOOTS);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(3, 0, 0), player))
                .contains("different heights"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(0, 3, 0), player))
                .contains("4 more horizontal blocks"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(2, 3, 2), player))
                .contains("1 more horizontal block"));
        verify(player, never()).isChunkSent(anyLong());
    }

    @Test
    void aSingleStairAfterATurnSkipsUnloadedAndUnsentChunks() {
        when(sample.getType()).thenReturn(Material.LEATHER_BOOTS);
        var low = new Location(world, 15, 64, 15);
        var high = low.clone().add(1, 1, 2);
        when(world.isChunkLoaded(1, 0)).thenReturn(false);
        when(player.isChunkSent(Chunk.getChunkKey(1, 1))).thenReturn(false);
        var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(low, high, player));
        assertTrue(text.endsWith("Add 1 stair · 1 block\nFace 1 south"));
        verify(player, never()).isChunkSent(Chunk.getChunkKey(1, 0));
        verify(player).isChunkSent(Chunk.getChunkKey(1, 1));
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void longStairsFollowTheViewerAndKeepFullCountsAcrossWorldBorders() {
        when(sample.getType()).thenReturn(Material.LEATHER_BOOTS);
        var low = new Location(world, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        var high = new Location(world, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        when(player.getEyeLocation()).thenReturn(high);
        var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(low, high, player));
        assertTrue(text.endsWith("Add 4294967295 stairs · 4294967294 blocks\nFace 2147483648 east · 2147483647 south"), text);
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(64)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (var p : points.getAllValues()) {
            assertEquals(high.getBlockX(), p.getBlockX());
            assertTrue(Math.abs(p.getY() - high.getY()) < 65);
            assertTrue(high.getZ() - p.getZ() < 65);
        }
    }

    @Test
    void aRailPlanIncludesBothStationsAndRisesFromTheLowerSupport() {
        when(sample.getType()).thenReturn(Material.MINECART);
        assertTrue(BlockMeasurements.planningTool(sample));
        var high = first.clone().add(4, 5, -3);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, high, player))
                .endsWith("Track · 8 rails · 5 slopes\nUphill · 3 east · 2 north"));
        assertTrue(plain.serialize(BlockMeasurements.measure(high, first, player))
                .endsWith("Track · 8 rails · 5 slopes\nUphill · 2 north · 3 east"));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(16)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        var path = points.getAllValues();
        assertEquals(new Location(world, 2.5, 67.12, 7.5), path.getFirst());
        assertEquals(new Location(world, 3.5, 67.62, 7.5), path.get(1));
        assertEquals(new Location(world, 6.5, 70.12, 7.5), path.get(4));
        assertEquals(new Location(world, 2.5, 69.12, 4.5), path.get(11));
        assertEquals(new Location(world, 6.5, 72.12, 4.5), path.getLast());
        for (int i = 0; i < 16; i++) {
            Color expected = switch (i) {
                case 0, 7, 8, 15 -> Color.AQUA;
                case 4, 11 -> Color.LIME;
                default -> Color.ORANGE;
            };
            assertEquals(expected, dust.getAllValues().get(i).getColor());
        }
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(inventory, never()).getStorageContents();
    }

    @ParameterizedTest
    @CsvSource({"1,0,2", "0,-1,2", "-1,1,3", "-7,-4,12"})
    void levelRailPlansWorkEvenWithNoSpaceBetweenStations(int x, int z, int count) {
        when(sample.getType()).thenReturn(Material.MINECART);
        var text = BlockMeasurements.measure(first, first.clone().add(x, 0, z), player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).endsWith("Track · " + count + " rails · Level"));
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(count)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        var colors = dust.getAllValues().stream().map(Particle.DustOptions::getColor).toList();
        assertTrue(colors.stream().noneMatch(Color.ORANGE::equals));
        assertEquals(x != 0 && z != 0 ? 1 : 0, colors.stream().filter(Color.LIME::equals).count());
    }

    @Test
    void aRailSlopeNeedsSpaceForBothFlatStationsAndAnyCurve() {
        when(sample.getType()).thenReturn(Material.MINECART);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first, player)).contains("two different supports"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(0, 2, 0), player))
                .endsWith("Track · allow 3 more horizontal blocks"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(1, 1, 1), player))
                .endsWith("Track · allow 1 more horizontal block"));
        verify(player, never()).isChunkSent(anyLong());
    }

    @Test
    void shortTracksStairsAndWiresFitWithoutProjectingTheViewersPosition() {
        when(sample.getType()).thenReturn(Material.MINECART, Material.LEATHER_BOOTS, Material.REDSTONE);
        BlockMeasurements.measure(first, second, player);
        BlockMeasurements.measure(second, first, player);
        BlockMeasurements.measure(first, first.clone().add(64, 0, 64), player);
        verify(player, never()).getEyeLocation();
    }

    @Test
    void longTracksCapThePreviewAndIncludeTheLastStationWhenNearby() {
        when(sample.getType()).thenReturn(Material.MINECART);
        var low = new Location(world, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        var high = new Location(world, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        when(player.getEyeLocation()).thenReturn(high);
        var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(low, high, player));
        assertTrue(text.endsWith("Track · 8589934591 rails · 4294967295 slopes\nUphill · 2147483648 east · 2147483647 south"), text);
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(64)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(high.clone().add(.5, 1.12, .5), points.getAllValues().getLast());
    }

    @Test
    void suppliesRefreshRechecksSharingAndUsesOnlyTheGuestsCurrentPlan() {
        var guest = nearbyBuilder();
        var tools = mock(PlayerInventory.class);
        when(guest.getInventory()).thenReturn(tools);
        when(tools.getItemInOffHand()).thenReturn(sample);
        when(sample.getType()).thenReturn(Material.FURNACE_MINECART);
        var plan = mock(RequestPlan.class);
        when(plan.packed()).thenReturn(true);
        when(plan.supplies(eq(tools), eq("lv"), anyMap())).thenReturn(Component.text("Private shortages"));
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(labels.measurementSupplies(guest, "lv", true, plan)).contains("Aim at"));
        verify(guest, never()).getInventory();
        labels.shareMeasurement(player, "lv", true);
        assertTrue(labels.viewMeasurement(guest, "lv").children().stream()
                .anyMatch(c -> ClickEvent.runCommand("/lv measure view list").equals(c.clickEvent())));
        var report = labels.measurementSupplies(guest, "lv", true, plan);
        assertTrue(plain.serialize(report).endsWith("Private shortages"));
        assertEquals(ClickEvent.runCommand("/lv measure view packed"), report.children().getFirst().clickEvent());
        verify(plan).supplies(tools, "lv", java.util.Map.of(Material.POWERED_RAIL, 7L, Material.RAIL, 1L,
                Material.REDSTONE_BLOCK, 2L));
        when(sample.getType()).thenReturn(Material.MINECART);
        labels.measurementSupplies(guest, "lv", true, plan);
        verify(plan).supplies(tools, "lv", java.util.Map.of(Material.RAIL, 8L));
        labels.shareMeasurement(player, "lv", false);
        clearInvocations(guest);
        assertTrue(plain.serialize(labels.measurementSupplies(guest, "lv", true, plan)).contains("Aim at"));
        verify(guest, never()).getInventory();
        verify(player, never()).getInventory();
    }

    @Test
    void listsSkipUnpricedAndExpiredSelectionsAndRespectActivityVisibility() {
        nearbyBuilder();
        var plan = new RequestPlan(false, true);
        var plain = PlainTextComponentSerializer.plainText();
        var report = labels.measurementSupplies(player, "lv", false, plan);
        assertEquals(ClickEvent.runCommand("/lv measure list"), report.children().getFirst().clickEvent());
        assertTrue(plain.serialize(report).contains("Choose a plan"));
        verify(inventory, never()).getStorageContents();
        clearInvocations(player);
        HologramGroup.ACTIVITY.setHidden(player, true);
        assertTrue(plain.serialize(labels.measurementSupplies(player, "lv", false, plan)).contains("Show holograms"));
        HologramGroup.ACTIVITY.setHidden(player, false);
        labels.clearMeasurement(player);
        assertTrue(plain.serialize(labels.measurementSupplies(player, "lv", false, plan)).contains("Mark two corners"));
        verify(player, never()).getInventory();
    }

    @Test
    void copyingASharedRouteReadsOnlyTheGuestsOffhandAndDoesNotChangeTheSurvey() {
        var friend = nearbyBuilder();
        when(friend.getInventory()).thenReturn(inventory);
        when(sample.getType()).thenReturn(Material.FURNACE_MINECART);
        assertNull(labels.viewMeasurement(friend, "lv"));
        labels.shareMeasurement(player, "lv", true);
        var report = labels.viewMeasurement(friend, "lv");
        var copy = report.children().get(2).clickEvent();
        assertEquals(ClickEvent.copyToClipboard("?7x =powered_rail\n?1x =rail\n?2x =redstone_block"), copy);
        var list = ShelfSearch.list(null, ((ClickEvent.Payload.Text) copy.payload()).value());
        var powered = mock(ItemStack.class);
        when(powered.getType()).thenReturn(Material.POWERED_RAIL);
        when(powered.getAmount()).thenReturn(7);
        assertArrayEquals(new long[]{7, 0, 0}, list.packed(List.of(powered)));
        assertEquals(ClickEvent.runCommand("/lv measure view"), report.children().getFirst().clickEvent());
        when(sample.getType()).thenReturn(Material.MINECART);
        assertEquals(ClickEvent.copyToClipboard("?8x =rail"), labels.viewMeasurement(friend, "lv").children().get(2).clickEvent());
        labels.shareMeasurement(player, "lv", false);
        assertNull(labels.viewMeasurement(friend, "lv"));
        verify(player, never()).getInventory();
        verify(inventory, never()).getStorageContents();
    }

    @ParameterizedTest
    @CsvSource({"LEAD,8,0,8,24", "LEAD,0,8,-8,24", "LEAD,-8,-8,0,24", "ARROW,0,0,0,1", "ARROW,-4,3,4,5",
            "SPECTRAL_ARROW,-4,3,4,12", "ARROW,0,0,150,151", "SPECTRAL_ARROW,20,60,80,161",
            "STICK,0,40,0,7", "STICK,0,0,-12,7", "STICK,120,0,0,7"})
    void aVisibleBlockPricesTheWholeShapeInChat(Material tool, int x, int y, int z, int quantity) {
        loadWorld();
        when(sample.getType()).thenReturn(tool);
        when(sample.getAmount()).thenReturn(7);
        var end = first.clone().add(x, y, z);
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        verify(inventory, never()).getItemInMainHand();
        var plain = PlainTextComponentSerializer.plainText();
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("[Supplies]"));
        when(string.getType()).thenReturn(Material.GLASS);
        components.when(() -> ItemComponents.visibleBlock(string)).thenReturn(true);
        var result = labels.recallMeasurement(player, "lv");
        assertTrue(result.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(
                "?" + quantity + "x =glass").equals(c.clickEvent())));
        assertTrue(plain.serialize(result).contains("[Supplies]"));
        when(string.getType()).thenReturn(Material.OAK_LOG);
        var update = labels.recallMeasurement(player, "lv");
        assertTrue(update.children().stream().anyMatch(c -> ClickEvent.copyToClipboard(
                "?" + quantity + "x =oak_log").equals(c.clickEvent())));
        components.when(() -> ItemComponents.visibleBlock(string)).thenReturn(false);
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("[Supplies]"));
        verify(inventory, never()).getStorageContents();
    }

    @ParameterizedTest
    @CsvSource({"LEAD,0,0,0", "LEAD,8,8,8", "STICK,8,1,0", "STICK,1,0,0"})
    void invalidShapesSkipTheSampleAndSupplies(Material tool, int x, int y, int z) {
        loadWorld();
        when(sample.getType()).thenReturn(tool);
        when(sample.getAmount()).thenReturn(4);
        var end = first.clone().add(x, y, z);
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        var result = labels.measurementSupplies(player, "lv", false, new RequestPlan(true, true));
        assertFalse(PlainTextComponentSerializer.plainText().serialize(result).contains("[Copy list]"));
        verify(inventory, never()).getItemInMainHand();
        verify(inventory, never()).getStorageContents();
    }

    @ParameterizedTest
    @CsvSource({"REDSTONE,14,0,0,?15x =redstone", "REDSTONE,0,0,-31,?30x =redstone|?2x =repeater",
            "REDSTONE,1,0,1,?3x =redstone", "REDSTONE,15,0,15,?29x =redstone|?2x =repeater",
            "REDSTONE,0,0,200,?189x =redstone|?12x =repeater",
            "MINECART,4,5,3,?8x =rail", "MINECART,1,0,0,?2x =rail",
            "FURNACE_MINECART,-16,0,0,?17x =powered_rail|?1x =redstone_block",
            "FURNACE_MINECART,0,5,17,?18x =powered_rail|?2x =redstone_block",
            "FURNACE_MINECART,18,3,17,?35x =powered_rail|?1x =rail|?3x =redstone_block"})
    void chatOffersTheFullRouteEvenBeyondTheParticleLimit(Material tool, int dx, int dy, int dz, String list) {
        loadWorld();
        var end = first.clone().add(dx, dy, dz);
        when(sample.getType()).thenReturn(tool);
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        var text = labels.recallMeasurement(player, "lv");
        var actions = text.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        var expected = new java.util.ArrayList<>(List.of(ClickEvent.runCommand("/lv measure"),
                ClickEvent.copyToClipboard(list.replace('|', '\n')), ClickEvent.runCommand("/lv measure list")));
        if (tool == Material.REDSTONE) expected.add(ClickEvent.runCommand("/lv measure reverse"));
        assertEquals(expected, actions);
        var display = BlockMeasurements.measure(first, end, player);
        assertFalse(PlainTextComponentSerializer.plainText().serialize(display).contains("[Copy list]"));
        verify(inventory, never()).getStorageContents();
    }

    @ParameterizedTest
    @CsvSource({"REDSTONE,1,1,1", "REDSTONE,0,1,0", "MINECART,0,0,0", "FURNACE_MINECART,1,2,1",
            "FURNACE_MINECART,1000000000,0,0", "LEATHER_BOOTS,4,5,3"})
    void chatOmitsListsForInvalidUnrepresentableAndUnspecifiedMaterials(Material tool, int dx, int dy, int dz) {
        loadWorld();
        var end = first.clone().add(dx, dy, dz);
        when(sample.getType()).thenReturn(tool);
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        var text = PlainTextComponentSerializer.plainText().serialize(labels.recallMeasurement(player, "lv"));
        assertFalse(text.contains("[Copy list]") || text.contains("[Supplies]"));
        labels.measurementSupplies(player, "lv", false, new RequestPlan(true, true));
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void aFurnaceMinecartSplitsThePowerPlanAtTheOrdinaryRail() {
        when(sample.getType()).thenReturn(Material.FURNACE_MINECART);
        assertTrue(BlockMeasurements.planningTool(sample));
        var high = first.clone().add(4, 5, -3);
        var plan = BlockMeasurements.measure(first, high, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(plan)
                .endsWith("7 powered rails · 1 ordinary curve\n2 direct inputs"));
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(8)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        assertEquals(List.of(Color.AQUA, Color.ORANGE, Color.RED, Color.ORANGE, Color.LIME, Color.ORANGE,
                Color.RED, Color.AQUA), dust.getAllValues().stream().map(Particle.DustOptions::getColor).toList());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @ParameterizedTest
    @CsvSource({"2,1", "16,1", "17,1", "18,2", "34,2", "35,3", "51,3", "52,4"})
    void powerMarkersReachAllRailsWithinEightConnections(int rails, int count) {
        when(sample.getType()).thenReturn(Material.FURNACE_MINECART);
        var plan = BlockMeasurements.measure(first, first.clone().add(0, 0, 1 - rails), player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(plan)
                .endsWith(rails + " powered rails\n" + count + (count == 1 ? " direct input" : " direct inputs")));
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(rails)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), dust.capture());
        var colors = dust.getAllValues().stream().map(Particle.DustOptions::getColor).toList();
        assertEquals(count, colors.stream().filter(Color.RED::equals).count());
        for (int i = 0; i < rails; i++) {
            assertTrue(colors.subList(Math.max(0, i - 8), Math.min(rails, i + 9)).contains(Color.RED));
        }
    }

    @Test
    void powerMarkersUseGlobalIndicesWhenRefreshingNearTheFarEnd() {
        when(sample.getType()).thenReturn(Material.FURNACE_MINECART);
        var high = first.clone().add(0, 1, 169);
        when(player.getEyeLocation()).thenReturn(high);
        var plan = BlockMeasurements.measure(first, high, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(plan).endsWith("170 powered rails\n10 direct inputs"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(4)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), argThat((Particle.DustOptions dust) -> dust.getColor().equals(Color.RED)));
        assertEquals(List.of(110, 127, 144, 161),
                points.getAllValues().stream().map(p -> p.getBlockZ() - first.getBlockZ()).toList());
    }

    private void torch(Material type, int light) {
        var data = mock(org.bukkit.block.data.BlockData.class);
        when(data.getLightEmission()).thenReturn(light);
        bukkit.when(() -> Bukkit.createBlockData(type)).thenReturn(data);
        when(sample.getType()).thenReturn(type);
        when(sample.isEmpty()).thenReturn(false);
    }

    @ParameterizedTest
    @CsvSource({"TORCH,14,27", "SOUL_TORCH,10,19", "COPPER_TORCH,14,27"})
    void oneTorchCoversExactlyOneOpenStripInEitherDirection(Material type, int light, int length) {
        torch(type, light);
        var end = first.clone().add(0, 0, length - 1);
        var plan = BlockMeasurements.measure(first, end, player);
        assertEquals(plan, BlockMeasurements.measure(end, first, player));
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(plan).contains("1 torch · Min block light 1"));
        assertTrue(plain.serialize(plan).endsWith("First · 1 from west · " + light + " from north"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(2)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(points.getAllValues().getFirst(), points.getValue());
        assertEquals(first.clone().add(.5, 1.12, light - .5), points.getValue());
        assertTrue(plain.serialize(BlockMeasurements.measure(first, end.add(0, 0, 1), player)).contains("2 torches"));
        verify(inventory, never()).getStorageContents();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(sample, never()).setAmount(anyInt());
    }

    @Test
    void changingTorchesRepricesTheSameFloorAndCopiesTheSelectedMaterial() {
        loadWorld();
        var corner = first.clone().add(12, 0, 12);
        labels.measure(player, first, first);
        labels.measure(player, corner, corner);
        torch(Material.TORCH, 14);
        var report = labels.recallMeasurement(player, "lv");
        assertEquals(ClickEvent.copyToClipboard("?1x =torch"), report.children().get(2).clickEvent());
        torch(Material.SOUL_TORCH, 10);
        assertEquals(ClickEvent.copyToClipboard("?2x =soul_torch"),
                labels.recallMeasurement(player, "lv").children().get(2).clickEvent());
        torch(Material.COPPER_TORCH, 14);
        assertEquals(ClickEvent.copyToClipboard("?1x =copper_torch"),
                labels.recallMeasurement(player, "lv").children().get(2).clickEvent());
    }

    @Test
    void aNarrowFloorCanMarkMoreThanEightTorchesWithinTheParticleBudget() {
        torch(Material.SOUL_TORCH, 10);
        var end = first.clone().add(44, 0, 14);
        var plan = BlockMeasurements.measure(first, end, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(plan).contains("9 torches"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(9)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(List.of(4, 9, 14, 19, 24, 29, 34, 39, 44),
                points.getAllValues().stream().map(Location::getBlockX).toList());
        assertTrue(points.getAllValues().stream().allMatch(point -> point.getBlockZ() == 14));
    }

    @Test
    void worldWideLightingUsesExactCountsAndRefreshesOnlyNearbyPositions() {
        torch(Material.TORCH, 14);
        long expected = Math.ceilDiv(1L << 32, 13) * Math.ceilDiv(1L << 32, 15);
        verifyNearbyGrid(expected + " torches", 113);
    }

    @Test
    void slopingFloorsAndConcealedTorchesGiveNoMarkersOrParts() {
        torch(Material.TORCH, 14);
        var parts = new java.util.HashMap<Material, Long>();
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, second, player, parts)).contains("level floor"));
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertEquals("X 1 · Y 1 · Z 1\n1 block", plain.serialize(BlockMeasurements.measure(first, first, player, parts)));
        assertTrue(parts.isEmpty());
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void waterTilesAreCenteredEveryNineBlocksRegardlessOfCornerOrder() {
        when(sample.getType()).thenReturn(Material.WATER_BUCKET);
        var far = first.clone().add(17, 0, 17);
        var field = BlockMeasurements.measure(first, far, player);
        assertEquals("X 18 · Y 1 · Z 18\n324 blocks\n4 water tiles · 320 crops\nFirst · 5 from west · 5 from north",
                PlainTextComponentSerializer.plainText().serialize(field));
        assertEquals(field, BlockMeasurements.measure(far, first, player));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(8)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        var layout = points.getAllValues();
        assertEquals(layout.subList(0, 4), layout.subList(4, 8));
        assertEquals(List.of(6, 6, 15, 15), layout.stream().limit(4).map(Location::getBlockX).toList());
        assertEquals(List.of(11, 20, 11, 20), layout.stream().limit(4).map(Location::getBlockZ).toList());
        assertTrue(layout.stream().allMatch(point -> Math.abs(point.getY() - 67.12) < 1e-9));
        verify(inventory, never()).getStorageContents();
        verify(sample, never()).setAmount(anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void aVeryLargeWaterGridUsesExactCountsAndRefreshesTheNearestEightRowsAndColumns() {
        when(sample.getType()).thenReturn(Material.WATER_BUCKET);
        verifyNearbyGrid("227737581687150921 water tiles · 18219006492022400695 crops", 68);
    }

    private void verifyNearbyGrid(String expected, int range) {
        var west = new Location(world, Integer.MIN_VALUE, 66, Integer.MIN_VALUE);
        var east = new Location(world, Integer.MAX_VALUE, 66, Integer.MAX_VALUE);
        when(player.getEyeLocation()).thenReturn(west.clone(), east.clone());
        var plan = BlockMeasurements.measure(west, east, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(plan).contains(expected));
        assertEquals(plan, BlockMeasurements.measure(east, west, player));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(128)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (int i = 0; i < 128; i++) {
            var corner = i < 64 ? west : east;
            var point = points.getAllValues().get(i);
            assertTrue(Math.abs(point.getX() - corner.getX()) <= range);
            assertTrue(Math.abs(point.getZ() - corner.getZ()) <= range);
        }
    }

    @Test
    void waterGridNeedsLevelSoilAndSkipsTheNetherAndMissingColumns() {
        when(sample.getType()).thenReturn(Material.WATER_BUCKET);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, second, player)).contains("level field"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first, player)).contains("level field"));
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER, World.Environment.NORMAL);
        var corner = first.clone().add(26, 0, 0);
        assertTrue(plain.serialize(BlockMeasurements.measure(first, corner, player)).contains("evaporates"));
        when(player.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false);
        when(world.isChunkLoaded(1, 0)).thenReturn(false);
        assertTrue(plain.serialize(BlockMeasurements.measure(first, corner, player)).contains("3 water tiles · 24 crops"));
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void wireHintsKeepTheRegularVolumeAndAvoidSuggestingRepeatersForSlopes() {
        when(sample.getType()).thenReturn(Material.REDSTONE);
        for (var end : List.of(first.clone().add(0, 1, 0), first.clone().subtract(32, 1, 1), second)) {
            var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(first, end, player));
            assertTrue(text.contains(" blocks\nWire · mark level supports"));
        }
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(), anyDouble(),
                anyDouble(), anyDouble(), any(Particle.DustOptions.class));
    }

    @Test
    void aTurnOnSixteenNeedsDustAndCanRequireOneMoreRepeater() {
        when(sample.getType()).thenReturn(Material.REDSTONE);
        var end = first.clone().add(-15, 0, 15);
        var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(first, end, player));
        assertTrue(text.endsWith("29 dust + 2 repeaters\nTurn on 16 · west then south\nOn blocks 15 and 30\n15 in → 15 out · 2 redstone ticks"), text);
        var spots = ArgumentCaptor.forClass(Location.class);
        var colors = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(3)).spawnParticle(eq(Particle.DUST), spots.capture(), eq(1), eq(0d), eq(0d), eq(0d),
                eq(0d), colors.capture());
        assertEquals(List.of(Color.LIME, Color.RED, Color.RED), colors.getAllValues().stream().map(Particle.DustOptions::getColor).toList());
        assertEquals(List.of(new Location(world, -12.5, 67.15, 7.5), new Location(world, -11.5, 67.15, 7.5),
                new Location(world, -12.5, 67.15, 21.5)), spots.getAllValues());
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void markingTheOtherEndFirstMovesTheDustTurnToTheOppositeCorner() {
        when(sample.getType()).thenReturn(Material.REDSTONE);
        var end = first.clone().add(15, 0, -14);
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(BlockMeasurements.measure(first, end, player)).contains("Turn on 16 · east then north\nOn block 15"));
        assertTrue(plain.serialize(BlockMeasurements.measure(end, first, player)).contains("Turn on 16 · west then south\nOn block 15"));
        assertTrue(plain.serialize(BlockMeasurements.measure(first, first.clone().add(1, 0, 1), player))
                .endsWith("3 dust · 15 in → 13 out\nTurn on 2 · east then south"));
    }

    @Test
    void atTheEndOnlyTestsTheLastEightRepeaterPositionsAndSkipsUnsentOrUnloadedChunks() {
        when(sample.getType()).thenReturn(Material.REDSTONE);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false, true);
        when(player.isChunkSent(anyLong())).thenReturn(false, true);
        var end = new Location(world, 2, 66, 29999999);
        var start = new Location(world, 2, 66, -29999999);
        when(player.getEyeLocation()).thenReturn(end);
        BlockMeasurements.measure(start, end, player);
        verify(world, times(8)).isChunkLoaded(anyInt(), anyInt());
        verify(player, times(7)).isChunkSent(anyLong());
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(6)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d),
                eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (var point : points.getAllValues()) assertTrue(point.getBlockZ() > end.getBlockZ() - 128);
    }

    @ParameterizedTest
    @CsvSource({"160,0", "160,-4", "512,-160", "504,-160"})
    void refreshingALongWireFollowsTheNearestLegWithoutWalkingTheWholeRoute(int x, int z) {
        loadWorld();
        when(sample.getType()).thenReturn(Material.REDSTONE);
        var end = first.clone().add(512, 0, -480);
        labels.measure(player, first, first);
        labels.measure(player, end, end);
        clearInvocations(player);
        when(player.getEyeLocation()).thenReturn(first.clone().add(x, 1, z));
        var plan = labels.recallMeasurement(player, "lv");
        assertTrue(PlainTextComponentSerializer.plainText().serialize(plan).contains("931 dust + 62 repeaters"));
        var spots = ArgumentCaptor.forClass(Location.class);
        verify(player, times(9)).spawnParticle(eq(Particle.DUST), spots.capture(), eq(1), eq(0d),
                eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        var points = spots.getAllValues();
        assertEquals(new Location(world, 514.5, 67.15, 7.5), points.getFirst());
        assertEquals(9, points.stream().distinct().count());
        for (var point : points.subList(1, points.size())) {
            long alongX = point.getBlockX() - first.getBlockX();
            long alongZ = point.getBlockZ() - first.getBlockZ();
            if (x < 500) {
                assertEquals(0, alongZ);
                assertTrue(Math.abs(alongX - x) <= 64);
            } else {
                assertEquals(512, alongX);
                assertTrue(Math.abs(alongZ - z) <= 64);
            }
            assertEquals(0, (alongX - alongZ + 1) % 16);
        }
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void glowstoneDustOnTheSecondMarkOutlinesOnlyTheMiddleAndReportsOffsetsFromThatMark() {
        tool.onSneak(sneak);
        verifyNoInteractions(sample);
        when(sample.getType()).thenReturn(Material.GLOWSTONE_DUST);
        when(sample.isEmpty()).thenReturn(false);
        tool.onSneak(sneak);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(player), eq(13), any(), any(), result.capture(), anyInt(), anyFloat(), anyFloat(), any());
        assertEquals("X 5 · Y 3 · Z 4\n60 blocks\nCenter from second mark\n2 east · 1 up · 1–2 south",
                PlainTextComponentSerializer.plainText().serialize(result.getValue()));
        var points = ArgumentCaptor.forClass(Location.class);
        var dust = ArgumentCaptor.forClass(Particle.DustOptions.class);
        verify(player, times(12)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d),
                eq(0d), eq(0d), eq(0d), dust.capture());
        assertEquals(12, points.getAllValues().stream().distinct().count());
        assertTrue(points.getAllValues().contains(new Location(world, 0, 65, 5)));
        assertTrue(points.getAllValues().contains(new Location(world, 1, 66, 7)));
        assertTrue(dust.getAllValues().stream().allMatch(d -> d.getColor().equals(Color.ORANGE)));
        verify(inventory, never()).getStorageContents();
        verify(sample, never()).setAmount(anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        assertEquals(new Location(world, 2, 66, 7), first);
        assertEquals(new Location(world, -2, 64, 4), second);
    }

    @ParameterizedTest
    @CsvSource({"0,0,0,Here,8", "0,0,1,0–1 north,12", "5,0,7,2–3 west · 3–4 north,16",
            "1,1,1,0–1 west · 0–1 down · 0–1 north,20", "-4,-8,-10,2 east · 4 up · 5 south,8"})
    void centersIncludeTiesAndSkipAxesThatStayInPlace(int x, int y, int z, String offset, int dots) {
        when(sample.getType()).thenReturn(Material.GLOWSTONE_DUST);
        var end = first.clone().add(x, y, z);
        var result = BlockMeasurements.measure(first, end, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(result).endsWith("Center from second mark\n" + offset));
        verify(player, times(dots)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1), eq(0d), eq(0d), eq(0d),
                eq(0d), any(Particle.DustOptions.class));
    }

    @Test
    void anUnsentCenterGivesDirectionsWithoutLoadingTheChunkOrSendingParticles() {
        when(sample.getType()).thenReturn(Material.GLOWSTONE_DUST);
        when(player.isChunkSent(anyLong())).thenReturn(false);
        var a = new Location(world, -29999999, -2032, -29999999);
        var b = new Location(world, 29999999, 2031, 29999999);
        var result = BlockMeasurements.measure(a, b, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(result)
                .endsWith("29999999 west · 2031–2032 down · 29999999 north"));
        verify(player, never()).spawnParticle(any(), any(Location.class), anyInt(), anyDouble(),
                anyDouble(), anyDouble(), anyDouble(), any(Particle.DustOptions.class));
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void theLargestBoxUsesABoundedNumberOfPointsAndLeavesTheMarksIntact() {
        when(sample.getType()).thenReturn(Material.GLOW_INK_SAC);
        var min = new Location(world, -29999999, -2032, -29999999);
        var max = new Location(world, 29999999, 2031, 29999999);
        var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(max, min, player));
        assertTrue(text.endsWith("14630399512320004064 blocks"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(68)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertEquals(68, points.getAllValues().stream().distinct().count());
        assertTrue(points.getAllValues().contains(min));
        assertTrue(points.getAllValues().contains(max.clone().add(1, 1, 1)));
        assertEquals(new Location(world, -29999999, -2032, -29999999), min);
        assertEquals(new Location(world, 29999999, 2031, 29999999), max);
    }

    @Test
    void aSingleBlockOutlineSkipsUnloadedAndUnsentColumnsAtTheChunkCorner() {
        when(sample.getType()).thenReturn(Material.GLOW_INK_SAC);
        var corner = new Location(world, 15, 70, -1);
        when(world.isChunkLoaded(1, -1)).thenReturn(false);
        when(player.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false);
        BlockMeasurements.measure(corner, corner, player);
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(4)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1), eq(0d), eq(0d),
                eq(0d), eq(0d), any(Particle.DustOptions.class));
        for (var point : points.getAllValues()) {
            assertTrue(point.getX() == 15 && point.getZ() == -1 || point.getX() == 16 && point.getZ() == 0);
        }
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test
    void usesTheOffhandBlockAtTheSecondCornerForFillAndShellCosts() {
        tool.onSneak(sneak);
        verifyNoInteractions(sample);
        verify(inventory, never()).getStorageContents();
        var material = mock(Material.class);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getType()).thenReturn(material);
        when(material.isBlock()).thenReturn(true);
        when(sample.getMaxStackSize()).thenReturn(16);
        when(sample.getAmount()).thenReturn(8);
        var stack = mock(ItemStack.class);
        var differentName = mock(ItemStack.class);
        when(sample.isSimilar(stack)).thenReturn(true);
        when(stack.getAmount()).thenReturn(16);
        when(differentName.getAmount()).thenReturn(16);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stack, stack, null, stack, differentName});
        tool.onSneak(sneak);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(sender).spawnText(same(player), eq(13), any(), any(), result.capture(), anyInt(), anyFloat(), anyFloat(), any());
        assertEquals("X 5 · Y 3 · Z 4\n60 blocks · 3×16 + 12\nFrame 32 · 2×16 · ready\n"
                + "Shell 54 · 3×16 + 6\nHave 56 · Fill needs 4 · Shell ready",
                PlainTextComponentSerializer.plainText().serialize(result.getValue()));
        verify(inventory).getStorageContents();
        verify(inventory, never()).getArmorContents();
        verify(stack, never()).setAmount(anyInt());
        verify(differentName, never()).getAmount();
        verify(sample, never()).setAmount(anyInt());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void orderDoesNotMatterAndTheSameBlockCountsOnce() {
        assertEquals(BlockMeasurements.measure(first, second, player), BlockMeasurements.measure(second, first, player));
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("X 1 · Y 1 · Z 1\n1 block", plain.serialize(BlockMeasurements.measure(first, first, player)));
        var min = new Location(world, -29999999, -2032, -29999999);
        var max = new Location(world, 29999999, 2031, 29999999);
        assertTrue(plain.serialize(BlockMeasurements.measure(min, max, player)).endsWith("14630399512320004064 blocks"));
    }

    @Test
    void flatWallsShowBordersUsingTheSampleStackLimitAndNoRedundantRemainders() {
        var material = mock(Material.class);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getType()).thenReturn(material);
        when(material.isBlock()).thenReturn(true);
        when(sample.getMaxStackSize()).thenReturn(64);
        when(sample.getAmount()).thenReturn(64);
        var wall = first.clone().add(7, 7, 0);
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("X 8 · Y 8 · Z 1\n64 blocks · 1×64\nBorder 28\nHave 64 · Fill ready",
                plain.serialize(BlockMeasurements.measure(first, wall, player)));
        assertEquals("X 5 · Y 3 · Z 4\n60 blocks\nFrame 32\nShell 54\nHave 64 · Fill ready",
                plain.serialize(BlockMeasurements.measure(first, second, player)));
        when(sample.getMaxStackSize()).thenReturn(1);
        when(sample.getAmount()).thenReturn(1);
        assertEquals("X 8 · Y 8 · Z 1\n64 blocks\nBorder 28\nHave 1 · Fill needs 63 · Border needs 27",
                plain.serialize(BlockMeasurements.measure(first, wall, player)));
    }

    @ParameterizedTest
    @CsvSource({"8,1,6", "1,8,6", "6,8,1"})
    void bordersCountCornersOnceAndUseTheSameSupplyCheckInEveryPlane(int x, int y, int z) {
        var material = mock(Material.class);
        when(material.isBlock()).thenReturn(true);
        when(sample.getType()).thenReturn(material);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getMaxStackSize()).thenReturn(16);
        when(sample.getAmount()).thenReturn(8);
        var stack = mock(ItemStack.class);
        when(sample.isSimilar(stack)).thenReturn(true);
        when(stack.getAmount()).thenReturn(16);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stack});
        var end = first.clone().subtract(x - 1, y - 1, z - 1);
        var result = BlockMeasurements.measure(first, end, player);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(result).endsWith(
                "48 blocks · 3×16\nBorder 24 · 1×16 + 8\nHave 24 · Fill needs 24 · Border ready"));
        assertEquals(result, BlockMeasurements.measure(end, first, player));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @ParameterizedTest
    @CsvSource({"1,1,1", "1,1,8", "1,8,1", "8,1,1", "1,8,2", "2,1,8", "8,2,1", "2,2,8"})
    void selectionsWithoutAnInteriorOnlyNeedTheFillCount(int x, int y, int z) {
        var material = mock(Material.class);
        when(material.isBlock()).thenReturn(true);
        when(sample.getType()).thenReturn(material);
        when(sample.isEmpty()).thenReturn(false);
        var end = first.clone().add(x - 1, y - 1, z - 1);
        var result = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(first, end, player));
        assertEquals(3, result.lines().count());
        assertFalse(result.contains("Border"));
        assertFalse(result.contains("Shell"));
    }

    @ParameterizedTest
    @CsvSource({"8,5,4,52", "2,8,8,56", "8,2,8,56", "8,8,2,56", "3,3,3,20"})
    void aBoxPricesAllTwelveEdgesCountingSharedCornersOnce(int x, int y, int z, long blocks) {
        var material = mock(Material.class);
        when(material.isBlock()).thenReturn(true);
        when(sample.getType()).thenReturn(material);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getMaxStackSize()).thenReturn(16);
        when(sample.getAmount()).thenReturn(12);
        var end = first.clone().add(x - 1, 1 - y, z - 1);
        var text = BlockMeasurements.measure(first, end, player);
        var frame = "Frame " + blocks + " · " + blocks / 16 + "×16 + " + blocks % 16 + " · needs " + (blocks - 12);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text).lines().anyMatch(frame::equals));
        assertEquals(text, BlockMeasurements.measure(end, first, player));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void countsExactShortfallsEvenWhenTheFillIsLargerThanALong() {
        var material = mock(Material.class);
        when(material.isBlock()).thenReturn(true);
        when(sample.getType()).thenReturn(material);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getAmount()).thenReturn(1);
        var min = new Location(world, -29999999, -2032, -29999999);
        var max = new Location(world, 29999999, 2031, 29999999);
        var text = PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(min, max, player));
        assertTrue(text.contains("Have 1 · Fill needs 14630399512320004063 · Shell needs "));
        assertTrue(PlainTextComponentSerializer.plainText().serialize(BlockMeasurements.measure(first, second, player))
                .endsWith("Have 1 · Fill needs 59 · Shell needs 53"));
    }

    @Test
    void nonBlocksAndHiddenItemsGiveTheOrdinaryMeasurement() {
        Component ordinary = BlockMeasurements.measure(first, second, player);
        var material = mock(Material.class);
        when(sample.isEmpty()).thenReturn(false);
        when(sample.getType()).thenReturn(material);
        assertEquals(ordinary, BlockMeasurements.measure(first, second, player));
        when(material.isBlock()).thenReturn(true);
        components.when(() -> ItemComponents.hidesName(sample)).thenReturn(true);
        assertEquals(ordinary, BlockMeasurements.measure(first, second, player));
        verify(sample, never()).getMaxStackSize();
        verify(inventory, never()).getStorageContents();
    }

    @ParameterizedTest
    @ValueSource(strings = {"air", "death", "timeout", "hidden", "reconnect", "world"})
    void aClearedCornerCannotBeUsedForTheNextMeasurement(String reason) {
        tool.onSneak(sneak);
        switch (reason) {
            case "air" -> {
                when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean())).thenReturn(null,
                        new RayTraceResult(new Vector(2, 66, 7), target, BlockFace.NORTH));
                tool.onSneak(sneak);
            }
            case "death" -> {
                var event = mock(PlayerDeathEvent.class);
                when(event.getEntity()).thenReturn(player);
                labels.onDeath(event);
            }
            case "timeout" -> {
                for (int i = 0; i < 299; i++) labels.refresh();
                verify(sender, never()).destroy(player, 12);
                labels.refresh();
            }
            case "hidden" -> {
                HologramGroup.ACTIVITY.setHidden(player, true);
                labels.refresh();
                HologramGroup.ACTIVITY.setHidden(player, false);
            }
            case "reconnect" -> labels.forgetViewer(id);
            case "world" -> when(target.getLocation()).thenReturn(new Location(otherWorld, 2, 66, 7));
        }
        tool.onSneak(sneak);
        verifyCorner(13);
        labels.disable();
        verify(sender, reason.equals("reconnect") ? never() : times(1)).destroy(player, 12);
        verify(sender).destroy(player, 13);
    }

    @Test
    void twoBuildersCanUseTheSameCornerWithoutSharingSelections() {
        Player other = mock(Player.class);
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        labels.measure(player, first, first);
        labels.measure(other, first, first);
        labels.measure(player, second, second);
        verify(sender).spawnText(same(other), eq(13), any(), eq(first),
                eq(Component.text("◆ First corner", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
        verify(sender, never()).destroy(other, 13);
        verify(sender, times(1)).spawnText(same(other), anyInt(), any(), any(), any(), anyInt(), anyFloat(), anyFloat(), any());
    }

    @Test
    void unrelatedActivitiesDoNotCancelAnUnfinishedMeasurement() {
        tool.onSneak(sneak);
        labels.showPrivateText(player, first, Component.text("Harvest"), 20);
        tool.onSneak(sneak);
        verify(sender).destroy(player, 12);
        verify(sender, never()).destroy(player, 13);
        tool.onSneak(sneak);
        verifyCorner(15);
    }

    @Test
    void checksTheGestureAndVisibilityBeforeTracing() {
        when(string.getType()).thenReturn(Material.STICK, Material.STRING);
        tool.onSneak(sneak);
        tool.onSneak(new PlayerToggleSneakEvent(player, false));
        when(player.hasActiveItem()).thenReturn(true, false);
        tool.onSneak(sneak);
        HologramGroup.GLOBAL.setHidden(player, true);
        tool.onSneak(sneak);
        HologramGroup.GLOBAL.setHidden(player, false);
        when(player.isChunkSent(anyLong())).thenReturn(false);
        tool.onSneak(sneak);
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verifyNoInteractions(sender);
    }
}
