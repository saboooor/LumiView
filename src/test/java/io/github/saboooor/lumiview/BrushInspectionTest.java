package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.DyeColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.block.banner.Pattern;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

class BrushInspectionTest {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final BrushInspection tool = new BrushInspection(labels, true, true, false, false, false);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block block = mock(Block.class);
    private final DecoratedPot pot = mock(DecoratedPot.class);
    private final ItemStack brush = mock(ItemStack.class);
    private final ItemStack book = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(book);
        when(book.getType()).thenReturn(Material.AIR);
        when(brush.getType()).thenReturn(Material.BRUSH);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 2));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(new RayTraceResult(new Vector(1, 65, 5), block, BlockFace.NORTH));
        when(block.getType()).thenReturn(Material.DECORATED_POT);
        when(block.getState(false)).thenReturn(pot);
    }

    private void sherd(Side side, String key) {
        var item = mock(Material.class);
        when(item.translationKey()).thenReturn("item.minecraft." + key);
        when(pot.getSherd(side)).thenReturn(item);
    }

    @Test
    void reportsTheCraftingGridInOrderWithoutReadingContentsOrDisturbingLoot() {
        sherd(Side.LEFT, "brick");
        sherd(Side.RIGHT, "prize_pottery_sherd");
        sherd(Side.FRONT, "heart_pottery_sherd");
        sherd(Side.BACK, "archer_pottery_sherd");
        tool.inspect(player, brush);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(eq(player), eq(new Location(world, 1, 65, 4.9)), text.capture(), eq(100));
        assertEquals(List.of("item.minecraft.archer_pottery_sherd", "item.minecraft.brick",
                "item.minecraft.prize_pottery_sherd", "item.minecraft.heart_pottery_sherd"),
                text.getValue().children().stream().map(line -> (TranslatableComponent) line.children().getLast())
                        .map(TranslatableComponent::key).toList());
        verify(pot, never()).getInventory();
        verify(pot, never()).getSnapshotInventory();
        verify(pot, never()).getLootTable();
        verify(pot, never()).update();
        verify(brush, never()).setItemMeta(any());
    }

    @Test
    void offhandNotebookKeepsThePotLayoutAndCountsRepeatedSherdsOncePerSide() {
        var heart = mock(Material.class);
        var brick = mock(Material.class);
        when(heart.name()).thenReturn("HEART_POTTERY_SHERD");
        when(brick.name()).thenReturn("BRICK");
        when(heart.translationKey()).thenReturn("heart");
        when(brick.translationKey()).thenReturn("brick");
        when(pot.getSherd(Side.BACK)).thenReturn(heart);
        when(pot.getSherd(Side.RIGHT)).thenReturn(heart);
        when(pot.getSherd(Side.LEFT)).thenReturn(brick);
        when(pot.getSherd(Side.FRONT)).thenReturn(brick);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        try (var components = mockStatic(ItemComponents.class)) {
            tool.inspect(player, brush);
            components.verify(() -> ItemComponents.hidesName(book));
        }
        var note = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(note.capture());
        var buttons = note.getValue().children();
        assertEquals(ClickEvent.copyToClipboard("?2x =heart_pottery_sherd\n?2x =brick"), buttons.getLast().clickEvent());
        var preview = ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(same(player), any(), preview.capture(), eq(100));
        var tooltip = buttons.stream().filter(button -> button.hoverEvent() != null).findFirst().orElseThrow();
        assertEquals(preview.getValue(), tooltip.hoverEvent().value());
        for (var side : Side.values()) verify(pot).getSherd(side);
        verify(pot, never()).getInventory();
        verify(pot, never()).getLootTable();
        verify(book, never()).getItemMeta();
        verify(book, never()).setItemMeta(any());
        verify(brush, never()).setAmount(anyInt());
    }

    @Test
    void theOrdinaryInspectionStillWorksWithoutRecordingANote() {
        for (var side : Side.values()) sherd(side, "brick");
        tool.inspect(player, brush);
        when(book.getType()).thenReturn(Material.WRITTEN_BOOK, Material.WRITABLE_BOOK);
        tool.inspect(player, brush);
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.hidesName(book)).thenReturn(true, false);
            tool.inspect(player, brush);
            when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
            tool.inspect(player, brush);
        }
        verify(labels, times(4)).showPrivateText(same(player), any(), any(), eq(100));
        verify(player, never()).sendMessage(any(Component.class));
    }

    @Test
    void plainBannerInTheNotebookCopiesOnlyTheBaseColor() {
        var banner = mock(Banner.class);
        when(banner.getBaseColor()).thenReturn(DyeColor.LIGHT_BLUE);
        when(book.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(block.getType()).thenReturn(Material.LIGHT_BLUE_WALL_BANNER);
        when(block.getState(false)).thenReturn(banner);
        var item = mock(ItemStack.class);
        var name = Component.text("Light Blue Banner");
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(name));
        try (var stacks = mockStatic(ItemStack.class); var components = mockStatic(ItemComponents.class)) {
            stacks.when(() -> ItemStack.of(Material.LIGHT_BLUE_BANNER)).thenReturn(item);
            tool.inspect(player, brush);
            components.verify(() -> ItemComponents.hidesName(book));
        }
        var note = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(note.capture());
        assertEquals("Private banner [Layers] [Colors]", PlainTextComponentSerializer.plainText().serialize(note.getValue()));
        assertEquals(name, note.getValue().children().getFirst().hoverEvent().value());
        assertEquals(ClickEvent.copyToClipboard("?1x =light_blue_banner"), note.getValue().children().getLast().clickEvent());
        verify(banner).getPatterns();
        verify(banner, never()).update();
        verify(book, never()).setItemMeta(any());
    }

    @Test
    void aDesignUsesOneDyePerLayerAndOneOfEachReusablePattern() {
        var red = mock(Pattern.class);
        var yellow = mock(Pattern.class);
        var border = mock(Pattern.class);
        when(red.getColor()).thenReturn(DyeColor.RED);
        when(yellow.getColor()).thenReturn(DyeColor.YELLOW);
        when(border.getColor()).thenReturn(DyeColor.RED);
        var preview = Component.text("Design");
        try (var components = mockStatic(ItemComponents.class)) {
            components.when(() -> ItemComponents.loomSlot(red)).thenReturn(Material.CREEPER_BANNER_PATTERN);
            components.when(() -> ItemComponents.loomSlot(yellow)).thenReturn(Material.SKULL_BANNER_PATTERN);
            components.when(() -> ItemComponents.loomSlot(border)).thenReturn(Material.AIR);
            var note = BrushInspection.bannerNote(Material.BLACK_BANNER, List.of(red, border, yellow, red), preview);
            assertEquals(preview, note.children().getFirst().hoverEvent().value());
            assertEquals(List.of(ClickEvent.copyToClipboard("?1x =black_banner\n?3x =red_dye\n?1x =yellow_dye"),
                    ClickEvent.copyToClipboard("?1x =creeper_banner_pattern\n?1x =skull_banner_pattern")),
                    note.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
        }
    }

    @Test
    void designsBeyondTheLoomLimitAndUnobtainableLayersGiveNoPartialLists() {
        var unknown = mock(Pattern.class);
        var preview = Component.text("Design");
        var plain = PlainTextComponentSerializer.plainText();
        try (var components = mockStatic(ItemComponents.class)) {
            var longDesign = BrushInspection.bannerNote(Material.BLUE_BANNER, java.util.Collections.nCopies(7, unknown), preview);
            assertTrue(plain.serialize(longDesign).contains("loom limit"));
            assertTrue(longDesign.children().stream().allMatch(c -> c.clickEvent() == null));
            components.verifyNoInteractions();
            var missing = BrushInspection.bannerNote(Material.BLUE_BANNER, List.of(unknown), preview);
            assertTrue(plain.serialize(missing).contains("Unknown pattern"));
            assertTrue(missing.children().stream().allMatch(c -> c.clickEvent() == null));
        }
    }

    @Test
    void numbersTheFirstSixPatternsAndCountsExtraLayers() {
        var lines = List.<Component>of(Component.text("Blue Banner"), Component.text("Red Border"),
                Component.text("Gray Cross"), Component.text("Red Border"), Component.text("Orange Flower Charge"),
                Component.text("Black Roundel"), Component.text("White Skull Charge"), Component.text("Extra"));
        var plain = PlainTextComponentSerializer.plainText();
        assertEquals("Blue Banner\n1 · Red Border\n2 · Gray Cross\n3 · Red Border\n4 · Orange Flower Charge"
                + "\n5 · Black Roundel\n6 · White Skull Charge\n+2 more", plain.serialize(BrushInspection.layerText(lines, 8)));
        assertEquals(lines.getFirst(), BrushInspection.layerText(lines, 0));
        assertNull(BrushInspection.layerText(List.of(), 1));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"BLUE_BANNER", "BLUE_WALL_BANNER"})
    void plainBannersShowTheBaseColorAndHaveAnIndependentSwitch(Material type) {
        when(block.getType()).thenReturn(type);
        var banner = mock(Banner.class);
        when(banner.getBaseColor()).thenReturn(DyeColor.BLUE);
        when(block.getState(false)).thenReturn(banner);
        new BrushInspection(labels, true, false, false, false, false).inspect(player, brush);
        verify(block, never()).getState(false);
        var item = mock(ItemStack.class);
        Component name = Component.text("Blue Banner");
        when(item.computeTooltipLines(any(), same(player))).thenReturn(List.of(name));
        try (var stacks = mockStatic(ItemStack.class)) {
            stacks.when(() -> ItemStack.of(Material.BLUE_BANNER)).thenReturn(item);
            new BrushInspection(labels, false, true, false, false, false).inspect(player, brush);
        }
        verify(labels).showPrivateText(player, new Location(world, 1, 65, 4.9), name, 100);
        verify(banner, never()).setPatterns(any());
        verify(banner, never()).update();
    }

    @Test
    void onlyHandheldBannersAndShieldsOfferLoomDesigns() {
        for (DyeColor color : DyeColor.values()) {
            assertTrue(BrushInspection.hasDesign(Material.valueOf(color.name() + "_BANNER")));
            assertFalse(BrushInspection.hasDesign(Material.valueOf(color.name() + "_WALL_BANNER")));
        }
        assertTrue(BrushInspection.hasDesign(Material.SHIELD));
        assertFalse(BrushInspection.hasDesign(Material.FLOWER_BANNER_PATTERN));
        assertFalse(BrushInspection.hasDesign(Material.DECORATED_POT));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"SHIELD", "LIGHT_BLUE_BANNER"})
    void readsOnlyTheHeldDesignWhenTheBrushIsInTheOffhand(Material type) {
        var held = mock(ItemStack.class);
        when(held.getType()).thenReturn(type);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(brush);
        new BrushInspection(labels, true, false, false, false, false).inspect(player, held);
        verifyNoInteractions(inventory);
        when(brush.getType()).thenReturn(Material.FEATHER, Material.BRUSH);
        tool.inspect(player, held);
        verify(player, never()).getEyeLocation();
        when(player.isChunkSent(0L)).thenReturn(false, true);
        var design = Component.text("Light Blue Banner");
        try (var reader = mockStatic(BrushInspection.class)) {
            reader.when(() -> BrushInspection.hasDesign(type)).thenCallRealMethod();
            reader.when(() -> BrushInspection.design(held, player)).thenReturn(null, design);
            tool.inspect(player, held);
            reader.verify(() -> BrushInspection.design(held, player), never());
            tool.inspect(player, held);
            verifyNoInteractions(labels);
            tool.inspect(player, held);
        }
        verify(labels).showPrivateText(player, new Location(world, 1, 65, 4.9), design, 100);
        verify(block, never()).getState(anyBoolean());
        verifyNoInteractions(pot);
        verify(brush, never()).setAmount(anyInt());
        verify(held, never()).setItemMeta(any());
    }

    @Test
    void theOffhandBrushReadsThePotInHandEvenWhenBannersAreDisabled() {
        var held = mock(ItemStack.class);
        when(held.getType()).thenReturn(Material.DECORATED_POT);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(brush);
        new BrushInspection(labels, false, true, false, false, false).inspect(player, held);
        verifyNoInteractions(inventory);
        var potsOnly = new BrushInspection(labels, true, false, false, false, false);
        when(brush.getType()).thenReturn(Material.STICK, Material.BRUSH);
        potsOnly.inspect(player, held);
        verify(player, never()).getEyeLocation();
        Component recipe = Component.text("Pot recipe");
        try (var reader = mockStatic(BrushInspection.class)) {
            reader.when(() -> BrushInspection.heldRecipe(held)).thenReturn(null, recipe);
            potsOnly.inspect(player, held);
            verifyNoInteractions(labels);
            potsOnly.inspect(player, held);
        }
        verify(labels).showPrivateText(player, new Location(world, 1, 65, 4.9), recipe, 100);
        verify(block, never()).getState(anyBoolean());
        verifyNoInteractions(pot);
        verify(held, never()).getItemMeta();
        verify(brush, never()).setAmount(anyInt());
    }

    @Test
    void ignoresOtherItemsUnsentBlocksAndNonPots() {
        when(brush.getType()).thenReturn(Material.FEATHER, Material.BRUSH);
        tool.inspect(player, brush);
        verify(player, never()).getEyeLocation();
        when(player.isChunkSent(0L)).thenReturn(false, true);
        tool.inspect(player, brush);
        when(block.getType()).thenReturn(Material.FLOWER_POT);
        tool.inspect(player, brush);
        verify(world).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
        verify(block, never()).getState(false);
        verifyNoInteractions(labels, pot);
    }
}
