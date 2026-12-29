package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class ReactionGameTest extends ItemComponentFixture {
    private final ActivityLabels labels = new ActivityLabels(null, mock(PacketHolograms.Sender.class));
    private final SneakInspections tools = new SneakInspections(List.of(labels.reactions));
    private final Player player = mock(Player.class);
    private final ItemStack rod = mock(ItemStack.class);
    private final ItemStack clock = mock(ItemStack.class);
    private final World world = mock(World.class);
    private final Block target = mock(Block.class);
    private final List<String> messages = new ArrayList<>();
    private final UUID id = UUID.randomUUID();
    private MockedStatic<Bukkit> bukkit;
    private int tick;

    @BeforeEach
    void setup() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getCurrentTick).thenAnswer(call -> tick);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        when(player.getUniqueId()).thenReturn(id);
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenAnswer(call -> new Location(world, 1.5, 64, 1.5));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(target.getType()).thenReturn(Material.TARGET);
        when(world.rayTrace(any(), any(), eq(5d), eq(FluidCollisionMode.NEVER), eq(false), eq(0d), any()))
                .thenReturn(new RayTraceResult(new Vector(1.5, 64, 4), target, BlockFace.NORTH));
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(rod);
        when(inventory.getItemInOffHand()).thenReturn(clock);
        when(rod.getType()).thenReturn(Material.BLAZE_ROD);
        when(clock.getType()).thenReturn(Material.CLOCK);
        doAnswer(call -> {
            messages.add(PlainTextComponentSerializer.plainText().serialize(call.getArgument(0, Component.class)));
            return null;
        }).when(player).sendActionBar(any(Component.class));
    }

    @AfterEach
    void cleanup() {
        bukkit.close();
        HologramGroup.clear();
    }

    private void press() { tools.onSneak(new PlayerToggleSneakEvent(player, true)); }

    private void waitForGo() {
        press();
        assertTrue(messages.getLast().contains("Wait for Go"));
        for (int elapsed = 2; elapsed <= 100; elapsed += 2) {
            tick += 2;
            labels.refresh();
            if (messages.getLast().startsWith("Go!")) {
                assertTrue(elapsed >= 40);
                return;
            }
        }
        fail(messages.toString());
    }

    @Test
    void measuresAtTheInputTickAndKeepsOnlyMyFastestCompletedTime() {
        tick = Integer.MAX_VALUE - 30;
        waitForGo();
        tick += 7;
        when(target.getType()).thenReturn(Material.AIR);
        press();
        assertEquals("Reaction · 7t · Best 7t", messages.getLast());
        when(target.getType()).thenReturn(Material.TARGET);
        waitForGo();
        tick += 11;
        press();
        assertEquals("Reaction · 11t · Best 7t", messages.getLast());
        waitForGo();
        tick += 5;
        press();
        assertEquals("Reaction · 5t · Best 5t", messages.getLast());
        labels.forgetViewer(id);
        waitForGo();
        tick += 9;
        press();
        assertEquals("Reaction · 9t · Best 9t", messages.getLast());
        verify(target, never()).setType(any());
        verify(rod, never()).setAmount(anyInt());
        verify(clock, never()).setAmount(anyInt());
    }

    @Test
    void earlyHeldLateAndExpiredRoundsCannotProduceAScore() {
        press();
        tick++;
        press();
        assertEquals("Reaction · Too soon", messages.getLast());
        press();
        when(player.isSneaking()).thenReturn(true);
        tick += 100;
        labels.refresh();
        assertTrue(messages.getLast().contains("Release sneak before Go"));
        when(player.isSneaking()).thenReturn(false);
        waitForGo();
        tick += 100;
        press();
        assertTrue(messages.getLast().contains("Time's up"));
        waitForGo();
        tick += 100;
        labels.refresh();
        assertTrue(messages.getLast().contains("Time's up"));
        assertTrue(messages.stream().noneMatch(line -> line.contains("Best")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"other", "wrong", "hidden", "clock", "chunk", "active", "spectator", "invisible", "activity"})
    void requiresARealGestureAndTwoVisibleTools(String reason) {
        switch (reason) {
            case "other" -> when(target.getType()).thenReturn(Material.REDSTONE_BLOCK);
            case "wrong" -> when(rod.getType()).thenReturn(Material.STICK);
            case "hidden" -> components.when(() -> ItemComponents.hidesName(rod)).thenReturn(true);
            case "clock" -> components.when(() -> ItemComponents.hidesName(clock)).thenReturn(true);
            case "chunk" -> when(player.isChunkSent(0L)).thenReturn(false);
            case "active" -> when(player.hasActiveItem()).thenReturn(true);
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            case "invisible" -> when(player.isInvisible()).thenReturn(true);
            case "activity" -> HologramGroup.ACTIVITY.setHidden(player, true);
        }
        press();
        tick += 100;
        labels.refresh();
        assertTrue(messages.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"rod", "clock", "hidden", "offline", "dead", "world", "disabled"})
    void theRoundIsDiscardedWhenThePlayerOrToolsAreNoLongerAvailable(String reason) {
        press();
        switch (reason) {
            case "rod" -> when(rod.getType()).thenReturn(Material.STICK);
            case "clock" -> when(clock.getType()).thenReturn(Material.COMPASS);
            case "hidden" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "offline" -> bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(null);
            case "dead" -> when(player.isDead()).thenReturn(true);
            case "world" -> labels.forgetViewer(id);
            case "disabled" -> labels.disable();
        }
        tick += 100;
        labels.refresh();
        assertEquals(1, messages.size());
    }
}
