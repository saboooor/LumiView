package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.entity.Leashable;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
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

class LeashGaugeTest {
    private final MobLabels labels = new MobLabels(mock(PacketHolograms.Sender.class), true, false);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final ItemStack tool = mock(ItemStack.class);
    private final UUID id = UUID.randomUUID();
    private final Leashable target = mock(Cow.class);

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(tool);
        when(tool.getType()).thenReturn(Material.LEAD);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.getWorld()).thenReturn(world);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(player.isChunkSent(anyLong())).thenReturn(true);
        when(player.getBoundingBox()).thenReturn(new BoundingBox(0, 64, 0, 2, 66, 2));
        when(world.rayTrace(any(), any(), eq(16.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(target) ? new RayTraceResult(new Vector(1, 65, 5), target) : null;
                });
        follow(target);
    }

    private void follow(Leashable entity) {
        when(entity.isValid()).thenReturn(true);
        when(entity.getWorld()).thenReturn(world);
        when(entity.isTrackedBy(player)).thenReturn(true);
        when(player.canSee(entity)).thenReturn(true);
        when(entity.isLeashed()).thenReturn(true);
        when(entity.getLeashHolder()).thenReturn(player);
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(0, 67, 4, 2, 69, 6));
    }

    @AfterEach
    void clear() { HologramGroup.clear(); }

    private void refresh(int ticks) {
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            for (int t = 0; t < ticks; t += 2) labels.refresh();
        }
    }

    @Test
    void measuresBetweenCentersAndFollowsOneTargetForTenSecondsWithoutAnotherRay() {
        labels.inspect(player, tool);
        verify(player).sendActionBar(Component.text("Lead · 5.0 blocks · Default limit 12", NamedTextColor.GREEN));
        when(target.getBoundingBox()).thenReturn(new BoundingBox(0, 64, 9, 2, 66, 11));
        refresh(10);
        verify(player).sendActionBar(Component.text("Lead · 9.0 blocks · Default limit 12", NamedTextColor.YELLOW));
        when(target.getBoundingBox()).thenReturn(new BoundingBox(0, 64, 11.25, 2, 66, 13.25));
        refresh(240);
        verify(player, times(18)).sendActionBar(Component.text("Lead · 11.3 blocks · Default limit 12", NamedTextColor.RED));
        verify(world).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
        verify(target, never()).setLeashHolder(any());
        verify(tool, never()).setAmount(anyInt());
    }

    @Test
    void boatsAndHappyGhastsUseDifferentDefaultLimits() {
        var boat = mock(Boat.class);
        var ghast = mock(HappyGhast.class);
        follow(boat);
        follow(ghast);
        assertTrue(new LeashGauge(boat, 100).show(player));
        assertTrue(new LeashGauge(ghast, 100).show(player));
        verify(player).sendActionBar(LeashGauge.reading(5, 12));
        verify(player).sendActionBar(LeashGauge.reading(5, 16));
    }

    @ParameterizedTest
    @ValueSource(strings = {"unleashed", "other", "hidden", "unsent", "invisible", "untracked", "dead",
            "invalid", "spectator", "world", "preference", "hand", "clear", "disable", "aim-away", "quit"})
    void stopsWhenTheOriginalLinkOrPermissionIsLost(String reason) {
        labels.inspect(player, tool);
        switch (reason) {
            case "unleashed" -> when(target.isLeashed()).thenReturn(false, true);
            case "other" -> when(target.getLeashHolder()).thenReturn(mock(Player.class), player);
            case "hidden" -> when(player.canSee(target)).thenReturn(false, true);
            case "unsent" -> when(player.isChunkSent(anyLong())).thenReturn(false, true);
            case "invisible" -> when(target.isInvisible()).thenReturn(true, false);
            case "untracked" -> when(target.isTrackedBy(player)).thenReturn(false, true);
            case "dead" -> when(player.isDead()).thenReturn(true, false);
            case "invalid" -> when(target.isValid()).thenReturn(false, true);
            case "spectator" -> when(player.getGameMode()).thenReturn(GameMode.SPECTATOR, GameMode.SURVIVAL);
            case "world" -> when(target.getWorld()).thenReturn(mock(World.class), world);
            case "preference" -> HologramGroup.ACTIVITY.setHidden(player, true);
            case "hand" -> when(tool.getType()).thenReturn(Material.STRING, Material.LEAD);
            case "clear" -> labels.clear(player);
            case "disable" -> labels.disable();
            case "aim-away" -> {
                when(player.canSee(target)).thenReturn(false, true);
                labels.inspect(player, tool);
            }
            case "quit" -> {
                var event = mock(PlayerQuitEvent.class);
                when(event.getPlayer()).thenReturn(player);
                labels.quit(event);
            }
        }
        refresh(10);
        HologramGroup.clear();
        refresh(30);
        verify(player).sendActionBar(any(Component.class));
        verify(target).getBoundingBox();
    }

    @Test
    void anotherPlayersLeadNeverStartsAReadingAndTheSettingSkipsTheTrace() {
        when(target.getLeashHolder()).thenReturn(mock(Player.class));
        labels.inspect(player, tool);
        new MobLabels(mock(PacketHolograms.Sender.class), false, true).inspect(player, tool);
        verify(world).rayTrace(any(), any(), anyDouble(), any(), anyBoolean(), anyDouble(), any());
        verify(target, never()).getBoundingBox();
        verify(player, never()).sendActionBar(any(Component.class));
    }
}
