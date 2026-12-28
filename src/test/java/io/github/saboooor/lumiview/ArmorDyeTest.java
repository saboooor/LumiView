package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Interaction;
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
    void combinesAllSlotsAtOnceWithRepeatedColorsAndOptionalExistingPigment() {
        var armor = mock(ItemStack.class);
        var red = mock(ItemStack.class);
        var blue = mock(ItemStack.class);
        var slots = List.of(red, blue, blue);
        assertNull(ArmorDye.palette(armor, List.of()));
        assertNull(ArmorDye.palette(armor, java.util.Collections.nCopies(9, red)));
        assertNull(ArmorDye.palette(armor, slots));
        var undyed = new ItemComponents.DyeMix(null, Color.RED);
        components.when(() -> ItemComponents.dyeMix(armor, red)).thenReturn(undyed);
        assertNull(ArmorDye.palette(armor, slots));
        components.when(() -> ItemComponents.dyePigment(blue)).thenReturn(Color.BLUE);
        assertEquals("Undyed\n3 dyes ■ ■ ■\nMix · ■ #7F00FF", plain.serialize(ArmorDye.palette(armor, slots)));
        components.when(() -> ItemComponents.dyeMix(armor, red)).thenReturn(new ItemComponents.DyeMix(Color.LIME, Color.RED));
        assertEquals("Current · ■ #00FF00\n3 dyes ■ ■ ■\nMix · ■ #7E7EFF", plain.serialize(ArmorDye.palette(armor, slots)));
        assertEquals(ArmorDye.mix(Color.LIME, List.of(Color.BLUE, Color.RED, Color.BLUE)),
                ArmorDye.mix(Color.LIME, List.of(Color.RED, Color.BLUE, Color.BLUE)));
        verifyNoInteractions(armor, red, blue);
    }

    @Test
    void onlyAnAimedDyePaletteWithAnEmptyOffhandShowsThePrivateMix() {
        var placed = mock(PlacedItems.class);
        var labels = mock(ActivityLabels.class);
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var armor = mock(ItemStack.class);
        var offhand = mock(ItemStack.class);
        var dye = mock(ItemStack.class);
        var display = mock(PlacedStack.class);
        var box = mock(Interaction.class);
        var eye = new Location(null, 3, 65, 0);
        var point = new Location(null, 3, 64, 3);
        when(armor.getType()).thenReturn(Material.LEATHER_HORSE_ARMOR);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(offhand.isEmpty()).thenReturn(false, true);
        when(player.getEyeLocation()).thenReturn(eye);
        when(placed.hasNearbyHitboxes(eye, 6)).thenReturn(false, true);
        when(placed.displayAt(box)).thenReturn(null, display);
        when(display.dyes()).thenReturn(false, true);
        when(display.items()).thenReturn(List.of(dye));
        when(box.getLocation()).thenReturn(point.clone());
        var tool = new ArmorDye(labels, placed, true);
        new ArmorDye(labels, null, true).inspect(player, armor);
        verifyNoInteractions(player);
        tool.inspect(player, armor);
        verifyNoInteractions(placed);
        try (var sight = mockStatic(Sightline.class)) {
            sight.when(() -> Sightline.trace(player, eye, 6, Interaction.class))
                    .thenReturn(null, new RayTraceResult(point.toVector(), box));
            for (int i = 0; i < 4; i++) tool.inspect(player, armor);
            verify(display, never()).items();
            tool.inspect(player, armor);
            verifyNoInteractions(labels);
            components.when(() -> ItemComponents.dyeMix(armor, dye)).thenReturn(new ItemComponents.DyeMix(null, Color.BLUE));
            tool.inspect(player, armor);
            var text = ArmorDye.palette(armor, List.of(dye));
            assertEquals("Undyed\n1 dye ■\nMix · ■ #0000FF", plain.serialize(text));
            verify(labels).showPrivateText(player, point.add(0, 1, 0), text, 100);
            verify(armor, never()).setItemMeta(any());
            verifyNoInteractions(dye);
        }
    }

    @Test
    void packedColorsUseOneSlotPerUnitAndRequireEveryIngredientToBeVisible() {
        var armor = mock(ItemStack.class);
        var bundle = mock(ItemStack.class);
        var red = mock(ItemStack.class);
        var blue = mock(ItemStack.class);
        var extra = mock(ItemStack.class);
        when(red.getType()).thenReturn(Material.RED_DYE);
        when(blue.getType()).thenReturn(Material.BLUE_DYE);
        when(extra.getType()).thenReturn(Material.LAPIS_LAZULI);
        when(extra.getAmount()).thenReturn(1);
        when(red.getAmount()).thenReturn(3);
        when(blue.getAmount()).thenReturn(5);
        components.when(() -> ItemComponents.dyeMix(armor, red)).thenReturn(new ItemComponents.DyeMix(null, Color.RED));
        components.when(() -> ItemComponents.dyePigment(red)).thenReturn(Color.RED);
        assertNull(ArmorDye.bundle(armor, bundle));
        components.when(() -> ItemComponents.packedContents(bundle))
                .thenReturn(List.of()).thenReturn(List.of(red, extra)).thenReturn(List.of(red, blue));
        assertNull(ArmorDye.bundle(armor, bundle));
        assertNull(ArmorDye.bundle(armor, bundle));
        assertNull(ArmorDye.bundle(armor, bundle));
        components.when(() -> ItemComponents.dyePigment(blue)).thenReturn(Color.BLUE);
        assertEquals(ArmorDye.palette(armor, List.of(red, red, red, blue, blue, blue, blue, blue)),
                ArmorDye.bundle(armor, bundle));
        assertNull(DisplaySupplies.unpack(bundle, 0));
        for (int amount : new int[]{6, 0, -1, Integer.MAX_VALUE}) {
            when(blue.getAmount()).thenReturn(amount);
            assertNull(ArmorDye.bundle(armor, bundle));
        }
        verify(blue, never()).setAmount(anyInt());
        verify(red, never()).setAmount(anyInt());
        verifyNoInteractions(armor, bundle);
    }

    @Test
    void checksPackedDyesOnlyWithStorageEnabledAndOnlyAfterFindingASurface() {
        var labels = mock(ActivityLabels.class);
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var armor = mock(ItemStack.class);
        var bundle = mock(ItemStack.class);
        var dye = mock(ItemStack.class);
        when(bundle.getType()).thenReturn(Material.LIME_BUNDLE);
        when(dye.getType()).thenReturn(Material.LIME_DYE);
        when(dye.getAmount()).thenReturn(1);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(armor);
        when(armor.getType()).thenReturn(Material.IRON_HELMET, Material.LEATHER_HELMET);
        new ArmorDye(labels, null, false).inspect(player, bundle);
        verifyNoInteractions(player);
        var tool = new ArmorDye(labels, null, true);
        tool.inspect(player, bundle);
        verify(player, never()).getEyeLocation();
        var eye = new Location(null, 1, 64, 1);
        var label = eye.clone().add(0, .1, 2);
        when(player.getEyeLocation()).thenReturn(eye);
        var hit = new RayTraceResult(label.toVector(), mock(Block.class), BlockFace.NORTH);
        try (var sight = mockStatic(Sightline.class)) {
            sight.when(() -> Sightline.block(player, eye, 6)).thenReturn(null, hit);
            sight.when(() -> Sightline.label(eye, hit)).thenReturn(label);
            tool.inspect(player, bundle);
            components.verifyNoInteractions();
            components.when(() -> ItemComponents.packedContents(bundle)).thenReturn(List.of(dye));
            components.when(() -> ItemComponents.dyeMix(armor, dye)).thenReturn(new ItemComponents.DyeMix(null, Color.LIME));
            tool.inspect(player, bundle);
            verify(labels).showPrivateText(player, label, ArmorDye.palette(armor, List.of(dye)), 100);
            verify(inventory, never()).setItemInMainHand(any());
            verify(inventory, never()).setItemInOffHand(any());
        }
    }

    @Test
    void restrictsThePreviewToVanillaTargetsAndAVisibleCraftingTable() {
        var labels = mock(ActivityLabels.class);
        var tool = new ArmorDye(labels, null, false);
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
