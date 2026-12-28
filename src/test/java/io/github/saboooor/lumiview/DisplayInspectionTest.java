package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class DisplayInspectionTest {
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final ItemStack wool = mock(ItemStack.class);
    private final ItemStack hidden = mock(ItemStack.class);

    @Test
    void countsExactMatchesOncePerVisibleSampleIncludingTheOffhand() {
        var extra = mock(ItemStack.class);
        var other = mock(ItemStack.class);
        var offhand = mock(ItemStack.class);
        var glass = mock(ItemStack.class);
        when(wool.effectiveName()).thenReturn(Component.text("Curtain wool"));
        when(glass.effectiveName()).thenReturn(Component.text("Glass"));
        when(wool.isSimilar(extra)).thenReturn(true);
        when(wool.isSimilar(offhand)).thenReturn(true);
        when(extra.getAmount()).thenReturn(32);
        when(offhand.getAmount()).thenReturn(15);
        var meta = mock(ItemMeta.class);
        when(meta.isHideTooltip()).thenReturn(true);
        when(hidden.hasItemMeta()).thenReturn(true);
        when(hidden.getItemMeta()).thenReturn(meta);
        assertNull(DisplayInspection.counts(List.of(hidden), inventory));
        verifyNoInteractions(inventory);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{extra, null, other, extra});
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        var result = DisplayInspection.counts(List.of(wool, hidden, glass, wool), inventory);
        assertEquals(Component.text("On hand", NamedTextColor.GOLD)
                .append(Component.newline()).append(Component.text("Curtain wool")).append(Component.text(" × 79", NamedTextColor.GREEN))
                .append(Component.newline()).append(Component.text("Glass")).append(Component.text(" × 0", NamedTextColor.RED)), result);
        verify(inventory).getStorageContents();
        verify(inventory).getItemInOffHand();
        verifyNoMoreInteractions(inventory);
        verify(hidden, never()).effectiveName();
        verify(extra, never()).setAmount(anyInt());
        verify(other, never()).getAmount();
    }

    @Test
    void onlyPaperAndASentVisiblePaletteReadTheViewersInventory() {
        var placed = mock(PlacedItems.class);
        var labels = mock(ActivityLabels.class);
        var tool = new DisplayInspection(placed, labels, false);
        var player = mock(Player.class);
        var paper = mock(ItemStack.class);
        var world = mock(World.class);
        var hit = mock(Interaction.class);
        var group = mock(PlacedStack.class);
        when(paper.getType()).thenReturn(Material.MAP, Material.PAPER);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.getInventory()).thenReturn(inventory);
        when(player.isChunkSent(0L)).thenReturn(false, true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.canSee(hit)).thenReturn(false, true);
        when(hit.isTrackedBy(player)).thenReturn(true);
        when(hit.getLocation()).thenReturn(new Location(world, 1, 64, 4));
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(hit) ? new RayTraceResult(new Vector(1, 64, 4), hit) : null;
                });
        when(placed.displayAt(hit)).thenReturn(null, group);
        when(group.samples()).thenReturn(false, true);
        when(group.items()).thenReturn(List.of(wool));
        when(wool.effectiveName()).thenReturn(Component.text("Wool"));
        for (int i = 0; i < 5; i++) tool.inspect(player, paper);
        verifyNoInteractions(inventory, labels);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[0]);
        when(inventory.getItemInOffHand()).thenReturn(mock(ItemStack.class));
        tool.inspect(player, paper);
        verify(labels).showPrivateText(eq(player), eq(new Location(world, 1, 65, 4)), any(), eq(100));
        verify(paper, never()).setAmount(anyInt());
        verify(hit, never()).remove();
        verify(placed, never()).hoverTarget(any());
    }
}
