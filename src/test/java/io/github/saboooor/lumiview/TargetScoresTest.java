package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.event.block.TargetHitEvent;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class TargetScoresTest extends ItemComponentFixture {
    private final ActivityLabels labels = new ActivityLabels(null, mock(PacketHolograms.Sender.class));
    private final TargetScores scores = labels.targetScores;
    private final ItemStack book = mock(ItemStack.class);
    private final World world = mock(World.class);
    private final Player shooter = mock(Player.class);
    private final Arrow arrow = mock(Arrow.class);
    private final TargetHitEvent hit = mock(TargetHitEvent.class);
    private final Block target = mock(Block.class);

    @BeforeEach
    void setup() {
        when(shooter.getUniqueId()).thenReturn(UUID.randomUUID());
        var inventory = mock(PlayerInventory.class);
        when(shooter.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(book);
        when(book.getType()).thenReturn(Material.AIR);
        when(shooter.getWorld()).thenReturn(world);
        when(shooter.isOnline()).thenReturn(true);
        when(shooter.isChunkSent(Chunk.getChunkKey(-1, 2))).thenReturn(true);
        when(arrow.getShooter()).thenReturn(shooter);
        when(target.getLocation()).thenAnswer(call -> new Location(world, -1, 64, 32));
        when(hit.getHitBlock()).thenReturn(target);
        when(hit.getEntity()).thenReturn(arrow);
        when(hit.getSignalStrength()).thenReturn(15);
    }

    private String read() {
        scores.onHit(hit);
        var line = ArgumentCaptor.forClass(Component.class);
        verify(shooter).sendActionBar(line.capture());
        verify(hit, never()).setCancelled(anyBoolean());
        verify(hit, never()).setSignalStrength(anyInt());
        return PlainTextComponentSerializer.plainText().serialize(line.getValue());
    }

    @Test
    void observesOnlyAcceptedHits() throws ReflectiveOperationException {
        var listener = TargetScores.class.getDeclaredMethod("onHit", TargetHitEvent.class).getAnnotation(EventHandler.class);
        assertTrue(listener.ignoreCancelled());
        assertEquals(EventPriority.MONITOR, listener.priority());
    }

    @Test
    void aClockWithAnOffhandBookChecksOnlyTheLiveCardWithoutExtendingIt() {
        var clock = mock(ItemStack.class);
        when(clock.getType()).thenReturn(Material.CLOCK);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        scores.onHit(hit);
        scores.refresh(579);
        scores.onHit(hit);
        clearInvocations(shooter);
        components.when(() -> ItemComponents.hidesName(book)).thenReturn(true, false);
        scores.inspect(shooter, clock);
        verify(shooter, never()).sendActionBar(any(Component.class));
        scores.inspect(shooter, clock);
        scores.refresh(1200);
        scores.inspect(shooter, clock);
        var bars = ArgumentCaptor.forClass(Component.class);
        verify(shooter, times(2)).sendActionBar(bars.capture());
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Scorecard 2/5 · 30 pts · 32s left", plain.serialize(bars.getAllValues().getFirst()));
        assertEquals("No active scorecard", plain.serialize(bars.getValue()));
        verify(shooter, never()).sendMessage(any(Component.class));
        verify(book, never()).getItemMeta();
    }

    @Test
    void bullseyeRangeUsesTheLaunchPointAndTheCenterOfTheTarget() {
        var origin = new Location(world, -3.5, 60.5, 20.5);
        when(arrow.getOrigin()).thenReturn(origin);
        assertEquals("Bullseye · 15/15 · 13.0 blocks", read());
        assertEquals(new Location(world, -3.5, 60.5, 20.5), origin);
        verify(shooter, never()).getLocation();
        verify(target, never()).getBlockPower();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 8, 14})
    void showTheEventScoreEvenWithoutAnOrigin(int strength) {
        when(hit.getSignalStrength()).thenReturn(strength);
        assertEquals("Target · " + strength + "/15", read());
    }

    @Test
    void skipTheRangeWhenTheProjectileChangedWorlds() {
        var other = mock(World.class);
        when(arrow.getOrigin()).thenReturn(new Location(other, 0, 60, 0));
        assertEquals("Bullseye · 15/15", read());
        java.lang.ref.Reference.reachabilityFence(other);
    }

    @Test
    void skipNonFiniteLaunchPositions() {
        when(arrow.getOrigin()).thenReturn(new Location(world, 0, 60, Double.NaN));
        assertEquals("Bullseye · 15/15", read());
    }

    @Test
    void skipNonPlayerHitsAndUnavailableTargets() {
        when(arrow.getShooter()).thenReturn(null, mock(org.bukkit.entity.Skeleton.class), shooter);
        scores.onHit(hit);
        scores.onHit(hit);
        when(hit.getHitBlock()).thenReturn(null, target);
        scores.onHit(hit);
        when(shooter.isOnline()).thenReturn(false, true);
        scores.onHit(hit);
        when(shooter.isDead()).thenReturn(true, false);
        scores.onHit(hit);
        when(shooter.getWorld()).thenReturn(mock(World.class), world);
        scores.onHit(hit);
        when(shooter.isChunkSent(Chunk.getChunkKey(-1, 2))).thenReturn(false);
        scores.onHit(hit);
        verify(arrow, never()).getOrigin();
        verify(shooter, never()).sendActionBar(any(Component.class));
    }

    @Test
    void fiveHitsFinishOnePrivateCopyableScorecardAndStartFresh() {
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(hit.getSignalStrength()).thenReturn(15, 1, 14, 0, 7, 15);
        for (int i = 0; i < 4; i++) scores.onHit(hit);
        verify(shooter, never()).sendMessage(any(Component.class));
        scores.onHit(hit);
        scores.onHit(hit);
        var message = ArgumentCaptor.forClass(Component.class);
        verify(shooter).sendMessage(message.capture());
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Target practice · 37/75 · 15 1 14 0 7 [Copy score]", plain.serialize(message.getValue()));
        assertEquals(ClickEvent.copyToClipboard("Target practice\n15 1 14 0 7\nTotal 37/75"),
                message.getValue().children().getLast().clickEvent());
        var bars = ArgumentCaptor.forClass(Component.class);
        verify(shooter, times(6)).sendActionBar(bars.capture());
        for (int n = 0; n < 6; n++) {
            assertTrue(plain.serialize(bars.getAllValues().get(n)).endsWith("Hit " + (1 + n % 5) + "/5"));
        }
        verify(book, never()).getItemMeta();
        verify(book, never()).setAmount(anyInt());
    }

    @Test
    void cardExpiresOneMinuteAfterTheFirstHitEvenWithLaterHits() {
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        scores.onHit(hit);
        for (int i = 0; i < 599; i++) labels.refresh();
        scores.onHit(hit);
        labels.refresh();
        scores.onHit(hit);
        var bars = ArgumentCaptor.forClass(Component.class);
        verify(shooter, times(3)).sendActionBar(bars.capture());
        assertEquals(List.of("1/5", "2/5", "1/5"), bars.getAllValues().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize).map(s -> s.substring(s.length() - 3)).toList());
    }

    @Test
    void clearOnHideDepartureDisableOrHitWithoutAVisibleBook() {
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        scores.onHit(hit);
        labels.clear(shooter);
        scores.onHit(hit);
        labels.forgetViewer(shooter.getUniqueId());
        scores.onHit(hit);
        labels.disable();
        scores.onHit(hit);
        components.when(() -> ItemComponents.hidesName(book)).thenReturn(true, false);
        scores.onHit(hit);
        scores.onHit(hit);
        when(book.getType()).thenReturn(Material.PAPER, Material.WRITABLE_BOOK);
        scores.onHit(hit);
        scores.onHit(hit);
        var bars = ArgumentCaptor.forClass(Component.class);
        verify(shooter, times(8)).sendActionBar(bars.capture());
        var first = "Bullseye · 15/15 · Hit 1/5";
        assertEquals(List.of(first, first, first, first, "Bullseye · 15/15", first, "Bullseye · 15/15", first),
                bars.getAllValues().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList());
        verify(shooter, never()).sendMessage(any(Component.class));
    }

    @Test
    void bothDisplayPreferencesApplyBeforeReadingTheShot() {
        for (var group : new HologramGroup[] {HologramGroup.GLOBAL, HologramGroup.ACTIVITY}) {
            group.setHidden(shooter, true);
            try {
                scores.onHit(hit);
            } finally {
                group.setHidden(shooter, false);
            }
        }
        verify(arrow, never()).getOrigin();
        verify(shooter, never()).sendActionBar(any(Component.class));
    }
}
