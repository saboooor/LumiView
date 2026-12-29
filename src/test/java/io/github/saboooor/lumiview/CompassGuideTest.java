package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.LodestoneTracker;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class CompassGuideTest extends ItemComponentFixture {
    private final World world = mock(World.class);
    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final ItemStack held = mock(ItemStack.class), feather = mock(ItemStack.class);
    private final Location feet = new Location(world, 1.5, 64, -2.5);
    private final Location target = new Location(world, 20, 65, -3);
    private final SpyglassPins pins = mock(SpyglassPins.class);
    private final ActivityLabels labels = new ActivityLabels(null, mock(PacketHolograms.Sender.class));
    private final SneakInspections tools = new SneakInspections(List.of(new CompassReading(labels, pins)));
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        UUID uid = UUID.randomUUID();
        when(world.getUID()).thenReturn(uid);
        bukkit.when(() -> Bukkit.getWorld(uid)).thenReturn(world);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        when(player.isOnline()).thenReturn(true);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getLocation()).thenAnswer(call -> feet.clone());
        when(player.getWorld()).thenReturn(world);
        when(player.getLastDeathLocation()).thenAnswer(call -> target.clone());
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(inventory.getItemInOffHand()).thenReturn(feather);
        when(held.getType()).thenReturn(Material.RECOVERY_COMPASS);
        when(feather.getType()).thenReturn(Material.FEATHER);
    }

    @AfterEach
    void reset() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void tap() {
        var event = new PlayerToggleSneakEvent(player, true);
        tools.onSneak(event);
        assertFalse(event.isCancelled());
    }

    private void advance(int ticks) {
        for (int i = 0; i < ticks; i += 2) labels.refresh();
    }

    private List<String> updates(int count) {
        var lines = ArgumentCaptor.forClass(Component.class);
        verify(player, times(count)).sendActionBar(lines.capture());
        return lines.getAllValues().stream().map(plain::serialize).toList();
    }

    @ParameterizedTest
    @CsvSource({"0,Left 90°", "-90,Ahead", "90,Turn around", "-180,Right 90°", "180,Right 90°",
            "270,Ahead", "-455,Ahead", "86,Turn around", "264,Right 6°", "1080,Left 90°"})
    void yawUsesMinecraftLeftAndRightAcrossTheWrap(float yaw, String expected) {
        feet.setYaw(yaw);
        assertEquals(expected, CompassGuide.turn(feet, target));
    }

    @Test
    void whileMovingUsesActualFeetAndStopsOnArrivalWithoutReadingBlocks() {
        tap();
        feet.setYaw(-90);
        feet.setX(10.5);
        advance(10);
        feet.setX(20.5);
        advance(10);
        feet.setY(65);
        advance(10);
        feet.setX(22);
        advance(30);
        assertEquals(List.of("Last death · Left 90° · E · 19 blocks · 1 above",
                "Last death · Ahead · E · 10 blocks · 1 above", "Last death · 1 above", "Last death · Here"), updates(4));
        verify(player, never()).getEyeLocation();
        verify(player, never()).setCompassTarget(any());
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
        verifyNoInteractions(pins);
    }

    @Test
    void mapsGuideHorizontallyAtAnyHeightAndStopAtTheCenterColumn() {
        var center = new Location(world, 20, 0, -3);
        var signal = new CompassGuide.Signal(Material.FILLED_MAP, false, "Map center", center);
        var guide = new CompassGuide(signal, null, 600);
        assertTrue(guide.show(player));
        feet.setY(-52);
        feet.setX(20.99);
        assertFalse(guide.show(player));
        assertEquals(List.of("Map center · Left 90° · E · 19 blocks", "Map center · Here"), updates(2));
        assertEquals(-52, feet.getY());
        assertEquals(0, center.getY());
    }

    @Test
    void switchingToolsBeforeAPollStartsTheNewGuideAndTappingItAgainStops() {
        tap();
        var signal = new CompassGuide.Signal(Material.FILLED_MAP, false, "Map center", target);
        labels.toggleGuide(player, signal, null);
        labels.toggleGuide(player, signal, null);
        advance(20);
        var lines = updates(3);
        assertTrue(lines.getFirst().startsWith("Last death"));
        assertTrue(lines.get(1).startsWith("Map center"));
        assertEquals("Map guide off", lines.getLast());
    }

    @Test
    void aNamedMarkerIsReadOnlyForTheCurrentSignal() {
        when(held.getType()).thenReturn(Material.COMPASS);
        when(pins.destination(player)).thenReturn(new SpyglassPins.Destination(target, "Dock"));
        tap();
        advance(10);
        when(pins.destination(player)).thenReturn(null);
        advance(10);
        when(pins.destination(player)).thenReturn(new SpyglassPins.Destination(target, "Dock"));
        advance(30);
        assertTrue(updates(2).getLast().startsWith("Dock ·"));
        tap();
        when(pins.destination(player)).thenReturn(new SpyglassPins.Destination(target.clone().add(1, 0, 0), "Dock"));
        advance(20);
        assertTrue(updates(3).getLast().startsWith("Dock ·"));
    }

    @Test
    void lodestonesDoNotFallBackToAnotherMarkerIfUnboundOrHidden() {
        when(held.getType()).thenReturn(Material.COMPASS);
        var tracker = mock(LodestoneTracker.class);
        components.when(() -> ItemComponents.lodestone(held)).thenReturn(tracker);
        when(tracker.tracked()).thenReturn(true);
        when(tracker.location()).thenReturn(target);
        tap();
        advance(10);
        when(tracker.tracked()).thenReturn(false);
        advance(20);
        tap();
        when(tracker.tracked()).thenReturn(true);
        tap();
        components.when(() -> ItemComponents.lodestone(held)).thenReturn(null);
        advance(20);
        assertTrue(updates(3).getLast().startsWith("Lodestone ·"));
        verifyNoInteractions(pins);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "swap", "compass", "hidden", "feather", "privacy", "gone", "offline", "death", "clear", "unload", "change", "disable"})
    void cancellationsNeverResumeWhenTheToolBecomesValidAgain(String action) {
        tap();
        switch (action) {
            case "cancel" -> tap();
            case "swap" -> when(held.getType()).thenReturn(Material.COMPASS);
            case "compass" -> components.when(() -> ItemComponents.hidesCompass(held)).thenReturn(true);
            case "hidden" -> components.when(() -> ItemComponents.hidesName(feather)).thenReturn(true);
            case "feather" -> when(feather.getType()).thenReturn(Material.AIR);
            case "privacy" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "gone" -> bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(null);
            case "offline" -> when(player.isOnline()).thenReturn(false);
            case "death" -> when(player.isDead()).thenReturn(true);
            case "clear" -> labels.clear(player);
            case "unload" -> labels.forgetViewer(id);
            case "change" -> target.add(1, 0, 0);
            case "disable" -> labels.disable();
        }
        advance(10);
        when(held.getType()).thenReturn(Material.RECOVERY_COMPASS);
        when(feather.getType()).thenReturn(Material.FEATHER);
        components.when(() -> ItemComponents.hidesCompass(held)).thenReturn(false);
        components.when(() -> ItemComponents.hidesName(feather)).thenReturn(false);
        when(player.isOnline()).thenReturn(true);
        when(player.isDead()).thenReturn(false);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        HologramGroup.clear();
        if (action.equals("change")) target.subtract(1, 0, 0);
        advance(20);
        if (action.equals("cancel")) assertEquals("Compass guide off", updates(2).getLast());
        else assertTrue(updates(1).getFirst().startsWith("Last death"));
    }

    @Test
    void aNewTapAtTheDeadlineStartsAgainEvenBetweenRefreshes() {
        advance(2);
        tap();
        advance(600);
        tap();
        advance(620);
        // One immediate cue per tap and 60 updates on the shared half-second clock.
        var lines = updates(122);
        assertTrue(lines.stream().allMatch(s -> s.startsWith("Last death")));
    }

    @Test
    void otherWorldAndMissingSignalsGiveNoTurnOrPosition() {
        var other = mock(World.class);
        when(player.getWorld()).thenReturn(other);
        tap();
        when(player.getLastDeathLocation()).thenReturn(null);
        tap();
        when(held.getType()).thenReturn(Material.COMPASS);
        tap();
        advance(20);
        assertEquals(List.of("No signal here", "No signal here", "No signal here"), updates(3));
        verify(player, never()).getLocation();
    }
}
