package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.saboooor.lumiview.TimeTrial.Mode;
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
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class TimeTrialTest extends ItemComponentFixture {
    private final PacketHolograms.Sender sender = mock(PacketHolograms.Sender.class);
    private final ActivityLabels labels = new ActivityLabels(null, sender);
    private final World world = mock(World.class);
    private final Location first = new Location(world, -5, 64, 4);
    private final Location last = new Location(world, 20, 64, 4);
    private final Location feet = first.clone().add(.5, 1, .5);
    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        var worldId = UUID.randomUUID();
        when(world.getUID()).thenReturn(worldId);
        bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenAnswer(c -> feet.clone());
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        var empty = mock(ItemStack.class);
        when(inventory.getItemInOffHand()).thenReturn(empty);
        when(empty.isEmpty()).thenReturn(true);
        when(empty.getType()).thenReturn(Material.AIR);
        when(sender.nextEntityId()).thenReturn(31, 32, 33, 34);
    }

    @AfterEach
    void reset() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void mark() {
        labels.measure(player, first, first);
        labels.measure(player, last, last);
    }

    private void advance(int ticks) {
        for (int i = 0; i < ticks; i += 2) labels.refresh();
    }

    private String start() {
        return plain.serialize(labels.timeMeasurement(player, "lv", Mode.SOLO));
    }

    private Player guest() {
        var friend = mock(Player.class);
        var friendId = UUID.randomUUID();
        when(friend.getUniqueId()).thenReturn(friendId);
        bukkit.when(() -> Bukkit.getPlayer(friendId)).thenReturn(friend);
        when(friend.getLocation()).thenAnswer(c -> feet.clone());
        when(friend.getWorld()).thenReturn(world);
        when(friend.getEyeLocation()).thenAnswer(c -> feet.clone().add(0, 1.6, 0));
        when(friend.isChunkSent(anyLong())).thenReturn(true);
        when(friend.isTrackedBy(player)).thenReturn(true);
        when(player.isTrackedBy(friend)).thenReturn(true);
        when(friend.canSee((Entity) player)).thenReturn(true);
        when(friend.canSee(player)).thenReturn(true);
        when(player.canSee(friend)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(5.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(player) ? new RayTraceResult(feet.toVector().add(new Vector(0, 1.6, 1)), player) : null;
                });
        return friend;
    }

    private Component add(Player builder, int x, int z) {
        aimAt(builder, x, z);
        return labels.editMeasurement(builder, "lv", "checkpoint");
    }

    private void aimAt(Player builder, int x, int z) {
        var mark = new Location(world, x, 64, z);
        var block = mock(org.bukkit.block.Block.class);
        when(block.getLocation()).thenAnswer(call -> mark.clone());
        when(block.getX()).thenReturn(x);
        when(block.getZ()).thenReturn(z);
        when(builder.getEyeLocation()).thenReturn(new Location(world, x + .5, 66, z - 3));
        when(world.rayTrace(any(), any(), eq(12d), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any()))
                .thenReturn(new RayTraceResult(mark.toVector(), block, org.bukkit.block.BlockFace.NORTH));
    }

    private void openSite() {
        var border = mock(org.bukkit.WorldBorder.class);
        when(world.getWorldBorder()).thenReturn(border);
        when(border.isInside(any())).thenReturn(true);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
    }

    private String move() {
        return plain.serialize(labels.editMeasurement(player, "lv", "move"));
    }

    @Test
    void movingTheCourseTranslatesEverySplitAndResetsBestsWithoutExtendingIt() {
        openSite();
        mark();
        for (int x : List.of(0, 5, 10, 15)) add(player, x, 4);
        assertTrue(run(player, false, 2).startsWith("Finish"));
        aimAt(player, -5, 4);
        assertTrue(move().contains("already"));
        feet.setX(-4.5);
        assertTrue(start().contains("Your best"));
        assertTrue(move().contains("Finish or cancel"));
        labels.stopTrial(player);
        aimAt(player, 10, -13);
        String reply = move();
        assertTrue(reply.contains("Measurement moved.") && reply.contains("X 26 · Y 1 · Z 1"), reply);
        assertTrue(start().contains("10, 64, -13"));
        feet.set(10.5, 65, -12.5);
        String countdown = start();
        assertTrue(countdown.contains("4 orange checkpoints"));
        assertFalse(countdown.contains("Your best"));
        clearInvocations(player);
        advance(60);
        feet.setX(35.5);
        advance(2);
        verify(player).sendMessage(argThat((Component c) -> plain.serialize(c).startsWith("Finish · 0.1s")));
        advance(1200 - 124);
        assertNull(labels.lastSize(player));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void aMoveRespectsSharingAimAndBothBordersEvenForAnOutlyingCheckpoint() {
        openSite();
        assertTrue(move().contains("Mark a start"));
        mark();
        add(player, 3, 20);
        labels.shareMeasurement(player, "lv", true);
        assertTrue(move().contains("measure stop"));
        labels.shareMeasurement(player, "lv", false);
        aimAt(player, 3, 0);
        when(player.isChunkSent(anyLong())).thenReturn(false);
        assertTrue(move().contains("Aim at"));
        when(player.isChunkSent(anyLong())).thenReturn(true);
        var personal = mock(org.bukkit.WorldBorder.class);
        when(player.getWorldBorder()).thenReturn(personal);
        when(personal.isInside(any())).thenAnswer(c -> c.<Location>getArgument(0).getZ() < 16);
        assertTrue(move().contains("unchanged"));
        when(player.getWorldBorder()).thenReturn(null);
        when(world.getWorldBorder().isInside(any())).thenAnswer(c -> c.<Location>getArgument(0).getX() < 28);
        assertTrue(move().contains("unchanged"));
        assertTrue(start().contains("1 orange checkpoint"));
        verify(player).sendActionBar(Component.text("Ready · 3", NamedTextColor.GOLD));
    }

    @Test
    void movesCheckHeightOnBothEndsAndPreserveTheNextSelection() {
        openSite();
        var top = last.clone().add(0, 16, 0);
        labels.measure(player, first, first);
        labels.measure(player, top, top);
        labels.measure(player, last, last);
        aimAt(player, -9, 7);
        when(world.getMaxHeight()).thenReturn(80);
        assertTrue(move().contains("unchanged"));
        when(world.getMaxHeight()).thenReturn(81);
        assertTrue(move().contains("moved"));
        assertEquals(new BlockMeasurements.Size(26, 17, 1), labels.lastSize(player));
        labels.measure(player, top, top);
        assertEquals(new BlockMeasurements.Size(1, 17, 1), labels.lastSize(player));
    }

    @Test
    void rotatingTheCourseAnchorsTheStartAndTurnsTheOrderedGatesWithTheFinish() {
        openSite();
        mark();
        for (int x : List.of(0, 5, 10, 15)) add(player, x, 4);
        var reply = labels.editMeasurement(player, "lumiview", "rotate");
        assertTrue(plain.serialize(reply).contains("Turned right"));
        assertEquals(new BlockMeasurements.Size(1, 1, 26), labels.lastSize(player));
        assertEquals(List.of("rotate left", "rotate right", "mirror x", "mirror z").stream()
                .map(mode -> ClickEvent.runCommand("/lumiview measure " + mode)).toList(),
                reply.children().getLast().children().stream().map(Component::clickEvent)
                        .filter(java.util.Objects::nonNull).toList());
        assertTrue(start().contains("4 orange checkpoints"));
        advance(60);
        feet.setZ(29.5);
        advance(2);
        verify(player).sendMessage(argThat((Component c) -> plain.serialize(c).startsWith("Finish · 0.1s")));
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "mirror")).contains("in place"));
        feet.setZ(4.5);
        assertTrue(start().contains("Your best"));
        labels.stopTrial(player);
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "z")).contains("Flipped"));
        assertFalse(start().contains("Your best"));
        advance(60);
        feet.setZ(-20.5);
        advance(2);
        verify(player, times(2)).sendMessage(any(Component.class));
    }

    @Test
    void turningJustTheCheckpointsIsAnEditAndAllMarksMustFit() {
        openSite();
        mark();
        add(player, 8, 12);
        var border = world.getWorldBorder();
        when(border.isInside(any())).thenAnswer(c -> c.<Location>getArgument(0).getZ() >= 0);
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "z")).contains("unchanged"));
        doReturn(true).when(border).isInside(any());
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "z")).contains("Flipped"));
        assertTrue(start().contains("1 orange checkpoint"));
        advance(60);
        feet.set(8.5, 65, -3.5);
        advance(2);
        feet.set(20.5, 65, 4.5);
        advance(2);
        verify(player).sendMessage(argThat((Component c) -> plain.serialize(c).startsWith("Finish · 0.2s")));
    }

    @Test
    void reversingSwapsTheEndsAndAllCheckpointCrossingsBeforeASecondRun() {
        openSite();
        mark();
        clock(player);
        for (int x : List.of(0, 5, 10, 15)) add(player, x, 4);
        assertTrue(run(player, false, 2).startsWith("Finish"));
        var preview = labels.recallMeasurement(player, "alias");
        assertTrue(preview.children().stream().anyMatch(child ->
                ClickEvent.runCommand("/alias measure reverse").equals(child.clickEvent()) && child.hoverEvent() != null));
        String reverse = plain.serialize(labels.editMeasurement(player, "alias", "reverse"));
        assertTrue(reverse.contains("Route reversed.") && reverse.contains("→ 1 · W · 5 blocks"), reverse);
        var countdown = start();
        assertTrue(countdown.contains("4 orange checkpoints") && !countdown.contains("Your best"));
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("[Reverse]"));
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "reverse")).contains("Finish or cancel"));
        clearInvocations(player);
        advance(60);
        feet.setX(-4.5);
        advance(2);
        verify(player).sendMessage(argThat((Component c) -> plain.serialize(c).startsWith("Finish · 0.1s")));
        labels.shareMeasurement(player, "lv", true);
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "reverse")).contains("measure stop"));
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("[Reverse]"));
        var friend = guest();
        clock(friend);
        assertFalse(plain.serialize(labels.viewMeasurement(friend, "lv")).contains("[Reverse]"));
    }

    @Test
    void reversingAnAngledWireShowsTheOtherBendAndReturnsToTheOriginalPlan() {
        openSite();
        var dust = player.getInventory().getItemInOffHand();
        when(dust.getType()).thenReturn(Material.REDSTONE);
        labels.measure(player, first, first);
        var end = last.clone().add(0, 0, 10);
        labels.measure(player, end, end);
        var plan = labels.recallMeasurement(player, "lv");
        assertTrue(plain.serialize(plan).contains("east then south"));
        assertTrue(plain.serialize(plan).contains("[Reverse]"));
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "reverse")).contains("west then north"));
        labels.editMeasurement(player, "lv", "reverse");
        assertEquals(plan, labels.recallMeasurement(player, "lv"));
        labels.measure(player, first, first);
        labels.measure(player, first, first);
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "reverse")).contains("the same"));
        assertFalse(plain.serialize(labels.recallMeasurement(player, "lv")).contains("[Reverse]"));
    }

    @Test
    void theCountdownTakesOverFromLiveCompassCuesAndKeepsPriority() {
        mark();
        var signal = new CompassGuide.Signal(Material.RECOVERY_COMPASS, false, "Last death", last);
        labels.toggleGuide(player, signal, null);
        assertTrue(start().contains("Stay in aqua"));
        labels.toggleGuide(player, signal, null);
        advance(10);
        labels.stopTrial(player);
        advance(10);
        verify(player, times(1)).sendActionBar(argThat((Component c) -> plain.serialize(c).startsWith("Last death")));
        verify(player, never()).sendActionBar(argThat((Component c) -> plain.serialize(c).contains("guide off")));
    }

    @Test
    void reversingClockAndStringAppendsAPointWithoutReplacingTheFinishOrUsingTheItems() {
        mark();
        var clock = mock(ItemStack.class);
        var string = mock(ItemStack.class);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(string.getType()).thenReturn(Material.STRING);
        var inventory = player.getInventory();
        when(inventory.getItemInMainHand()).thenReturn(clock);
        when(inventory.getItemInOffHand()).thenReturn(string);
        var listener = new SneakInspections(List.of(new BlockMeasurements(labels, true)));
        var press = new PlayerToggleSneakEvent(player, true);
        aimAt(player, 5, 4);
        listener.onSneak(press);
        when(player.hasPermission("lumiview.toggle")).thenReturn(true);
        when(player.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
        listener.onSneak(press);
        components.when(() -> ItemComponents.hidesName(string)).thenReturn(true, false);
        listener.onSneak(press);
        verify(player, never()).sendMessage(any(Component.class));
        listener.onSneak(press);
        var message = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(message.capture());
        assertTrue(plain.serialize(message.getValue()).contains("1/4"));
        assertEquals(ClickEvent.runCommand("/lumiview measure checkpoint undo"),
                message.getValue().children().getLast().clickEvent());
        assertFalse(press.isCancelled());
        verify(string, never()).setAmount(anyInt());
        verify(clock, never()).setAmount(anyInt());
        assertEquals("Finish · 0.2s [Copy splits] [Again]", run(player, false, 4));
    }

    @Test
    void aimingTheClockAtAnAnimalNeverMarksTheBlockBehindIt() {
        mark();
        aimAt(player, 5, 4);
        var horse = mock(org.bukkit.entity.Horse.class);
        when(horse.isTrackedBy(player)).thenReturn(true);
        when(player.canSee((Entity) horse)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(12d), any(), eq(false), eq(0d), any())).thenAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(6);
            assertTrue(filter.test(horse));
            return new RayTraceResult(new Vector(5, 66, 3), horse);
        });
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "checkpoint")).contains("Aim at a floor"));
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "undo")).contains("No checkpoints"));
    }

    @Test
    void editingOnlyTouchesTheOwnersCourseAndKeepsItsOriginalDeadline() {
        assertTrue(plain.serialize(add(player, 0, 4)).contains("Mark a start"));
        mark();
        assertTrue(plain.serialize(add(player, -1, 4)).contains("5 blocks"));
        assertTrue(plain.serialize(add(player, 17, 4)).contains("5 blocks"));
        when(player.isChunkSent(anyLong())).thenReturn(false);
        assertTrue(plain.serialize(add(player, 0, 4)).contains("Aim at"));
        when(player.isChunkSent(anyLong())).thenReturn(true);
        var receipt = add(player, 0, 4);
        assertEquals(ClickEvent.runCommand("/lv measure checkpoint undo"), receipt.children().getLast().clickEvent());
        assertTrue(plain.serialize(add(player, 3, 4)).contains("5 blocks"));
        for (int x : List.of(5, 10, 15)) assertTrue(plain.serialize(add(player, x, 4)).contains("Checkpoints ·"));
        assertTrue(plain.serialize(add(player, 25, 4)).contains("Four checkpoints"));
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "undo")).contains("3/4"));
        labels.shareMeasurement(player, "lv", true);
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "clear")).contains("measure stop"));
        labels.shareMeasurement(player, "lv", false);
        assertTrue(start().contains("3 orange checkpoints"));
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "clear")).contains("Finish or cancel"));
        labels.stopTrial(player);
        advance(1100);
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "clear")).contains("cleared"));
        assertTrue(plain.serialize(labels.editMeasurement(player, "lv", "undo")).contains("No checkpoints"));
        assertTrue(plain.serialize(add(player, 10, 4)).contains("1/4"));
        advance(100);
        assertTrue(start().contains("Mark a start"));
    }

    @Test
    void returningToAquaRequiresOrangeAgainAndShowsOnlyTheNextDestination() {
        mark();
        add(player, 0, 14);
        add(player, 10, 14);
        clock(player);
        String route = plain.serialize(labels.recallMeasurement(player, "lv"));
        assertTrue(route.contains("→ 1 · SE · 11 blocks"));
        assertTrue(route.contains("→ 2 · E · 10 blocks"));
        assertTrue(route.contains("→ Finish · NE · 14 blocks"));
        assertTrue(plain.serialize(labels.timeMeasurement(player, "lv", Mode.SOLO, true)).contains("Retrace"));
        advance(60);
        feet.setX(20);
        advance(10);
        verify(player).sendActionBar(argThat((Component c) -> plain.serialize(c).startsWith("Orange 1 · ")));
        feet.set(10, 65, 14);
        advance(2);
        feet.setX(0);
        advance(2);
        feet.set(20, 65, 4);
        advance(2);
        verify(player, never()).sendMessage(any(Component.class));
        feet.set(10, 65, 14);
        advance(2);
        feet.set(20, 65, 4);
        advance(2);
        verify(player).sendActionBar(argThat((Component c) -> plain.serialize(c).startsWith("Turn · 1.0s")));
        feet.setX(-5);
        advance(10);
        verify(player).sendActionBar(argThat((Component c) -> plain.serialize(c).startsWith("Orange 2 · ")));
        verify(player, never()).sendMessage(any(Component.class));
        feet.set(10, 65, 14);
        advance(2);
        feet.setX(0);
        advance(2);
        feet.set(-5, 65, 4);
        advance(2);
        verify(player).sendMessage(argThat((Component c) -> plain.serialize(c).contains("Finish · 1.8s · Out 1.0s · Back 0.8s")));
    }

    @Test
    void lapReportsKeepCumulativeTimesForEveryCrossingEvenAtTheSameTick() {
        var best = new TrialTime(240, 120, List.of(60L, 80L, 180L, 200L));
        var lap = new TrialTime(238, 140, List.of(58L, 58L, 180L, 230L));
        var report = lap.report(Component.empty(), best);
        assertTrue(plain.serialize(report).contains("New best by 0.1s"));
        String card = "#1 2.9s -0.1s\n#2 2.9s -1.1s\nTurn 7.0s +1.0s\nR2 9.0s =\nR1 11.5s +1.5s\nEnd 11.9s -0.1s";
        assertEquals(ClickEvent.copyToClipboard(card), report.children().getLast().clickEvent());
        assertEquals(ClickEvent.copyToClipboard(card), lap.compare(best).children().getLast().clickEvent());
        assertEquals(" · On pace", plain.serialize(best.pace(2, 180)));
        assertEquals(" · 1.5s behind", plain.serialize(best.pace(3, 230)));
        assertEquals(" · 1.1s ahead", plain.serialize(best.pace(1, 58)));
    }

    @Test
    void aFasterCheckpointOnlyBecomesTheReferenceIfTheWholeRunIsFaster() {
        mark();
        add(player, 5, 4);
        for (int attempt = 0; attempt < 3; attempt++) {
            feet.setX(-4.5);
            start();
            clearInvocations(player);
            int firstLeg = attempt == 0 ? 20 : 10;
            advance(60 + firstLeg - 2);
            feet.setX(5.5);
            advance(2);
            if (attempt > 0) {
                verify(player).sendActionBar(argThat((Component c) -> plain.serialize(c).contains("0.5s ahead")));
            }
            advance(attempt == 1 ? 48 : 18);
            feet.setX(20.5);
            advance(2);
            var result = ArgumentCaptor.forClass(Component.class);
            verify(player).sendMessage(result.capture());
            String expected = switch (attempt) {
                case 0 -> "#1 1.0s\nEnd 2.0s";
                case 1 -> "#1 0.5s -0.5s\nEnd 3.0s +1.0s";
                default -> "#1 0.5s -0.5s\nEnd 1.5s -0.5s";
            };
            assertTrue(result.getValue().children().stream().anyMatch(c ->
                    ClickEvent.copyToClipboard(expected).equals(c.clickEvent())));
        }
    }

    @Test
    void oneSampleCanCrossAllFourMarksAndTheFinishButOnlyInOrder() {
        mark();
        for (int x : List.of(0, 5, 10, 15)) add(player, x, 4);
        assertEquals("Finish · 0.1s [Copy splits] [Again]", run(player, false, 2));
        feet.setX(-4.5);
        assertTrue(start().contains("Your best"));
        labels.stopTrial(player);
        labels.editMeasurement(player, "lv", "clear");
        add(player, 10, 4);
        add(player, 0, 4);
        assertFalse(start().contains("Your best"));
        clearInvocations(player);
        advance(60);
        feet.setX(24);
        advance(2);
        verify(player, never()).sendMessage(any(Component.class));
        feet.setX(-4);
        advance(2);
        verify(player, never()).sendMessage(any(Component.class));
        feet.setX(24);
        advance(2);
        verify(player).sendMessage(argThat((Component c) -> plain.serialize(c).equals("Finish · 0.3s [Copy splits] [Again]")));
    }

    @Test
    void sharedRunnersUseTheSameCheckpointsAndTheirOwnProgress() {
        mark();
        add(player, 10, 14);
        labels.shareMeasurement(player, "lv", true);
        var friend = guest();
        clock(friend);
        assertTrue(plain.serialize(labels.viewMeasurement(friend, "lv")).contains("→ 1 · SE"));
        assertTrue(plain.serialize(labels.timeMeasurement(player, "lv", Mode.HOST)).contains("1 orange checkpoint"));
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "lv", Mode.JOIN)).contains("1 orange checkpoint"));
        var otherFeet = feet.clone();
        when(friend.getLocation()).thenAnswer(call -> otherFeet.clone());
        advance(300);
        feet.set(10, 65, 14);
        otherFeet.setX(20);
        advance(2);
        feet.set(20, 65, 4);
        advance(2);
        verify(player).sendMessage(argThat((Component c) -> plain.serialize(c).startsWith("Finish · 0.2s")));
        verify(friend, never()).sendMessage(any(Component.class));
        labels.shareMeasurement(player, "lv", false);
        advance(2);
        verify(friend).sendActionBar(Component.text("Time trial cancelled · Sharing ended", NamedTextColor.GRAY));
    }

    private static boolean crosses(BoundingBox box, Vector from, Vector to) {
        return TimeTrial.entry(box, from, to) >= 0;
    }

    @Test
    void onlyAnOptedInCourseCanBeRunAndStartInstructionsOmitTheBuildersCoordinates() {
        mark();
        var friend = guest();
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "lv", Mode.GUEST)).contains("Aim at a player"));
        labels.shareMeasurement(player, "lv", true);
        feet.setX(10);
        var text = labels.timeMeasurement(friend, "alias", Mode.GUEST);
        assertEquals("Stand in the aqua start and aim at the builder. [Start]", plain.serialize(text));
        assertEquals(ClickEvent.runCommand("/alias measure view time"), text.children().getLast().clickEvent());
        when(player.isTrackedBy(friend)).thenReturn(false);
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "alias", Mode.GUEST)).contains("Aim at a player"));
    }

    @Test
    void aSharedRunCanLeaveTrackingRangeAndHasPrivateResultsAndItsOwnRetryButton() {
        mark();
        labels.shareMeasurement(player, "lv", true);
        var friend = guest();
        clearInvocations(player);
        var text = labels.timeMeasurement(friend, "alias", Mode.GUEST);
        assertEquals(ClickEvent.runCommand("/alias measure time stop"), text.children().getLast().clickEvent());
        labels.shareMeasurement(player, "lv", true);
        advance(60);
        when(player.isTrackedBy(friend)).thenReturn(false);
        when(friend.isTrackedBy(player)).thenReturn(false);
        feet.setX(22);
        advance(4);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(friend).sendMessage(result.capture());
        assertEquals("Finish · 0.1s [Compare] [Again]", plain.serialize(result.getValue()));
        assertEquals(ClickEvent.runCommand("/alias measure view time"), result.getValue().children().getLast().clickEvent());
        verify(friend, times(1)).getEyeLocation();
        verify(friend, never()).getInventory();
        verify(player, never()).getInventory();
        verify(player, never()).sendMessage(any(Component.class));
        verify(player, never()).sendActionBar(any(Component.class));
        assertNull(labels.lastSize(friend));
    }

    @Test
    void stoppingOneRunPreservesBothPlayersMarksAndTheOtherRun() {
        mark();
        labels.shareMeasurement(player, "lv", true);
        var friend = guest();
        var supplies = player.getInventory();
        when(friend.getInventory()).thenReturn(supplies);
        labels.measure(friend, last, last);
        labels.measure(friend, last, last);
        var own = labels.lastSize(friend);
        assertNotNull(own);
        labels.measure(friend, first, first);
        assertTrue(start().contains("Stay in aqua"));
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "lv", Mode.GUEST)).contains("Stay in aqua"));
        assertEquals("Time trial cancelled.", plain.serialize(labels.stopTrial(friend)));
        assertEquals(own, labels.lastSize(friend));
        labels.measure(friend, last, last);
        assertEquals(labels.lastSize(player), labels.lastSize(friend));
        labels.shareMeasurement(player, "lv", false);
        advance(60);
        feet.setX(21);
        advance(2);
        verify(player).sendActionBar(Component.text("Finish · 0.1s", NamedTextColor.GREEN));
        verify(friend, never()).sendMessage(any(Component.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"stop", "reshare", "clear", "replace", "offline", "death", "spectator", "hide",
            "runnerHidden", "ownerHidden", "world", "invisible", "runnerInvisible", "forget"})
    void guestAccessIsRecheckedBeforeGivingAFinish(String reason) {
        mark();
        labels.shareMeasurement(player, "lv", true);
        var friend = guest();
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "lv", Mode.GUEST)).contains("Stay in aqua"));
        advance(60);
        switch (reason) {
            case "stop" -> labels.shareMeasurement(player, "lv", false);
            case "reshare" -> {
                labels.shareMeasurement(player, "lv", false);
                labels.shareMeasurement(player, "lv", true);
            }
            case "clear" -> labels.clearMeasurement(player);
            case "replace" -> mark();
            case "offline" -> bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(null);
            case "death" -> when(player.isDead()).thenReturn(true);
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "hide" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "runnerHidden" -> when(player.canSee(friend)).thenReturn(false);
            case "ownerHidden" -> when(friend.canSee(player)).thenReturn(false);
            case "world" -> when(player.getWorld()).thenReturn(mock(World.class));
            case "invisible" -> when(player.isInvisible()).thenReturn(true);
            case "runnerInvisible" -> when(friend.isInvisible()).thenReturn(true);
            case "forget" -> labels.forgetViewer(id);
            default -> fail(reason);
        }
        feet.setX(20.5);
        advance(4);
        verify(friend).sendActionBar(Component.text("Time trial cancelled · Sharing ended", NamedTextColor.GRAY));
        verify(friend, never()).sendMessage(any(Component.class));
        assertEquals("No active time trial.", plain.serialize(labels.stopTrial(friend)));
    }

    private void clock(Player runner) {
        var clock = mock(ItemStack.class);
        when(clock.getType()).thenReturn(Material.CLOCK);
        var inventory = mock(PlayerInventory.class);
        when(runner.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(clock);
    }

    private Player finishTogether() {
        mark();
        var friend = guest();
        when(player.isOnline()).thenReturn(true);
        when(friend.isOnline()).thenReturn(true);
        labels.shareMeasurement(player, "lv", true);
        run(player, false, 58);
        run(friend, true, 66);
        clearInvocations(player, friend);
        return friend;
    }

    private MockedStatic<Sightline> faceEachOther(Player friend) {
        var sight = mockStatic(Sightline.class);
        sight.when(() -> Sightline.visiblePlayer(any())).thenCallRealMethod();
        sight.when(() -> Sightline.sharingPartner(player)).thenReturn(friend);
        sight.when(() -> Sightline.sharingPartner(friend)).thenReturn(player);
        return sight;
    }

    @Test
    void bothRunnersNeedToChooseEachOtherAndReceiveOppositeGaps() {
        var friend = finishTogether();
        try (var sight = faceEachOther(friend)) {
            labels.comparisons.command(friend, "alias", false);
            var sent = ArgumentCaptor.forClass(Component.class);
            verify(friend).sendMessage(sent.capture());
            assertFalse(plain.serialize(sent.getValue()).contains("2.9s"));
            assertEquals(ClickEvent.runCommand("/alias measure compare stop"),
                    sent.getValue().children().getLast().clickEvent());
            verify(player, never()).sendMessage(any(Component.class));
            advance(298);
            labels.comparisons.command(player, "lv", false);
            verify(player).sendMessage(sent.capture());
            assertEquals("You 2.9s · Them 3.3s · 0.4s ahead", plain.serialize(sent.getValue()));
            verify(friend, times(2)).sendMessage(sent.capture());
            assertEquals("You 3.3s · Them 2.9s · 0.4s behind", plain.serialize(sent.getValue()));
            sight.verify(() -> Sightline.sharingPartner(friend));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "timeout", "restart", "reshare", "dead", "hidden", "forget", "expired"})
    void aPreviousChoiceCannotReleaseTimesAfterAccessOrConsentEnds(String reason) {
        var friend = finishTogether();
        try (var sight = faceEachOther(friend)) {
            labels.comparisons.command(friend, "alias", false);
            sight.verify(() -> Sightline.sharingPartner(friend));
            switch (reason) {
                case "cancel" -> labels.comparisons.command(friend, "lv", true);
                case "timeout" -> advance(300);
                case "restart" -> {
                    feet.setX(-4.5);
                    assertTrue(start().contains("Stay in aqua"));
                }
                case "reshare" -> {
                    labels.shareMeasurement(player, "lv", false);
                    labels.shareMeasurement(player, "lv", true);
                }
                case "dead" -> when(friend.isDead()).thenReturn(true);
                case "hidden" -> when(friend.isInvisible()).thenReturn(true);
                case "forget" -> labels.forgetViewer(friend.getUniqueId());
                case "expired" -> advance(1200);
                default -> fail();
            }
            clearInvocations(player, friend);
            labels.comparisons.command(player, "lv", false);
            verify(friend, never()).sendMessage(any(Component.class));
            verify(player).sendMessage(argThat((Component c) -> !plain.serialize(c).contains("3.3s")));
        }
    }

    @Test
    void aLapNeverComparesAgainstAOneWayTimeOnTheSameCourse() {
        var friend = finishTogether();
        feet.setX(-4.5);
        labels.timeMeasurement(player, "lv", Mode.SOLO, true);
        advance(60);
        feet.setX(21);
        advance(2);
        feet.setX(-4.5);
        advance(2);
        clearInvocations(player, friend);
        try (var sight = faceEachOther(friend)) {
            labels.comparisons.command(friend, "lv", false);
            labels.comparisons.command(player, "lv", false);
            sight.verify(() -> Sightline.sharingPartner(player));
            var response = ArgumentCaptor.forClass(Component.class);
            verify(player).sendMessage(response.capture());
            assertEquals("Finish the same shared course in the same mode to compare.", plain.serialize(response.getValue()));
            verify(friend).sendMessage(response.getValue());
        }
    }

    @Test
    void comparisonsIncludeTheTurnEvenForALapWithoutCheckpoints() {
        var first = new TrialTime(106, 74, List.of());
        var second = new TrialTime(106, 80, List.of());
        var report = first.compare(second);
        assertEquals("You 5.3s · Them 5.3s · Tie [Copy gaps]", plain.serialize(report));
        assertEquals(ClickEvent.copyToClipboard("Turn 3.7s -0.3s\nEnd 5.3s ="), report.children().getLast().clickEvent());
    }

    @Test
    void staggeredGroupJoinsGetTheSameLaunchTickAndPrivateResults() {
        mark();
        var friend = guest();
        var other = guest();
        labels.shareMeasurement(player, "lv", true);
        var host = labels.timeMeasurement(player, "host", Mode.HOST);
        assertTrue(plain.serialize(host).contains("/host measure view group"));
        verify(player).sendActionBar(Component.text("Ready · 15", NamedTextColor.GOLD));
        advance(122);
        clock(friend);
        var preview = labels.viewMeasurement(friend, "alias");
        assertTrue(preview.children().stream().anyMatch(part ->
                ClickEvent.runCommand("/alias measure view group").equals(part.clickEvent())));
        var join = labels.timeMeasurement(friend, "alias", Mode.JOIN);
        assertTrue(plain.serialize(join).contains("Joined the group countdown"));
        verify(friend).sendActionBar(Component.text("Ready · 9", NamedTextColor.GOLD));
        assertFalse(plain.serialize(labels.viewMeasurement(friend, "alias")).contains("[Join group]"));
        advance(118);
        assertTrue(plain.serialize(labels.timeMeasurement(other, "lv", Mode.JOIN)).contains("Joined"));
        advance(58);
        var go = Component.text("Go!", NamedTextColor.GREEN);
        for (var runner : List.of(player, friend, other)) verify(runner, never()).sendActionBar(go);
        advance(2);
        for (var runner : List.of(player, friend, other)) verify(runner).sendActionBar(go);
        when(friend.getLocation()).thenReturn(last.clone().add(.5, 1, .5));
        advance(6);
        var finish = ArgumentCaptor.forClass(Component.class);
        verify(friend).sendMessage(finish.capture());
        assertEquals("Finish · 0.1s [Compare] [Again]", plain.serialize(finish.getValue()));
        assertEquals(ClickEvent.runCommand("/alias measure view group"), finish.getValue().children().getLast().clickEvent());
        verify(player, never()).sendMessage(any(Component.class));
        verify(other, never()).sendMessage(any(Component.class));
        feet.setX(22);
        advance(2);
        verify(player).sendMessage(finish.capture());
        assertEquals("Finish · 0.4s [Compare] [Again]", plain.serialize(finish.getValue()));
        assertEquals(ClickEvent.runCommand("/host measure group"), finish.getValue().children().getLast().clickEvent());
        verify(other).sendMessage(finish.capture());
        assertEquals("Finish · 0.4s [Compare] [Again]", plain.serialize(finish.getValue()));
        assertEquals(ClickEvent.runCommand("/lv measure view group"), finish.getValue().children().getLast().clickEvent());
    }

    @ParameterizedTest
    @ValueSource(strings = {"late", "new-share", "solo", "withdrawn", "different-course"})
    void aGuestCannotJoinAnExpiredOrUnrelatedCountdown(String reason) {
        mark();
        var friend = guest();
        clock(friend);
        assertTrue(plain.serialize(labels.timeMeasurement(player, "lv", Mode.HOST)).contains("measure share"));
        labels.shareMeasurement(player, "lv", true);
        labels.timeMeasurement(player, "lv", reason.equals("solo") ? Mode.SOLO : Mode.HOST);
        switch (reason) {
            case "late" -> advance(242);
            case "new-share" -> {
                labels.shareMeasurement(player, "lv", false);
                labels.shareMeasurement(player, "lv", true);
            }
            case "withdrawn" -> labels.stopTrial(player);
            case "different-course" -> {
                mark();
                labels.shareMeasurement(player, "lv", true);
            }
        }
        assertFalse(plain.serialize(labels.viewMeasurement(friend, "lv")).contains("[Join group]"));
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "lv", Mode.JOIN)).contains("at least 3s left"));
        assertEquals("No active time trial.", plain.serialize(labels.stopTrial(friend)));
        verify(friend, never()).sendActionBar(any(Component.class));
    }

    @Test
    void groupMembersCanStopIndependentlyButGuestsStillNeedAnActiveShare() {
        mark();
        labels.shareMeasurement(player, "lv", true);
        var friend = guest();
        labels.timeMeasurement(player, "lv", Mode.HOST);
        labels.timeMeasurement(friend, "lv", Mode.JOIN);
        labels.stopTrial(player);
        advance(300);
        verify(friend).sendActionBar(Component.text("Go!", NamedTextColor.GREEN));
        verify(player, never()).sendActionBar(Component.text("Go!", NamedTextColor.GREEN));
        labels.shareMeasurement(player, "lv", false);
        feet.setX(22);
        advance(2);
        verify(friend).sendActionBar(Component.text("Time trial cancelled · Sharing ended", NamedTextColor.GRAY));
        verify(friend, never()).sendMessage(any(Component.class));
    }

    @Test
    void outAndBackRequiresBothCrossingsAndKeepsSeparateBestsOnTheSameCourse() {
        mark();
        assertTrue(plain.serialize(labels.timeMeasurement(player, "alias", Mode.SOLO, true)).contains("back to aqua"));
        advance(60);
        feet.add(0, 0, 4);
        advance(6);
        feet.subtract(0, 0, 4);
        advance(2);
        verify(player, never()).sendMessage(any(Component.class));
        feet.add(32, 0, 0);
        advance(2);
        verify(player).sendActionBar(Component.text("Turn · 0.5s · Back to aqua", NamedTextColor.GOLD));
        advance(12);
        verify(player).sendActionBar(Component.text("Back to aqua · 1.0s", NamedTextColor.AQUA));
        verify(player, never()).sendMessage(any(Component.class));
        feet.subtract(37, 0, 0);
        advance(2);
        var message = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(message.capture());
        assertEquals("Finish · 1.2s · Out 0.5s · Back 0.7s [Again]", plain.serialize(message.getValue()));
        assertEquals(ClickEvent.runCommand("/alias measure lap"), message.getValue().children().getLast().clickEvent());
        feet.add(5, 0, 0);
        assertFalse(start().contains("Your best"));
        advance(60);
        feet.add(25, 0, 0);
        advance(2);
        feet.subtract(25, 0, 0);
        assertTrue(plain.serialize(labels.timeMeasurement(player, "alias", Mode.SOLO, true)).contains("Your best · 1.2s"));
        advance(60);
        feet.add(25, 0, 0);
        advance(2);
        feet.subtract(25, 0, 0);
        advance(2);
        verify(player, times(3)).sendMessage(message.capture());
        assertEquals("Finish · 0.2s · Out 0.1s · Back 0.1s · New best by 1.0s [Again]", plain.serialize(message.getValue()));
        assertTrue(start().contains("Your best · 0.1s"));
    }

    @Test
    void aReturnLegStillChecksSharedAccessAndNeverPublishesTheSplit() {
        mark();
        var friend = guest();
        labels.shareMeasurement(player, "lv", true);
        var intro = labels.timeMeasurement(friend, "guest", Mode.GUEST, true);
        assertTrue(plain.serialize(intro).contains("back to aqua"));
        advance(60);
        feet.add(25, 0, 0);
        advance(2);
        verify(friend).sendActionBar(Component.text("Turn · 0.1s · Back to aqua", NamedTextColor.GOLD));
        labels.shareMeasurement(player, "lv", false);
        feet.subtract(25, 0, 0);
        advance(2);
        verify(friend).sendActionBar(Component.text("Time trial cancelled · Sharing ended", NamedTextColor.GRAY));
        verify(friend, never()).sendMessage(any(Component.class));
        verify(player, never()).sendActionBar(any(Component.class));
        verify(player, never()).sendMessage(any(Component.class));
        labels.shareMeasurement(player, "lv", true);
        assertFalse(plain.serialize(labels.timeMeasurement(friend, "guest", Mode.GUEST, true)).contains("Your best"));
        advance(60);
        feet.add(25, 0, 0);
        advance(2);
        feet.subtract(25, 0, 0);
        advance(2);
        var done = ArgumentCaptor.forClass(Component.class);
        verify(friend).sendMessage(done.capture());
        assertEquals(ClickEvent.runCommand("/guest measure view lap"), done.getValue().children().getLast().clickEvent());
    }

    @Test
    void groupMembersInheritTheHostsRouteAndRetryWithTheRightCommand() {
        mark();
        var friend = guest();
        labels.shareMeasurement(player, "lv", true);
        var invite = labels.timeMeasurement(player, "host", Mode.HOST, true);
        assertTrue(plain.serialize(invite).contains("measure view group"));
        advance(100);
        var joined = labels.timeMeasurement(friend, "guest", Mode.JOIN);
        assertTrue(plain.serialize(joined).contains("back to aqua"));
        advance(200);
        feet.add(25, 0, 0);
        advance(2);
        verify(player, never()).sendMessage(any(Component.class));
        verify(friend, never()).sendMessage(any(Component.class));
        feet.subtract(25, 0, 0);
        advance(2);
        var finish = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(finish.capture());
        assertEquals(ClickEvent.runCommand("/host measure group lap"), finish.getValue().children().getLast().clickEvent());
        verify(friend).sendMessage(finish.capture());
        assertEquals(ClickEvent.runCommand("/guest measure view group"), finish.getValue().children().getLast().clickEvent());
    }

    @Test
    void anOffhandClockPreviewsBothZonesAndTheDirectionOfTravelBeforeStarting() {
        clock(player);
        last.setY(67);
        mark();
        verify(player, times(24)).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        var preview = labels.recallMeasurement(player, "alias");
        assertTrue(plain.serialize(preview).endsWith("Start → Finish · E · 25 blocks · 3 above [Time run] [Lap]"));
        var course = preview.children().getLast().children().getLast();
        assertTrue(course.children().stream().anyMatch(c -> ClickEvent.runCommand("/alias measure time").equals(c.clickEvent())));
        assertEquals(ClickEvent.runCommand("/alias measure lap"), course.children().getLast().clickEvent());
        assertFalse(plain.serialize(BlockMeasurements.measure(last, first, player)).contains("Time run"));
        assertTrue(plain.serialize(BlockMeasurements.measure(last, first, player)).endsWith("W · 25 blocks · 3 below"));
        assertEquals("No active time trial.", plain.serialize(labels.stopTrial(player)));
        verify(player, never()).sendActionBar(any(Component.class));
    }

    @Test
    void aGuestCanPreviewTheRouteAndMustJoinThroughSharing() {
        mark();
        labels.shareMeasurement(player, "lv", true);
        var friend = guest();
        clock(friend);
        clearInvocations(player);
        var report = labels.viewMeasurement(friend, "alias");
        assertTrue(plain.serialize(report).endsWith("E · 25 blocks [Time run] [Lap]"));
        var course = report.children().getLast().children().getLast();
        assertTrue(course.children().stream().anyMatch(c -> ClickEvent.runCommand("/alias measure view time").equals(c.clickEvent())));
        assertEquals(ClickEvent.runCommand("/alias measure view lap"), course.children().getLast().clickEvent());
        var list = labels.measurementSupplies(friend, "alias", true, new RequestPlan(false, false));
        assertFalse(plain.serialize(list).contains("[Time run]"));
        labels.shareMeasurement(player, "lv", false);
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "alias", Mode.GUEST)).contains("Aim at a player"));
        verify(player, never()).getInventory();
    }

    @Test
    void tooShortACourseHasNoOutlinesOrButton() {
        clock(player);
        last.setX(-1);
        last.setY(84);
        mark();
        var preview = plain.serialize(labels.recallMeasurement(player, "lv"));
        assertTrue(preview.contains("5 blocks apart"));
        assertFalse(preview.contains("Time run"));
        verify(player, never()).spawnParticle(eq(Particle.DUST), any(Location.class), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
    }

    @Test
    void startsOnGoAndTimesAFastFinishBetweenSamplesOnlyOnce() {
        mark();
        var text = labels.timeMeasurement(player, "lv", Mode.SOLO);
        assertEquals(ClickEvent.runCommand("/lv measure time stop"), text.children().getLast().clickEvent());
        assertTrue(start().contains("already active"));
        advance(60);
        verify(player).sendActionBar(Component.text("Ready · 3", NamedTextColor.GOLD));
        verify(player).sendActionBar(Component.text("Ready · 2", NamedTextColor.GOLD));
        verify(player).sendActionBar(Component.text("Ready · 1", NamedTextColor.GOLD));
        verify(player).sendActionBar(Component.text("Go!", NamedTextColor.GREEN));
        feet.setX(18.8);
        advance(42);
        verify(player, never()).sendMessage(any(Component.class));
        feet.setX(22.2);
        advance(20);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(result.capture());
        assertEquals("Finish · 2.2s [Again]", plain.serialize(result.getValue()));
        assertEquals(ClickEvent.runCommand("/lv measure time"), result.getValue().children().getLast().clickEvent());
        assertNotNull(labels.lastSize(player));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    private String run(Player runner, boolean shared, int ticks) {
        feet.setX(-4.5);
        clearInvocations(runner);
        var prompt = plain.serialize(labels.timeMeasurement(runner, "lv", shared ? Mode.GUEST : Mode.SOLO));
        assertTrue(prompt.contains("Stay in aqua"));
        advance(60 + ticks - 2);
        feet.setX(20.5);
        advance(2);
        var chat = ArgumentCaptor.forClass(Component.class);
        verify(runner).sendMessage(chat.capture());
        return plain.serialize(chat.getValue());
    }

    @Test
    void comparesEachFinishToTheFastestAndResetsEvenWhenRemarkingTheSameBlocks() {
        mark();
        assertEquals("Finish · 3.4s [Again]", run(player, false, 68));
        feet.setX(-4.5);
        assertTrue(start().contains("Your best · 3.4s"));
        labels.stopTrial(player);
        assertEquals("Finish · 4.0s · 0.6s behind your best [Again]", run(player, false, 80));
        assertEquals("Finish · 3.4s · Matched your best [Again]", run(player, false, 68));
        assertEquals("Finish · 2.9s · New best by 0.5s [Again]", run(player, false, 58));
        assertEquals("Finish · 3.0s · 0.1s behind your best [Again]", run(player, false, 60));
        mark();
        assertEquals("Finish · 5.0s [Again]", run(player, false, 100));
    }

    @Test
    void eachRunnerHasTheirOwnBestEvenWhenTheBuilderChangesAccessMidRun() {
        mark();
        var friend = guest();
        assertEquals("Finish · 1.0s [Again]", run(player, false, 20));
        labels.shareMeasurement(player, "lv", true);
        assertEquals("Finish · 3.0s [Compare] [Again]", run(friend, true, 60));
        assertEquals("Finish · 1.5s · New best by 1.5s [Compare] [Again]", run(friend, true, 30));
        feet.setX(-4.5);
        assertTrue(start().contains("Your best · 1.0s"));
        labels.shareMeasurement(player, "lv", false);
        advance(66);
        feet.setX(20.5);
        advance(2);
        assertEquals("Finish · 0.5s · 0.1s behind your best [Again]", run(player, false, 10));
        labels.shareMeasurement(player, "lv", true);
        feet.setX(-4.5);
        assertTrue(plain.serialize(labels.timeMeasurement(friend, "lv", Mode.GUEST)).contains("Your best · 1.5s"));
    }

    @Test
    void aFalseStartLeavesTheCourseAndItsDeadlineAlone() {
        mark();
        assertTrue(start().contains("Stay in aqua"));
        advance(58);
        feet.add(2, 0, 0);
        advance(6);
        var result = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(result.capture());
        assertEquals("Early start. [Retry]", plain.serialize(result.getValue()));
        assertTrue(start().contains("first mark at -5, 64, 4"));
        feet.subtract(2, 0, 0);
        assertTrue(start().contains("Stay in aqua"));
        assertEquals("Time trial cancelled.", plain.serialize(labels.stopTrial(player)));
        advance(1074);
        assertTrue(start().contains("Re-mark"));
        advance(62);
        assertNull(labels.lastSize(player));
    }

    @Test
    void requiresHorizontalSeparationAndAnActiveVisiblePlayer() {
        assertTrue(start().contains("Mark a start"));
        last.setX(-1);
        last.setY(114);
        mark();
        assertTrue(start().contains("5 blocks apart"));
        last.setZ(7);
        mark();
        when(player.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
        assertTrue(start().contains("spectator"));
        HologramGroup.ACTIVITY.setHidden(player, true);
        assertTrue(start().contains("Show holograms"));
        HologramGroup.ACTIVITY.setHidden(player, false);
        assertTrue(start().contains("Stay in aqua"));
    }

    @Test
    void fastCrossingsRespectBothSidesOfEachAxisAndIgnoreCornerTouches() {
        var box = new BoundingBox(0, 0, 0, 3, 3, 3);
        assertTrue(crosses(box, new Vector(1, 1, -3), new Vector(1, 1, 6)));
        assertTrue(crosses(box, new Vector(6, 1, 1), new Vector(-3, 1, 1)));
        assertTrue(crosses(box, new Vector(1, 6, 1), new Vector(1, -3, 1)));
        assertTrue(crosses(box, new Vector(-2, -2, -2), new Vector(5, 5, 5)));
        assertTrue(crosses(box, new Vector(0, -2, 0), new Vector(0, 5, 0)));
        assertFalse(crosses(box, new Vector(3, -2, 0), new Vector(3, 5, 0)));
        assertFalse(crosses(box, new Vector(-1, 1, 1), new Vector(1, 1, -1)));
        assertFalse(crosses(box, new Vector(-4, 1, 1), new Vector(1, 6, 1)));
        assertFalse(crosses(box, new Vector(-1, 1, 1), new Vector(-1, 1, 1)));
    }

    @Test
    void runningAlongTheWestEdgeCannotFinishBeforeReachingTheSquare() {
        last.setX(-4);
        last.setZ(24);
        feet.setX(-5);
        mark();
        start();
        advance(60);
        feet.add(0, 0, 1);
        advance(2);
        verify(player, never()).sendMessage(any(Component.class));
        feet.setZ(27);
        advance(2);
        verify(player).sendActionBar(Component.text("Finish · 0.2s", NamedTextColor.GREEN));
    }

    @Test
    void staysOnTheMarkedFloorAndHidesUnsentFinishDots() {
        mark();
        when(player.isChunkSent(Chunk.getChunkKey(last))).thenReturn(false);
        feet.setY(66.6);
        assertTrue(start().contains("Stay in aqua"));
        var points = ArgumentCaptor.forClass(Location.class);
        verify(player, times(12)).spawnParticle(eq(Particle.DUST), points.capture(), eq(1),
                eq(0d), eq(0d), eq(0d), eq(0d), any(Particle.DustOptions.class));
        assertTrue(points.getAllValues().stream().allMatch(point -> point.getX() < 0));
        advance(60);
        feet.setY(70);
        feet.setX(20.5);
        advance(10);
        verify(player, never()).sendMessage(any(Component.class));
        when(player.isChunkSent(Chunk.getChunkKey(last))).thenReturn(true);
        feet.setY(66.6);
        advance(2);
        verify(player).sendActionBar(Component.text("Finish · 0.6s", NamedTextColor.GREEN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"teleport", "clear", "replace", "forget", "death", "world", "spectator", "hide", "offline", "disable"})
    void cancellationDoesNotRecordAFinish(String reason) {
        mark();
        start();
        advance(60);
        switch (reason) {
            case "teleport" -> {
                var event = mock(PlayerTeleportEvent.class);
                when(event.getPlayer()).thenReturn(player);
                labels.onTrialTeleport(event);
                verify(player).sendActionBar(Component.text("Time trial cancelled · Teleport", NamedTextColor.GRAY));
            }
            case "clear" -> labels.clearMeasurement(player);
            case "replace" -> mark();
            case "forget" -> labels.forgetViewer(id);
            case "death" -> when(player.isDead()).thenReturn(true);
            case "world" -> when(player.getWorld()).thenReturn(mock(World.class));
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "hide" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "offline" -> bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(null);
            case "disable" -> labels.disable();
            default -> fail(reason);
        }
        feet.setX(20.5);
        advance(4);
        verify(player, never()).sendMessage(any(Component.class));
        assertEquals("No active time trial.", plain.serialize(labels.stopTrial(player)));
    }

    @Test
    void runsEndWithTheOriginalMeasurementAndNeverReadAnIdlePlayersLocation() {
        mark();
        advance(1100);
        verify(player, never()).getLocation();
        start();
        advance(100);
        verify(player).sendActionBar(Component.text("Time trial ended · Measurement expired", NamedTextColor.GRAY));
        clearInvocations(player);
        advance(100);
        verify(player, never()).getLocation();
    }
}
