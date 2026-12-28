package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AnvilEstimateTest {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final AnvilEstimate listener = new AnvilEstimate(labels);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block target = mock(Block.class);
    private final ItemStack gear = mock(ItemStack.class);
    private final ItemStack material = mock(ItemStack.class);
    private final Damageable meta = mock(Damageable.class);
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(gear);
        when(inventory.getItemInOffHand()).thenReturn(material);
        when(gear.isRepairableBy(material)).thenReturn(true);
        when(gear.getItemMeta()).thenReturn(meta);
        when(gear.computeTooltipLines(any(), any())).thenReturn(List.of(Component.translatable("item.durability")));
        when(meta.hasDamage()).thenReturn(true);
        when(meta.hasMaxDamage()).thenReturn(true);
        when(meta.getMaxDamage()).thenReturn(250);
        when(meta.getDamage()).thenReturn(249);
        when(material.getAmount()).thenReturn(4);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 64.5, 2));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(1, 64.5, 5), target, BlockFace.NORTH));
        when(target.getType()).thenReturn(Material.ANVIL);
        when(target.getLocation()).thenAnswer(call -> new Location(world, 1, 64, 5));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"ANVIL", "CHIPPED_ANVIL", "DAMAGED_ANVIL"})
    void roundsEachPieceDownAndShowsOnlyTheOwnerAPrivateEstimate(Material anvil) {
        when(target.getType()).thenReturn(anvil);
        listener.onSneak(sneak);
        Component expected = Component.text("Durability · 1 → 249/250", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("5 needed · 4 held", NamedTextColor.GOLD));
        verify(labels).showPrivateText(player, new Location(world, 1.5, 65.15, 5.5), expected, 60);
        verify(gear, never()).setItemMeta(any());
        verify(meta, never()).setDamage(anyInt());
        verify(material, never()).setAmount(anyInt());
        verify(target, never()).getState(anyBoolean());
        assertFalse(sneak.isCancelled());
    }

    @Test
    void capsTheRepairAtFullDurabilityEvenWithLargeCustomLimits() {
        when(meta.getMaxDamage()).thenReturn(Integer.MAX_VALUE);
        when(meta.getDamage()).thenReturn(1);
        Component expected = Component.text("Durability · 2147483646 → 2147483647/2147483647", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("1 needed · 32 held", NamedTextColor.GREEN));
        assertEquals(expected, AnvilEstimate.estimate(gear, 32));
        when(meta.getMaxDamage()).thenReturn(3);
        assertNull(AnvilEstimate.estimate(gear, 32));
    }

    @Test
    void skipsUndamagedHiddenAndUnbreakableGearAndHiddenMaterials() {
        when(meta.isUnbreakable()).thenReturn(true, false);
        when(meta.getDamage()).thenReturn(0, 249);
        when(meta.isHideTooltip()).thenReturn(true, false);
        listener.onSneak(sneak);
        listener.onSneak(sneak);
        listener.onSneak(sneak);
        var hidden = mock(ItemMeta.class);
        when(material.hasItemMeta()).thenReturn(true);
        when(material.getItemMeta()).thenReturn(hidden);
        when(hidden.isHideTooltip()).thenReturn(true);
        listener.onSneak(sneak);
        verifyNoInteractions(labels);
    }

    @Test
    void skipsItemsThatSuppressOnlyTheDurabilityLine() {
        when(gear.computeTooltipLines(any(), any())).thenReturn(List.of(Component.text("Secret tool")));
        listener.onSneak(sneak);
        verifyNoInteractions(labels);
    }

    @Test
    void requiresATrackedAnvilAndAnActualMaterialRepairPair() {
        listener.onSneak(new PlayerToggleSneakEvent(player, false));
        when(material.isEmpty()).thenReturn(true, false);
        listener.onSneak(sneak);
        when(gear.isRepairableBy(material)).thenReturn(false, true);
        listener.onSneak(sneak);
        when(player.isChunkSent(0L)).thenReturn(false, true);
        listener.onSneak(sneak);
        verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        when(target.getType()).thenReturn(Material.STONE);
        listener.onSneak(sneak);
        verify(gear, never()).getItemMeta();
        verifyNoInteractions(labels);
    }
}
