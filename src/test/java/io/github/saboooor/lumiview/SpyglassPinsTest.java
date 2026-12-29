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
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class SpyglassPinsTest extends ItemComponentFixture {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final SpyglassPins pins = new SpyglassPins(sender, true, null);
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final Player friend = mock(Player.class);
    private final Location eye = new Location(world, 4, 65, 2);
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);
    private final ItemStack glass = mock(ItemStack.class);
    private final ItemStack tag = mock(ItemStack.class);
    private final Block target = mock(Block.class);
    private final UUID id = UUID.randomUUID();
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        UUID worldId = UUID.randomUUID();
        when(world.getUID()).thenReturn(worldId);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenAnswer(call -> eye.clone());
        when(player.hasActiveItem()).thenReturn(true);
        when(player.getActiveItem()).thenReturn(glass);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(tag);
        when(tag.getType()).thenReturn(Material.AIR);
        when(glass.getType()).thenReturn(Material.SPYGLASS);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(target.getZ()).thenReturn(48);
        when(target.getLocation()).thenReturn(new Location(world, 4, 65, 48));
        when(world.rayTraceBlocks(any(), any(), eq(64.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 48), target, BlockFace.NORTH));
        when(sender.nextEntityId()).thenReturn(91, 92, 93);
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
        HologramGroup.clear();
    }

    @Test
    void aSurveyAndItsSkyResetKeepTheExistingMarkerAndNeverMarkAnUnsentChunk() {
        var labels = mock(ActivityLabels.class);
        var survey = new SpyglassPins(sender, true, new BlockMeasurements(labels, false));
        var inventory = mock(PlayerInventory.class);
        var offhand = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.getType()).thenReturn(Material.AIR, Material.STRING);
        survey.onSneak(sneak);
        var original = survey.destination(player);
        assertNotNull(original);
        survey.onSneak(sneak);
        verify(labels).measure(same(player), any(), eq(original.block()));
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false))).thenReturn(null);
        survey.onSneak(sneak);
        verify(labels).clearMeasurement(player);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 48), target, BlockFace.NORTH));
        when(player.isChunkSent(Chunk.getChunkKey(0, 2))).thenReturn(false);
        survey.onSneak(sneak);
        verify(labels, times(2)).clearMeasurement(player);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        assertEquals(original, survey.destination(player));
        verify(sender).nextEntityId();
        verify(sender, never()).destroy(any(), anyInt());
    }

    @Test
    void theCompassUsesTheHitBlockEvenOnAPositiveFaceAndCannotMoveThePin() {
        assertNull(pins.destination(player));
        eye.setY(70);
        when(target.getLocation()).thenReturn(new Location(world, 4, 64, 48));
        when(world.rayTraceBlocks(any(), any(), eq(64.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 48), target, BlockFace.UP));
        pins.onSneak(sneak);
        pins.destination(player).block().add(0, 20, 0);
        assertEquals(new Location(world, 4, 64, 48), pins.destination(player).block());
        eye.setY(65);
        eye.setZ(47);
        assertNull(pins.destination(player));
    }

    @Test
    void marksOneVisibleFaceUpdatesOnlyWholeBlockChangesAndStopsOnArrival() {
        pins.onSneak(sneak);
        verify(sender).spawnText(same(player), eq(91), any(), eq(new Location(world, 4, 65, 47.9)),
                eq(Component.text("◆ 46 blocks", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
        when(player.hasActiveItem()).thenReturn(false);
        eye.setZ(2.3);
        pins.refresh();
        verify(sender, never()).updateText(any(), anyInt(), any());
        eye.setZ(38);
        pins.refresh();
        pins.refresh();
        verify(sender).updateText(player, 91, Component.text("◆ 10 blocks", NamedTextColor.AQUA));
        eye.setZ(46);
        pins.refresh();
        pins.disable();
        verify(sender).destroy(player, 91);
        verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verify(target, never()).getState(anyBoolean());
    }

    @Test
    void verticalSightlinesMeasureTheCeilingAndKeepTextBelowIt() {
        eye.setPitch(-90);
        when(target.getZ()).thenReturn(2);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                .thenReturn(new RayTraceResult(new Vector(4, 87, 2), target, BlockFace.DOWN));
        pins.onSneak(sneak);
        verify(sender).spawnText(same(player), eq(91), any(), eq(new Location(world, 4, 86.5, 2)),
                eq(Component.text("◆ 22 blocks", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
    }

    @Test
    void aBoundaryHitCannotRevealTheUnsentSideOfAChunkBorder() {
        when(target.getZ()).thenReturn(48);
        when(player.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 47.999), target, BlockFace.NORTH));
        pins.onSneak(sneak);
        verifyNoInteractions(sender);
    }

    @Test
    void aHitOutsideTheClippedRangeCannotBecomeAMarker() {
        when(world.isChunkLoaded(0, 1)).thenReturn(false);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean()))
                .thenReturn(new RayTraceResult(new Vector(4, 65, 48), target, BlockFace.NORTH));
        pins.onSneak(sneak);
        verifyNoInteractions(sender);
    }

    @Test
    void aNewPointReplacesTheOldPinAndEmptySkyClearsIt() {
        pins.onSneak(sneak);
        eye.setZ(7);
        pins.onSneak(sneak);
        verify(sender).destroy(player, 91);
        when(world.rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean())).thenReturn(null);
        pins.onSneak(sneak);
        pins.disable();
        verify(sender).destroy(player, 92);
        verify(sender, times(2)).nextEntityId();
    }

    @Test
    void inactiveSpyglassOtherItemsSneakReleaseAndHiddenHintsDoNotTrace() {
        when(player.hasActiveItem()).thenReturn(false, true);
        pins.onSneak(sneak);
        when(glass.getType()).thenReturn(Material.BOW, Material.SPYGLASS);
        pins.onSneak(sneak);
        pins.onSneak(new PlayerToggleSneakEvent(player, false));
        HologramGroup.ACTIVITY.setHidden(player, true);
        pins.onSneak(sneak);
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verifyNoInteractions(sender);
    }

    @Test
    void cutsOffTheTraceBeforeDistantUnsentOrUnloadedColumns() {
        when(player.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
        pins.onSneak(sneak);
        verify(world).rayTraceBlocks(any(), any(), doubleThat(d -> Math.abs(d - 45.999) < .0001), any(), eq(false));
        verify(world, never()).isChunkLoaded(0, 4);
        when(world.isChunkLoaded(0, 2)).thenReturn(false);
        pins.onSneak(sneak);
        verify(world).rayTraceBlocks(any(), any(), doubleThat(d -> Math.abs(d - 29.999) < .0001), any(), eq(false));
        when(player.isChunkSent(Chunk.getChunkKey(0, 0))).thenReturn(false);
        pins.onSneak(sneak);
        verify(world, times(2)).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verifyNoInteractions(sender);
    }

    @Test
    void checksBothSideColumnsAtExactCornersAcrossSeveralChunks() {
        eye.setX(2);
        when(player.isChunkSent(Chunk.getChunkKey(2, 1))).thenReturn(false);
        assertEquals(Math.sqrt(2) * 30 - .001,
                Sightline.loadedRange(eye, new Vector(1, 0, 1).normalize(), 64, player), .0001);
        verify(world, never()).isChunkLoaded(2, 2);
    }

    @Test
    void expiresOnceAfterThirtySecondsWithoutLeakingAViewer() {
        pins.onSneak(sneak);
        for (int tick = SpyglassPins.PERIOD; tick < 600; tick += SpyglassPins.PERIOD) pins.refresh();
        verify(sender, never()).destroy(any(), anyInt());
        pins.refresh();
        pins.disable();
        verify(sender).destroy(player, 91);
    }

    @ParameterizedTest
    @ValueSource(strings = {"death", "unsent", "hidden", "unloaded", "disable", "world"})
    void removesStaleMarkersImmediately(String reason) {
        pins.onSneak(sneak);
        switch (reason) {
            case "death" -> when(player.isDead()).thenReturn(true);
            case "unsent" -> when(player.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
            case "hidden" -> HologramGroup.GLOBAL.setHidden(player, true);
            case "unloaded" -> bukkit.when(() -> Bukkit.getWorld(world.getUID())).thenReturn(null);
            case "disable" -> pins.disable();
            case "world" -> when(player.getWorld()).thenReturn(mock(World.class));
        }
        assertNull(pins.destination(player));
        pins.refresh();
        verify(sender).destroy(player, 91);
        pins.disable();
        verify(sender).destroy(player, 91);
    }

    @Test
    void clientWorldResetForgetsMarkersWithoutSendingPacketsToANewSession() {
        pins.onSneak(sneak);
        pins.forgetViewer(id);
        eye.setZ(15);
        pins.refresh();
        pins.disable();
        verify(sender, never()).updateText(any(), anyInt(), any());
        verify(sender, never()).destroy(any(), anyInt());
    }

    private void nearby() {
        UUID friendId = UUID.randomUUID();
        when(friend.getUniqueId()).thenReturn(friendId);
        when(friend.getWorld()).thenReturn(world);
        when(friend.getEyeLocation()).thenAnswer(call -> new Location(world, 4, 65, 0));
        when(friend.isChunkSent(anyLong())).thenReturn(true);
        when(friend.isTrackedBy(player)).thenReturn(true);
        when(player.isTrackedBy(friend)).thenReturn(true);
        when(friend.canSee((Entity) player)).thenReturn(true);
        when(player.canSee(friend)).thenReturn(true);
        bukkit.when(() -> Bukkit.getPlayer(friendId)).thenReturn(friend);
        when(world.rayTrace(any(), any(), eq(5.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    assertFalse(filter.test(friend));
                    return filter.test(player) ? new RayTraceResult(eye.toVector(), player) : null;
                });
    }

    private void command(Player who, String option) {
        pins.command(who, "lv", new String[]{"pin", option});
    }

    private ItemStack prepareCopy() {
        nearby();
        var inventory = mock(PlayerInventory.class);
        var paper = mock(ItemStack.class);
        when(paper.getType()).thenReturn(Material.PAPER);
        when(friend.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(glass);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(friend.hasPermission("lumiview.toggle")).thenReturn(true);
        pins.onSneak(sneak);
        return paper;
    }

    @Test
    void compareStairsAndMaterialsAtTheSameEndpointWithoutMovingTheMarker() {
        var labels = mock(ActivityLabels.class);
        var survey = new SpyglassPins(sender, false, new BlockMeasurements(labels, false));
        survey.onSneak(sneak);
        var original = survey.destination(player);
        when(player.hasActiveItem()).thenReturn(false);
        when(player.getInventory().getItemInMainHand()).thenReturn(glass);
        var tools = new SneakInspections(List.of(survey));
        when(target.getLocation()).thenReturn(new Location(world, 8, 70, 45));
        when(world.rayTraceBlocks(any(), any(), eq(64.0), any(), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(8, 70, 45), target, BlockFace.NORTH));
        when(tag.getType()).thenReturn(Material.SHIELD);
        tools.onSneak(sneak);
        when(tag.getType()).thenReturn(Material.STONE);
        tools.onSneak(sneak); // Hidden sample
        verifyNoInteractions(labels);
        when(tag.getType()).thenReturn(Material.LEATHER_BOOTS);
        tools.onSneak(sneak);
        when(tag.getType()).thenReturn(Material.STONE);
        components.when(() -> ItemComponents.visibleBlock(tag)).thenReturn(true);
        when(tag.getMaxStackSize()).thenReturn(64);
        when(tag.getAmount()).thenReturn(12);
        when(player.getInventory().getStorageContents()).thenReturn(new ItemStack[0]);
        tools.onSneak(sneak);
        var readings = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(labels, times(2)).showPrivateText(same(player), any(), readings.capture(), eq(100));
        var text = readings.getAllValues().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
        assertTrue(text.getFirst().endsWith("Add 5 stairs · 1 block\nFace 3 east · 2 north"), text.toString());
        assertTrue(text.getLast().endsWith("Have 12 · Fill needs 108 · Shell needs 84"), text.toString());
        assertEquals(original, survey.destination(player));
        verify(player.getInventory()).getStorageContents();
        verify(sender).nextEntityId();
        verifyNoMoreInteractions(labels);
    }

    @Test
    void useACopiedMarkerAsARepeatableCornerWithoutResettingAnExistingSurveyOrTimer() {
        var labels = mock(ActivityLabels.class);
        var survey = new SpyglassPins(sender, true, new BlockMeasurements(labels, true));
        nearby();
        var inventory = mock(PlayerInventory.class);
        var string = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(friend.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(string);
        when(inventory.getItemInMainHand()).thenReturn(glass);
        when(string.getType()).thenReturn(Material.AIR, Material.STRING);
        survey.onSneak(sneak);
        survey.command(player, "lv", new String[]{"pin", "share"});
        survey.command(friend, "lv", new String[]{"pin", "copy"});
        assertEquals(new Location(world, 4, 65, 48), survey.destination(friend).block());
        assertNull(survey.ownDestination(friend));
        assertEquals(survey.destination(player), survey.ownDestination(player));
        for (int i = 0; i < 595; i += SpyglassPins.PERIOD) survey.refresh();
        var tools = new SneakInspections(List.of(survey));
        var press = new PlayerToggleSneakEvent(friend, true);
        var corner = mock(Block.class);
        when(corner.getLocation()).thenReturn(new Location(world, 1, 63, 44), new Location(world, 4, 65, 42));
        var hit = new RayTraceResult(new Vector(1, 64, 44), corner, BlockFace.UP);
        when(world.rayTraceBlocks(any(), any(), eq(64.0), any(), eq(false))).thenReturn(null, hit);
        when(friend.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false, true);
        tools.onSneak(press); // No marker chunk.
        tools.onSneak(press); // Open sky.
        verifyNoInteractions(labels);
        tools.onSneak(press);
        tools.onSneak(press);
        survey.refresh();
        tools.onSneak(press);
        assertNull(survey.destination(friend));
        var readings = org.mockito.ArgumentCaptor.forClass(Component.class);
        verify(labels, times(2)).showPrivateText(same(friend), any(), readings.capture(), eq(100));
        assertEquals(List.of("From marker\nX 4 · Y 3 · Z 5\n60 blocks", "From marker\nX 1 · Y 1 · Z 7\n7 blocks"),
                readings.getAllValues().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList());
        verifyNoMoreInteractions(labels);
        verify(sender, times(2)).nextEntityId();
        verify(inventory, never()).getStorageContents();
    }

    @Test
    void loweredSpyglassCopiesOnlyAnOfferAndRepeatedPressesKeepOneMarkerAndOneDeadline() {
        var paper = prepareCopy();
        var tools = new SneakInspections(List.of(pins));
        var press = new PlayerToggleSneakEvent(friend, true);
        tools.onSneak(press);
        assertNull(pins.destination(friend));
        verify(friend, never()).sendActionBar(any(Component.class));
        command(player, "share");
        for (int i = 0; i < 595; i += SpyglassPins.PERIOD) pins.refresh();
        tools.onSneak(press);
        verify(friend).sendActionBar(Component.text("Marker copied", NamedTextColor.GREEN));
        assertEquals(pins.destination(player), pins.destination(friend));
        tools.onSneak(press);
        verify(sender, times(2)).nextEntityId();
        verify(sender, never()).destroy(any(), anyInt());
        verify(paper, never()).setAmount(anyInt());
        verify(glass, never()).setAmount(anyInt());
        verify(player).getInventory(); // Only the original marker reads the owner's offhand.
        command(friend, "share");
        verify(friend).sendMessage(Component.text("Mark a spot yourself with a spyglass first.", NamedTextColor.GRAY));
        pins.refresh();
        assertNull(pins.destination(friend));
        verify(sender).destroy(friend, 92);
    }

    @ParameterizedTest
    @ValueSource(strings = {"permission", "zooming", "spectator", "invisible", "activity", "no paper", "no spyglass",
            "unsent", "sharing off", "stopped", "blocked", "dead"})
    void rejectedHandoffsStayQuiet(String reason) {
        var paper = prepareCopy();
        command(player, "share");
        SpyglassPins handler = pins;
        switch (reason) {
            case "permission" -> when(friend.hasPermission("lumiview.toggle")).thenReturn(false);
            case "zooming" -> when(friend.hasActiveItem()).thenReturn(true);
            case "spectator" -> when(friend.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "invisible" -> when(friend.isInvisible()).thenReturn(true);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(friend, true);
            case "no paper" -> when(paper.getType()).thenReturn(Material.AIR);
            case "no spyglass" -> when(glass.getType()).thenReturn(Material.MAP);
            case "unsent" -> when(friend.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
            case "sharing off" -> {
                handler = new SpyglassPins(sender, false, null);
                handler.onSneak(sneak);
            }
            case "stopped" -> command(player, "stop");
            case "blocked" -> doReturn(null).when(world).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
            case "dead" -> when(friend.isDead()).thenReturn(true);
        }
        clearInvocations(sender);
        new SneakInspections(List.of(handler)).onSneak(new PlayerToggleSneakEvent(friend, true));
        verifyNoInteractions(sender);
        verify(friend, never()).sendActionBar(any(Component.class));
        assertNull(handler.destination(friend));
    }

    @Test
    void sharesOnlyAPlainSnapshotOfTheRenamedTagAndKeepsItWhileWalking() {
        nearby();
        when(friend.getLocation()).thenReturn(new Location(world, 4, 65, 0));
        when(tag.getType()).thenReturn(Material.NAME_TAG);
        var custom = Component.text("  North\n\t", NamedTextColor.RED).append(Component.text("gate  "))
                .hoverEvent(Component.text("private note")).clickEvent(ClickEvent.runCommand("/test"));
        components.when(() -> ItemComponents.customName(tag)).thenReturn(custom);
        var title = Component.text("North gate", NamedTextColor.GOLD).appendNewline();
        pins.onSneak(sneak);
        verify(sender).spawnText(same(player), eq(91), any(), any(),
                eq(title.append(Component.text("◆ 46 blocks", NamedTextColor.AQUA))), anyInt(), anyFloat(), anyFloat(), any());
        when(tag.getType()).thenReturn(Material.AIR);
        eye.setZ(3);
        pins.refresh();
        verify(sender).updateText(player, 91, title.append(Component.text("◆ 45 blocks", NamedTextColor.AQUA)));
        command(friend, "copy");
        assertNull(pins.destination(friend));
        command(player, "share");
        command(friend, "copy");
        verify(sender).spawnText(same(friend), eq(92), any(), any(),
                eq(title.append(Component.text("◆ 48 blocks", NamedTextColor.AQUA))), anyInt(), anyFloat(), anyFloat(), any());
        assertEquals("North gate", pins.destination(friend).caption());
        command(player, "stop");
        command(friend, "status");
        verify(friend).sendMessage(title.append(status("Copied marker · 30s left ", "S · 48 blocks")));
        components.verify(() -> ItemComponents.customName(tag));
        verify(tag, never()).setAmount(anyInt());
        pins.onSneak(sneak);
        assertNull(pins.destination(player).caption());
        assertEquals("North gate", pins.destination(friend).caption());
    }

    @Test
    void captionsIgnoreConcealedUnnamedAndEmptyTagsAndTruncateAtUnicodeBoundaries() {
        assertNull(SpyglassPins.caption(tag));
        components.verifyNoInteractions();
        when(tag.getType()).thenReturn(Material.NAME_TAG);
        components.when(() -> ItemComponents.hidesName(tag)).thenReturn(true, false);
        assertNull(SpyglassPins.caption(tag));
        components.verify(() -> ItemComponents.customName(tag), never());
        assertNull(SpyglassPins.caption(tag));
        var name = "x".repeat(23) + "🌲";
        components.when(() -> ItemComponents.customName(tag)).thenReturn(Component.text("\u202e \n\t§\u00a0"),
                Component.text(name), Component.text(name + "extra"));
        assertNull(SpyglassPins.caption(tag));
        assertEquals(name, SpyglassPins.caption(tag));
        assertEquals(name + "…", SpyglassPins.caption(tag));
    }

    @Test
    void personalStatusUsesTheMarkedBlockAndRefreshKeepsTheOriginalExpiry() {
        var personal = new SpyglassPins(sender, false, null);
        when(player.getLocation()).thenReturn(new Location(world, 4, 63, 2), new Location(world, 8, 65, 48));
        personal.onSneak(sneak);
        clearInvocations(sender);
        personal.command(player, "lv", new String[]{"pin", "STATUS"});
        verify(player).sendMessage(status("Private marker · 30s left ", "S · 46 blocks · 2 above"));
        for (int i = 0; i < 595; i += SpyglassPins.PERIOD) personal.refresh();
        eye.setX(8);
        eye.setY(66.6);
        eye.setZ(48);
        personal.command(player, "lv", new String[]{"pin", "status"});
        verify(player).sendMessage(status("Private marker · 1s left ", "W · 4 blocks"));
        verifyNoInteractions(sender);
        personal.refresh();
        verify(sender).destroy(player, 91);
        personal.command(player, "lv", new String[]{"pin", "status"});
        verify(player).sendMessage(Component.text("No active marker. Press sneak while zoomed with a spyglass.", NamedTextColor.GRAY));
        verify(player, times(2)).getLocation();
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    private static Component status(String state, String bearing) {
        return Component.text(state, NamedTextColor.AQUA)
                .append(Component.text("[Refresh]", NamedTextColor.GOLD).clickEvent(ClickEvent.runCommand("/lv pin status")))
                .appendNewline().append(Component.text(bearing, NamedTextColor.GREEN));
    }

    @Test
    void statusKeepsTheTwoPlayersBearingsAndSharingStatesSeparate() {
        nearby();
        when(player.getLocation()).thenReturn(new Location(world, 4, 65, 2));
        when(friend.getLocation()).thenReturn(new Location(world, 4, 63, 0));
        pins.onSneak(sneak);
        command(player, "share");
        command(friend, "copy");
        command(player, "status");
        verify(player).sendMessage(status("Shared marker · 30s left ", "S · 46 blocks"));
        command(player, "stop");
        command(friend, "status");
        verify(friend).sendMessage(status("Copied marker · 30s left ", "S · 48 blocks · 2 above"));
        command(player, "status");
        verify(player).sendMessage(status("Private marker · 30s left ", "S · 46 blocks"));
        verify(sender, times(2)).nextEntityId();
        verify(sender, never()).destroy(any(), anyInt());
    }

    @Test
    void statusHidesAnUnsentDestinationBeforeTheNextRefresh() {
        pins.onSneak(sneak);
        when(player.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
        command(player, "status");
        verify(player).sendMessage(Component.text("No active marker. Press sneak while zoomed with a spyglass.", NamedTextColor.GRAY));
        verify(player, never()).getLocation();
    }

    @Test
    void instantRespawnCannotCarryAnOfferAcrossDeath() {
        nearby();
        pins.onSneak(sneak);
        command(player, "share");
        var death = mock(PlayerDeathEvent.class);
        when(death.getEntity()).thenReturn(player);
        pins.onDeath(death);
        command(friend, "copy");
        pins.refresh();
        verify(sender).destroy(player, 91);
        verify(sender).nextEntityId();
    }

    @Test
    void explicitCopyUsesTheSameFaceAndDeadlineButMeasuresFromTheOtherPlayersEyes() {
        nearby();
        pins.onSneak(sneak);
        command(friend, "copy");
        verify(sender).nextEntityId();
        for (int tick = SpyglassPins.PERIOD; tick < 600; tick += SpyglassPins.PERIOD) pins.refresh();
        command(player, "SHARE");
        verify(player).sendMessage(argThat((Component text) -> text.children().stream()
                .anyMatch(part -> ClickEvent.runCommand("/lv pin stop").equals(part.clickEvent()))));
        verify(sender).nextEntityId();
        command(friend, "COPY");
        assertEquals(new Location(world, 4, 65, 48), pins.destination(friend).block());
        verify(sender).spawnText(same(friend), eq(92), any(), eq(new Location(world, 4, 65, 47.9)),
                eq(Component.text("◆ 48 blocks", NamedTextColor.AQUA)), anyInt(), anyFloat(), anyFloat(), any());
        command(player, "stop");
        command(friend, "stop");
        command(friend, "share");
        verify(friend).sendMessage(Component.text("Mark a spot yourself with a spyglass first.", NamedTextColor.GRAY));
        command(friend, "copy");
        verify(sender, times(2)).nextEntityId();
        verify(sender, never()).destroy(any(), anyInt());
        pins.refresh();
        verify(sender).destroy(player, 91);
        verify(sender).destroy(friend, 92);
        assertNull(pins.destination(friend));
    }

    @ParameterizedTest
    @ValueSource(strings = {"wall", "far", "untracked", "vanished", "hidden recipient", "invisible", "spectator",
            "inactive", "hidden", "unsent", "arrived", "reset", "stopped", "cleared", "replaced", "private again"})
    void anUnavailableOfferLeavesMyOwnMarkerAlone(String reason) {
        nearby();
        when(friend.hasActiveItem()).thenReturn(true);
        when(friend.getActiveItem()).thenReturn(glass);
        var inventory = mock(PlayerInventory.class);
        when(friend.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(tag);
        pins.onSneak(new PlayerToggleSneakEvent(friend, true));
        pins.onSneak(sneak);
        command(player, "share");
        switch (reason) {
            case "wall" -> doReturn(new RayTraceResult(new Vector(4, 65, 1), target, BlockFace.NORTH))
                    .when(world).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
            case "far" -> eye.setZ(5.01);
            case "untracked" -> when(player.isTrackedBy(friend)).thenReturn(false);
            case "vanished" -> when(friend.canSee((Entity) player)).thenReturn(false);
            case "hidden recipient" -> when(player.canSee(friend)).thenReturn(false);
            case "invisible" -> when(player.isInvisible()).thenReturn(true);
            case "spectator" -> when(friend.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "inactive" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "hidden" -> HologramGroup.GLOBAL.setHidden(friend, true);
            case "unsent" -> when(friend.isChunkSent(Chunk.getChunkKey(0, 3))).thenReturn(false);
            case "arrived" -> {
                eye.setZ(47);
                when(friend.getEyeLocation()).thenReturn(new Location(world, 4, 65, 43));
            }
            case "reset" -> pins.forgetViewer(id);
            case "stopped" -> command(player, "stop");
            case "cleared" -> command(player, "clear");
            case "replaced" -> pins.onSneak(sneak);
            case "private again" -> {
                when(player.isInvisible()).thenReturn(true, false);
                pins.refresh();
            }
        }
        clearInvocations(sender);
        command(friend, "copy");
        verifyNoInteractions(sender);
        command(friend, "clear");
        verify(sender).destroy(friend, 91);
    }

    @Test
    void malformedCallsAndDisabledSharingNeverExposeOrRemovePersonalMarkers() {
        nearby();
        pins.onSneak(sneak);
        pins.command(player, "lv", new String[]{"pin", "share", "other"});
        command(player, "unknown");
        command(friend, "copy");
        verify(sender).nextEntityId();
        var personal = new SpyglassPins(sender, false, null);
        personal.onSneak(sneak);
        personal.command(player, "lv", new String[]{"pin", "share"});
        personal.command(friend, "lv", new String[]{"pin", "copy"});
        verify(sender, times(2)).nextEntityId();
        verify(sender, never()).destroy(any(), anyInt());
        personal.command(player, "lv", new String[]{"pin", "clear"});
        verify(sender).destroy(player, 92);
    }
}
