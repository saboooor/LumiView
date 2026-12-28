package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.File;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlacementCategoriesTest {
    @TempDir File folder;

    private PlacedItems placements(YamlConfiguration config) {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.namespace()).thenReturn("lumiview");
        when(plugin.getDataFolder()).thenReturn(folder);
        return new PlacedItems(plugin, config);
    }

    @ParameterizedTest
    @CsvSource({"place-books,WRITTEN_BOOK", "place-bottles,GLASS_BOTTLE", "place-foods,APPLE",
            "place-treasures,DIAMOND", "place-tools,IRON_PICKAXE", "place-samples,OAK_PLANKS", "place-plants,POPPY",
            "place-discs,MUSIC_DISC_11", "place-lanterns,SOUL_LANTERN", "place-artifacts,HEART_POTTERY_SHERD",
            "place-dyes,LIGHT_BLUE_DYE", "place-arrows,TIPPED_ARROW"})
    void pullingCannotBypassADisabledPlacementCategory(String setting, Material material) {
        var config = new YamlConfiguration();
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        when(item.getAmount()).thenReturn(1);
        when(item.clone()).thenReturn(item);
        var display = new PlacedStack(List.of(item));
        assertTrue(placements(config).canMove(display));
        config.set(setting, false);
        assertFalse(placements(config).canMove(display));
    }

    @ParameterizedTest
    @CsvSource({"place-books,WRITTEN_BOOK", "place-bottles,HONEY_BOTTLE", "place-foods,CARROT", "place-treasures,DIAMOND"})
    void onlyTheDisabledCategoryPassesThroughInBothHands(String setting, Material disabled) {
        YamlConfiguration config = new YamlConfiguration();
        config.set(setting, false);
        var items = placements(config);
        Player player = mock(Player.class);
        when(player.isSneaking()).thenReturn(true);
        Block support = mock(Block.class);
        BlockData data = mock(BlockData.class);
        when(support.getBlockData()).thenReturn(data);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        for (Material type : List.of(Material.WRITTEN_BOOK, Material.HONEY_BOTTLE, Material.CARROT, Material.DIAMOND)) {
            ItemStack stack = mock(ItemStack.class);
            when(stack.getType()).thenReturn(type);
            when(stack.getAmount()).thenReturn(1);
            when(stack.clone()).thenReturn(stack);
            // Both hands must reserve the gesture on an existing model even when adding is disabled.
            assertTrue(PlacedItems.addingGesture(player, stack));
            assertEquals(type != disabled, new PlacedItems.Categories(config).allows(stack));
            for (EquipmentSlot hand : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
                var click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, stack, support, BlockFace.UP, hand);
                assertEquals(type != disabled, items.handlesPlacement(click));
                if (type == disabled) {
                    if (hand == EquipmentSlot.OFF_HAND) click.setUseItemInHand(Event.Result.DENY);
                    Event.Result blockUse = click.useInteractedBlock(), handUse = click.useItemInHand();
                    items.place(click);
                    assertEquals(blockUse, click.useInteractedBlock());
                    assertEquals(handUse, click.useItemInHand());
                    verify(stack, never()).setAmount(anyInt());
                }
            }
            // Saved records remain valid regardless of which new placements are enabled.
            assertNull(new PlacedStack(List.of(stack)).withoutTop());
        }
    }

    @Test
    void treasuresRequireSneakingAndTheTopOfAFullSupport() {
        Player player = mock(Player.class);
        Block support = mock(Block.class);
        BlockData data = mock(BlockData.class);
        when(support.getBlockData()).thenReturn(data);
        var gem = mock(ItemStack.class);
        when(gem.getType()).thenReturn(Material.AMETHYST_SHARD);
        when(gem.getAmount()).thenReturn(1);
        var top = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, gem, support, BlockFace.UP, EquipmentSlot.HAND);
        when(player.isSneaking()).thenReturn(true);
        assertFalse(PlacedItems.isPlacement(top));
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        assertTrue(PlacedItems.isPlacement(top));
        assertFalse(PlacedItems.isPlacement(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                gem, support, BlockFace.WEST, EquipmentSlot.HAND)));
        when(player.isSneaking()).thenReturn(false);
        assertFalse(PlacedItems.isPlacement(top));
        assertFalse(PlacedItems.addingGesture(player, gem));
    }

    @ParameterizedTest
    @CsvSource({"COPPER_HOE,place-tools,STICK", "CLOCK,place-tools,STICK", "OAK_PLANKS,place-samples,STICK",
            "MUSIC_DISC_BLOCKS,place-discs,STICK", "MUSIC_DISC_OTHERSIDE,place-discs,STICK",
            "ARROW,place-arrows,STICK", "SPECTRAL_ARROW,place-arrows,STICK", "TIPPED_ARROW,place-arrows,STICK",
            "RED_DYE,place-dyes,STICK", "LIGHT_GRAY_DYE,place-dyes,STICK",
            "ANGLER_POTTERY_SHERD,place-artifacts,STICK", "FLOW_BANNER_PATTERN,place-artifacts,STICK",
            "BOLT_ARMOR_TRIM_SMITHING_TEMPLATE,place-artifacts,STICK", "NETHERITE_UPGRADE_SMITHING_TEMPLATE,place-artifacts,STICK",
            "STONE,place-samples,STICK", "COBBLED_DEEPSLATE,place-samples,STICK", "SMOOTH_QUARTZ,place-samples,STICK",
            "BLUE_WOOL,place-samples,STICK", "POPPY,place-plants,FLOWER_POT", "OAK_SAPLING,place-plants,FLOWER_POT",
            "LANTERN,place-lanterns,STICK", "WAXED_EXPOSED_COPPER_LANTERN,place-lanterns,STICK"})
    void twoHandGesturesLeaveNormalUseAloneWithoutTheMatchingTool(Material type, String option, Material required) {
        var config = new YamlConfiguration();
        var items = placements(config);
        Player player = mock(Player.class);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        ItemStack offhand = mock(ItemStack.class);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        Block support = mock(Block.class);
        BlockData data = mock(BlockData.class);
        when(support.getBlockData()).thenReturn(data);
        when(data.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
        var tool = mock(ItemStack.class);
        when(tool.getAmount()).thenReturn(1);
        when(tool.getType()).thenReturn(type);
        var click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, tool, support, BlockFace.UP, EquipmentSlot.HAND);
        when(offhand.getType()).thenReturn(required);
        assertFalse(items.handlesPlacement(click));
        when(player.isSneaking()).thenReturn(true);
        when(offhand.getType()).thenReturn(required == Material.STICK ? Material.FLOWER_POT : Material.STICK, required);
        assertFalse(items.handlesPlacement(click));
        assertTrue(items.handlesPlacement(click));
        assertFalse(items.handlesPlacement(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                tool, support, BlockFace.EAST, EquipmentSlot.HAND)));
        assertFalse(items.handlesPlacement(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                tool, support, BlockFace.UP, EquipmentSlot.OFF_HAND)));
        if (type.name().startsWith("MUSIC_DISC_")) {
            when(support.getType()).thenReturn(Material.JUKEBOX, Material.STONE);
            assertFalse(items.handlesPlacement(click));
            assertTrue(items.handlesPlacement(click));
        }
        config.set(option, false);
        assertFalse(placements(config).handlesPlacement(click));
        verify(tool, never()).setAmount(anyInt());
    }

    @Test
    void missingSettingsKeepEveryCategoryEnabled() {
        assertEquals(new PlacedItems.Categories(true, true, true, true, true, true, true, true, true, true, true, true),
                new PlacedItems.Categories(new YamlConfiguration()));
    }
}
