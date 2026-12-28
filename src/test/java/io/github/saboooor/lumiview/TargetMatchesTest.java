package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.event.block.TargetHitEvent;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class TargetMatchesTest extends ItemComponentFixture {
    private final ActivityLabels labels = new ActivityLabels(null, mock(PacketHolograms.Sender.class));
    private final TargetScores scores = labels.targetScores;
    private final TargetMatches matches = scores.matches;
    private final World world = mock(World.class);
    private final ItemStack block = mock(ItemStack.class);
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
    private final Component hit = Component.text("Hit");
    private MockedStatic<Bukkit> bukkit;
    private Player first;
    private Player second;
    private Player aimed;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        first = player("First");
        second = player("Second");
        when(block.getType()).thenReturn(Material.TARGET);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(5.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return aimed != null && filter.test(aimed) ? new RayTraceResult(new Vector(0, 66, 2), aimed) : null;
                });
    }

    private Player player(String name) {
        var player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.getName()).thenReturn(name);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenAnswer(call -> new Location(world, 0, 66, 0));
        when(player.isOnline()).thenReturn(true);
        when(player.isTrackedBy(any())).thenReturn(true);
        when(player.canSee(any(Entity.class))).thenReturn(true);
        when(player.canSee(any(Player.class))).thenReturn(true);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        return player;
    }

    @AfterEach
    void reset() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void choose(Player player, Player target) {
        aimed = target;
        scores.inspect(player, block);
    }

    private void start(Player a, Player b) {
        choose(a, b);
        choose(b, a);
        var message = ArgumentCaptor.forClass(Component.class);
        verify(a).sendMessage(message.capture());
        assertTrue(plain.serialize(message.getValue()).contains("Target match started"));
        verify(a, never()).getName();
        verify(b, never()).getName();
        verify(b).sendMessage(any(Component.class));
        clearInvocations(a, b);
    }

    @Test
    void irrelevantGesturesAndHiddenPlayersCannotPromptAnyone() {
        when(block.getType()).thenReturn(Material.STONE, Material.TARGET);
        choose(first, second);
        HologramGroup.ACTIVITY.setHidden(first, true);
        choose(first, second);
        HologramGroup.ACTIVITY.setHidden(first, false);
        when(first.isInvisible()).thenReturn(true);
        choose(first, second);
        verify(first, never()).getEyeLocation();
        when(first.isInvisible()).thenReturn(false);
        choose(first, null);
        for (var player : List.of(first, second)) {
            verify(player, never()).sendActionBar(any(Component.class));
            verify(player, never()).sendMessage(any(Component.class));
        }
    }

    @Test
    void checkingYourClockNeverAcceptsAnotherPlayersChoiceOrRevealsTheirProgress() {
        var clock = mock(ItemStack.class);
        when(clock.getType()).thenReturn(Material.CLOCK);
        var bag = mock(PlayerInventory.class);
        when(bag.getItemInOffHand()).thenReturn(block);
        when(first.getInventory()).thenReturn(bag);
        when(second.getInventory()).thenReturn(bag);
        choose(first, second);
        scores.refresh(61);
        scores.inspect(first, clock);
        scores.inspect(second, clock);
        verify(first).sendActionBar(Component.text("Target match · Awaiting reply · 12s left", NamedTextColor.GOLD));
        verify(second).sendActionBar(Component.text("No active target match", NamedTextColor.GRAY));
        choose(second, first);
        clearInvocations(first, second);
        matches.score(first, 13, hit);
        matches.score(first, 9, hit);
        matches.score(second, 2, hit);
        scores.refresh(121);
        scores.inspect(first, clock);
        verify(first).sendActionBar(Component.text("Match 2/5 · 22 pts · 57s left", NamedTextColor.GOLD));
        verify(second, never()).sendActionBar(any(Component.class));
        verify(first, never()).getEyeLocation();
        for (int i = 0; i < 3; i++) matches.score(first, 5, hit);
        scores.refresh(1260);
        scores.inspect(first, clock);
        verify(first).sendActionBar(Component.text("Match 5/5 · 37 pts · Waiting · 1s left", NamedTextColor.GOLD));
        scores.refresh(1261);
        scores.inspect(first, clock);
        verify(first).sendActionBar(Component.text("No active target match", NamedTextColor.GRAY));
    }

    @Test
    void oneWayChoicesAreSilentForTheOtherPersonAndCannotAcceptOnSomeoneElsesBehalf() {
        var third = player("Third");
        choose(first, second);
        choose(third, first);
        verify(second, never()).sendActionBar(any(Component.class));
        for (var player : List.of(first, second, third)) {
            verify(player, never()).sendMessage(any(Component.class));
            verify(player, never()).getInventory();
            assertSame(hit, matches.score(player, 15, hit));
        }
        choose(second, first);
        assertTrue(plain.serialize(matches.score(first, 15, hit)).contains("Match 1/5"));
        choose(third, second);
        choose(first, null);
        choose(first, third);
        verify(third, never()).sendMessage(any(Component.class));
        assertSame(hit, matches.score(second, 15, hit));
    }

    @ParameterizedTest
    @ValueSource(strings = {"late", "withdrawn", "changed", "left", "hidden", "invisible", "oneWay", "concealed", "walls"})
    void bothPlayersMustIndependentlyChooseEachOtherAndKeepAccess(String reason) {
        choose(first, second);
        switch (reason) {
            case "late" -> scores.refresh(300);
            case "withdrawn" -> choose(first, null);
            case "changed" -> choose(first, player("Third"));
            case "left" -> labels.forgetViewer(second.getUniqueId());
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(first, true);
            case "invisible" -> when(first.isInvisible()).thenReturn(true);
            case "oneWay" -> when(first.canSee(second)).thenReturn(false);
            case "concealed" -> components.when(() -> ItemComponents.hidesName(block)).thenReturn(true);
            case "walls" -> when(first.isTrackedBy(second)).thenReturn(false);
            default -> fail(reason);
        }
        choose(second, first);
        verify(first, never()).sendMessage(any(Component.class));
        verify(second, never()).sendMessage(any(Component.class));
        assertSame(hit, matches.score(second, 13, hit));
    }

    @Test
    void onlyTheFirstFiveHitsPerPlayerCountAndTotalsArePrivateUntilBothFinish() {
        start(first, second);
        for (int i = 1; i <= 5; i++) {
            var line = matches.score(first, i, hit);
            assertTrue(plain.serialize(line).contains("Match " + i + "/5"));
        }
        assertEquals("Hit · Match 5/5 · 15 pts · Waiting", plain.serialize(matches.score(first, 15, hit)));
        for (int i = 0; i < 4; i++) matches.score(second, 14, hit);
        verify(first, never()).sendMessage(any(Component.class));
        verify(second, never()).sendMessage(any(Component.class));
        matches.score(second, 12, hit);
        verify(first).sendMessage(Component.text("Target match · You lost · 15–68", NamedTextColor.GOLD));
        verify(second).sendMessage(Component.text("Target match · You won · 68–15", NamedTextColor.GREEN));
        assertSame(hit, matches.score(first, 14, hit));
        assertSame(hit, matches.score(second, 14, hit));
        verify(block, never()).setAmount(anyInt());
    }

    @Test
    void ordinaryHitsAndAnOffhandBookBothReachTheSameMatchWithoutExposingTheCard() {
        start(first, second);
        var book = mock(ItemStack.class);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        var empty = mock(ItemStack.class);
        when(empty.getType()).thenReturn(Material.AIR);
        var arrow = mock(Arrow.class);
        var event = mock(TargetHitEvent.class);
        var target = mock(Block.class);
        when(target.getLocation()).thenAnswer(c -> new Location(world, 0, 64, 3));
        when(event.getEntity()).thenReturn(arrow);
        when(event.getHitBlock()).thenReturn(target);
        when(event.getSignalStrength()).thenReturn(15);
        for (var shooter : List.of(first, second)) {
            var inventory = mock(PlayerInventory.class);
            when(shooter.getInventory()).thenReturn(inventory);
            when(inventory.getItemInOffHand()).thenReturn(shooter == first ? book : empty);
            when(arrow.getShooter()).thenReturn(shooter);
            for (int i = 0; i < 5; i++) scores.onHit(event);
        }
        var messages = ArgumentCaptor.forClass(Component.class);
        verify(first, times(2)).sendMessage(messages.capture());
        assertTrue(plain.serialize(messages.getAllValues().getFirst()).contains("[Copy score]"));
        var tie = Component.text("Target match · Tie · 75–75", NamedTextColor.GOLD);
        assertEquals(tie, messages.getValue());
        verify(second).sendMessage(tie);
        verify(second).sendMessage(any(Component.class));
        verify(book, never()).setAmount(anyInt());
    }

    @Test
    void expiringOneMatchKeepsAnotherAndHitsDoNotMoveTheDeadline() {
        start(first, second);
        scores.refresh(300);
        var third = player("Third");
        var fourth = player("Fourth");
        start(third, fourth);
        scores.refresh(1198);
        matches.score(first, 4, hit);
        scores.refresh(1200);
        verify(first).sendActionBar(Component.text("Target match timed out", NamedTextColor.GRAY));
        verify(second).sendActionBar(Component.text("Target match timed out", NamedTextColor.GRAY));
        assertSame(hit, matches.score(first, 1, hit));
        assertTrue(plain.serialize(matches.score(fourth, 5, hit)).contains("Match 1/5"));
        scores.refresh(1500);
        assertSame(hit, matches.score(third, 5, hit));
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "death", "quit", "hide", "world", "vanish", "blind", "spectator", "offline", "clear"})
    void losingAccessBeforeTheFinalHitCannotRevealEitherScore(String reason) {
        start(first, second);
        for (int i = 0; i < 5; i++) matches.score(first, 1, hit);
        for (int i = 0; i < 4; i++) matches.score(second, 2, hit);
        switch (reason) {
            case "cancel" -> choose(first, null);
            case "death" -> when(first.isDead()).thenReturn(true);
            case "quit" -> labels.forgetViewer(first.getUniqueId());
            case "hide" -> HologramGroup.GLOBAL.setHidden(first, true);
            case "world" -> when(first.getWorld()).thenReturn(mock(World.class));
            case "vanish" -> when(first.isInvisible()).thenReturn(true);
            case "blind" -> when(first.canSee(second)).thenReturn(false);
            case "spectator" -> when(first.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "offline" -> when(first.isOnline()).thenReturn(false);
            case "clear" -> labels.disable();
            default -> fail(reason);
        }
        assertSame(hit, matches.score(second, 2, hit));
        assertSame(hit, matches.score(first, 1, hit));
        verify(first, never()).sendMessage(any(Component.class));
        verify(second, never()).sendMessage(any(Component.class));
    }
}
