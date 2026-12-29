package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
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
import org.mockito.MockedStatic;

class ReactionMatchTest extends ItemComponentFixture {
    private record Side(Player player, ItemStack clock, List<String> cues) {
        String last() { return cues.getLast(); }
    }

    private final ReactionGame game = new ReactionGame();
    private final SneakInspections tools = new SneakInspections(List.of(game));
    private final World world = mock(World.class);
    private MockedStatic<Bukkit> bukkit;
    private int tick;
    private Side a;
    private Side b;
    private Side aimed;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getCurrentTick).thenAnswer(call -> tick);
        a = side();
        b = side();
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(5d), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any())).thenAnswer(call -> {
            Predicate<Entity> filter = call.getArgument(6);
            return aimed == null || !filter.test(aimed.player) ? null : new RayTraceResult(new Vector(2, 64, 4), aimed.player);
        });
    }

    private Side side() {
        var player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenAnswer(call -> new Location(world, 2, 64, 2));
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(player.isTrackedBy(any())).thenReturn(true);
        when(player.canSee(any(Entity.class))).thenReturn(true);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        var inventory = mock(PlayerInventory.class);
        var rod = mock(ItemStack.class);
        var clock = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(rod);
        when(inventory.getItemInOffHand()).thenReturn(clock);
        when(rod.getType()).thenReturn(Material.BLAZE_ROD);
        when(clock.getType()).thenReturn(Material.CLOCK);
        var cues = new ArrayList<String>();
        doAnswer(call -> {
            cues.add(PlainTextComponentSerializer.plainText().serialize(call.getArgument(0, Component.class)));
            return null;
        }).when(player).sendActionBar(any(Component.class));
        return new Side(player, clock, cues);
    }

    @AfterEach
    void clear() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void press(Side user, Side target) {
        aimed = target;
        var event = new PlayerToggleSneakEvent(user.player, true);
        tools.onSneak(event);
        assertFalse(event.isCancelled());
    }

    private void start() {
        press(a, b);
        assertTrue(b.cues.isEmpty());
        verify(b.player, never()).getInventory();
        press(b, a);
        assertTrue(a.last().contains("Wait for Go"));
        assertEquals(a.last(), b.last());
    }

    private void advance(int amount) {
        tick += amount;
        game.refresh(tick);
    }

    @ParameterizedTest
    @CsvSource({"true,0", "true,1", "false,0", "false,1"})
    void theFirstTickWinsAndSameTickRepliesTieRegardlessOfOrder(boolean aFirst, int gap) {
        start();
        advance(100);
        assertTrue(a.last().startsWith("Go!"));
        assertEquals(a.last(), b.last());
        Side first = aFirst ? a : b, other = aFirst ? b : a;
        tick += 3;
        press(first, null);
        advance(0);
        assertTrue(first.last().contains("Waiting for result"));
        assertTrue(other.last().startsWith("Go!"));
        tick += gap;
        press(other, null);
        advance(2);
        assertEquals(gap == 0 ? "Reaction · Tie · 3t vs 3t" : "Reaction · You won · 3t vs 4t", first.last());
        assertEquals(gap == 0 ? "Reaction · Tie · 3t vs 3t" : "Reaction · They won · 4t vs 3t", other.last());
        press(first, other);
        assertTrue(first.last().contains("15s"));
        assertFalse(other.last().contains("15s"));
    }

    @Test
    void aDelayedReplyFinishesTheSameMatchInsteadOfSendingANewChallenge() {
        start();
        advance(100);
        tick += 3;
        press(a, b);
        advance(6);
        press(b, a);
        assertFalse(b.last().contains("15s"));
        advance(2);
        assertEquals("Reaction · You won · 3t vs 9t", a.last());
        assertEquals("Reaction · They won · 9t vs 3t", b.last());
    }

    @Test
    void onlyTheFirstAcceptedReplyIsNeededAndTheLastTickStillCounts() {
        start();
        advance(100);
        tick += 99;
        press(b, null);
        press(b, null);
        advance(2);
        assertEquals("Reaction · They won · No tap vs 99t", a.last());
        assertEquals("Reaction · You won · 99t vs No tap", b.last());
    }

    @ParameterizedTest
    @ValueSource(strings = {"early", "late", "leave", "hidden", "clock", "range", "tracking", "vanished", "held"})
    void bothSidesEndWithoutAResultWhenEitherPlayerStops(String reason) {
        start();
        if (reason.equals("early")) press(a, null);
        if (reason.equals("held")) when(b.player.isSneaking()).thenReturn(true);
        advance(100);
        if (!List.of("early", "held", "late").contains(reason)) press(a, null);
        switch (reason) {
            case "leave" -> game.forget(b.player.getUniqueId());
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(b.player, true);
            case "clock" -> when(b.clock.getType()).thenReturn(Material.COMPASS);
            case "range" -> when(b.player.getEyeLocation()).thenReturn(new Location(world, 2, 64, 8.01));
            case "tracking" -> when(b.player.isTrackedBy(a.player)).thenReturn(false);
            case "vanished" -> when(b.player.canSee((Entity) a.player)).thenReturn(false);
        }
        advance(100);
        for (var side : List.of(a, b)) {
            assertTrue(side.cues.stream().noneMatch(s -> s.contains("won") || s.contains("Tie") || s.contains("Best")));
        }
        assertFalse(a.last().startsWith("Go!"));
        if (reason.equals("early")) assertTrue(a.last().contains("Too soon"));
        if (reason.equals("late")) assertTrue(b.last().contains("Time's up"));
    }

    @Test
    void unansweredOrCancelledRequestsNeverContactTheOtherPlayer() {
        press(a, b);
        advance(300);
        press(b, a);
        assertEquals(1, a.cues.size());
        assertTrue(b.last().contains("15s"));
        press(b, null);
        assertTrue(b.last().contains("cleared"));
        press(a, b);
        assertEquals(2, b.cues.size());
        assertTrue(a.last().contains("15s"));
    }

    @Test
    void aThirdPlayersStalePickCannotStartAnotherRoundAfterAnEarlyTap() {
        var third = side();
        press(third, a);
        start();
        press(b, null);
        press(a, third);
        assertTrue(a.last().contains("15s"));
        assertEquals(1, third.cues.size());
    }
}
