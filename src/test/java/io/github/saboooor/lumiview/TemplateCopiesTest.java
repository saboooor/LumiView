package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class TemplateCopiesTest extends ItemComponentFixture {
    private static final Material TEMPLATE = Material.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE;
    private final ShapedRecipe recipe = mock(ShapedRecipe.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Map<Character, RecipeChoice> slots = new HashMap<>();
    private final ItemStack result = item(TEMPLATE, 2);
    private final Material copper = mock(Material.class);
    private final Material waxed = mock(Material.class);

    private static ItemStack item(Material type, int amount) {
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.getAmount()).thenReturn(amount);
        return item;
    }

    private static RecipeChoice choice(Material... types) {
        var choice = mock(RecipeChoice.MaterialChoice.class);
        when(choice.getChoices()).thenReturn(List.of(types));
        return choice;
    }

    @BeforeEach
    void setup() {
        when(copper.translationKey()).thenReturn("block.minecraft.copper_block");
        when(waxed.translationKey()).thenReturn("block.minecraft.waxed_copper_block");
        when(recipe.getResult()).thenReturn(result);
        when(recipe.getShape()).thenReturn(new String[]{"abc", "def", "ghi"});
        when(recipe.getChoiceMap()).thenReturn(slots);
        var diamond = choice(Material.DIAMOND);
        for (char c = 'a'; c <= 'i'; c++) slots.put(c, diamond);
        slots.put('b', choice(TEMPLATE));
        slots.put('e', choice(copper, waxed));
    }

    @ParameterizedTest
    @ValueSource(chars = {'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i'})
    void rejectsMissingOrCustomSlotsAndNeverTestsArbitraryPredicates(char key) {
        assertEquals(List.of(copper, waxed), TemplateCopies.centers(recipe, TEMPLATE));
        slots.remove(key);
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        var predicate = mock(RecipeChoice.class);
        slots.put(key, predicate);
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        verifyNoInteractions(predicate);
    }

    @Test
    void requiresAPlainTwoTemplateResultAndAFullDiamondGrid() {
        assertTrue(TemplateCopies.centers(null, TEMPLATE).isEmpty());
        when(result.getAmount()).thenReturn(1, 2);
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        when(result.hasItemMeta()).thenReturn(true, false);
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        when(result.getType()).thenReturn(Material.PAPER, TEMPLATE);
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        when(recipe.getShape()).thenReturn(new String[]{"abc", "def"}, new String[]{"abc", "def", "gh"},
                new String[]{"abc", "def", "ghi"});
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        slots.put('a', choice(Material.DIAMOND, Material.COAL));
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        slots.put('a', choice(Material.DIAMOND));
        slots.put('e', choice(Material.DIAMOND));
        assertTrue(TemplateCopies.centers(recipe, TEMPLATE).isEmpty());
        slots.put('e', choice(Material.NETHERRACK));
        assertEquals(List.of(Material.NETHERRACK), TemplateCopies.centers(recipe, TEMPLATE));
    }

    @Test
    void multipleCopiesReuseOneTemplateAndCombineEitherCenterWithoutCountingConcealedItems() {
        var paper = item(Material.PAPER, 4);
        var hidden = item(Material.DIAMOND, 30);
        var diamonds = item(Material.DIAMOND, 21);
        var storage = new ItemStack[]{diamonds, null, item(waxed, 2), item(copper, 1), hidden};
        components.when(() -> ItemComponents.hidesName(hidden)).thenReturn(true);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(inventory.getStorageContents()).thenReturn(storage);
        var plain = PlainTextComponentSerializer.plainText();
        var text = plain.serialize(TemplateCopies.reading(inventory, List.of(copper, waxed)));
        assertTrue(text.startsWith("4 extra copies\nTop middle · 1 template\nCenter · 4 × "), text);
        assertTrue(text.endsWith(" · Need 1\nOther slots · 28 diamonds · Need 7"), text);
        when(paper.getAmount()).thenReturn(3);
        text = plain.serialize(TemplateCopies.reading(inventory, List.of(copper, waxed)));
        assertTrue(text.endsWith(" · Ready\nOther slots · 21 diamonds · Ready"), text);
        verify(inventory, never()).getArmorContents();
        verify(inventory, never()).setItemInOffHand(any());
        verify(diamonds, never()).setAmount(anyInt());
    }

    @Test
    void checksVisibilityAndTheActualTableBeforeLookingUpTheCurrentRecipeByKey() {
        var player = mock(Player.class);
        var labels = mock(ActivityLabels.class);
        var tool = new TemplateCopies(labels);
        var held = item(TEMPLATE, 1);
        var server = mock(Server.class);
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true, false);
        tool.inspect(player, held);
        tool.inspect(player, item(Material.DIAMOND, 1));
        verifyNoInteractions(player);
        var world = mock(World.class);
        var block = mock(Block.class);
        when(player.getServer()).thenReturn(server);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.hasDiscoveredRecipe(TEMPLATE.getKey())).thenReturn(true);
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(block.getType()).thenReturn(Material.SMITHING_TABLE, Material.CRAFTING_TABLE);
        when(world.rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false)))
                .thenReturn(null, new RayTraceResult(new Vector(1, 65, 4), block, BlockFace.NORTH));
        tool.inspect(player, held);
        tool.inspect(player, held);
        verifyNoInteractions(server, inventory);
        when(server.getRecipe(TEMPLATE.getKey())).thenReturn(null, recipe);
        tool.inspect(player, held);
        verifyNoInteractions(labels, inventory);
        var offhand = item(copper, 1);
        when(inventory.getItemInOffHand()).thenReturn(offhand);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{held});
        tool.inspect(player, held);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(eq(player), eq(new Location(world, 1, 65, 3.9)), text.capture(), eq(100));
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text.getValue())
                .endsWith(" · Ready\nOther slots · 7 diamonds · Need 7"));
        verify(server, times(2)).getRecipe(TEMPLATE.getKey());
        verify(block, never()).getState(anyBoolean());
        verify(held, never()).setAmount(anyInt());
    }
}
