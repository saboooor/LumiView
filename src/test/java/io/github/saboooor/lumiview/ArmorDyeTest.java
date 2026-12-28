package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ArmorDyeTest extends ItemComponentFixture {
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    @Test
    void keepsFractionalBrightnessUntilTheFinalCraftingStep() {
        var white = DyeColor.WHITE.getColor();
        var mix = new ItemComponents.DyeMix(Color.fromRGB(0xB2145A), white);
        assertEquals(0xD88BAE, ArmorDye.mix(mix, 1).asRGB());
        assertEquals("Current · ■ #B2145A\n1 dye · ■ #D88BAE", plain.serialize(ArmorDye.reading(mix, 1)));
        assertEquals(ArmorDye.reading(mix, 8), ArmorDye.reading(mix, 64));
        assertTrue(plain.serialize(ArmorDye.reading(mix, 64)).contains("\n8 dyes · "));
        assertEquals(Color.BLACK, ArmorDye.mix(new ItemComponents.DyeMix(Color.BLACK, Color.BLACK), 4));
    }

    @ParameterizedTest
    @EnumSource(DyeColor.class)
    void undyedArmorTakesTheDyeColorWithoutMixingInLeatherBrown(DyeColor dye) {
        var mix = new ItemComponents.DyeMix(null, dye.getColor());
        assertEquals(dye.getColor(), ArmorDye.mix(mix, 1));
        assertEquals(ArmorDye.reading(mix, 1), ArmorDye.reading(mix, 4));
        assertTrue(ArmorDye.pigment(Material.valueOf(dye.name() + "_DYE")));
    }

    @Test
    void restrictsThePreviewToVanillaTargetsAndAVisibleCraftingTable() {
        var labels = mock(ActivityLabels.class);
        var tool = new ArmorDye(labels);
        var player = mock(Player.class);
        var armor = mock(ItemStack.class);
        var dye = mock(ItemStack.class);
        when(dye.getType()).thenReturn(Material.LAPIS_LAZULI, Material.BLUE_DYE);
        when(dye.getAmount()).thenReturn(3);
        tool.inspect(player, dye);
        verifyNoInteractions(player);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(armor);
        when(armor.getType()).thenReturn(Material.IRON_HELMET, Material.WOLF_ARMOR);
        tool.inspect(player, dye);
        verify(player, never()).getEyeLocation();
        var world = mock(World.class);
        var block = mock(Block.class);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        var hit = new RayTraceResult(new Vector(1, 65, 3), block, BlockFace.NORTH);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false))).thenReturn(null, hit);
        when(block.getType()).thenReturn(Material.CRAFTER, Material.CRAFTING_TABLE);
        var mix = new ItemComponents.DyeMix(Color.RED, DyeColor.BLUE.getColor());
        components.when(() -> ItemComponents.dyeMix(armor, dye)).thenReturn(null, mix);
        for (int i = 0; i < 3; i++) tool.inspect(player, dye);
        verifyNoInteractions(labels);
        tool.inspect(player, dye);
        verify(labels).showPrivateText(player, new Location(world, 1, 65, 2.9), ArmorDye.reading(mix, 3), 100);
        verify(armor, never()).setItemMeta(any());
        verify(dye, never()).setAmount(anyInt());
        verify(block, never()).getState(anyBoolean());
    }
}
