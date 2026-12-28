package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemFrame;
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
    void readsOnlyTheVisibleAimedPieceAndNeverChangesFrameOrTabletopContents() {
        var player = mock(Player.class);
        var labels = mock(ActivityLabels.class);
        var placed = mock(PlacedItems.class);
        var table = item(Material.CRAFTING_TABLE, 1);
        var template = item(TEMPLATE, 1);
        var tool = new TemplateCopies(labels, placed);
        var server = mock(Server.class);
        var world = mock(World.class);
        var box = mock(Interaction.class);
        var frame = mock(ItemFrame.class);
        var base = new Location(world, 1, 65, 4);
        var paper = item(Material.PAPER, 3);
        when(player.getServer()).thenReturn(server);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(paper);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{table});
        when(player.getEyeLocation()).thenReturn(new Location(world, 1, 65, 1));
        when(player.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(player.hasDiscoveredRecipe(TEMPLATE.getKey())).thenReturn(true);
        when(server.getRecipe(TEMPLATE.getKey())).thenReturn(recipe);
        when(frame.getFacing()).thenReturn(BlockFace.NORTH);
        when(frame.getItem()).thenReturn(template);
        when(frame.isVisible()).thenReturn(false, true);
        var aimed = new ArrayDeque<Entity>(List.of(frame, frame, box, box, box, frame));
        for (Entity target : List.of(frame, box)) {
            when(target.isTrackedBy(player)).thenReturn(true);
            when(player.canSee(target)).thenReturn(true);
            when(target.getLocation()).thenAnswer(call -> base.clone());
        }
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    Entity target = aimed.remove();
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(target) ? new RayTraceResult(base.toVector(), target) : null;
                });
        var pattern = item(Material.FLOW_BANNER_PATTERN, 1);
        when(placed.hoverTarget(box)).thenReturn(null, new PlacedItems.HoverTarget(base, pattern, 0),
                new PlacedItems.HoverTarget(base, template, 0));
        components.when(() -> ItemComponents.hidesName(template)).thenReturn(true, false);
        tool.inspect(player, table);
        verify(frame, never()).getItem();
        for (int i = 0; i < 3; i++) tool.inspect(player, table);
        verifyNoInteractions(server, labels, inventory);
        tool.inspect(player, table);
        var text = ArgumentCaptor.forClass(Component.class);
        verify(labels).showPrivateText(eq(player), eq(base.clone().add(0, 1, 0)), text.capture(), eq(100));
        assertTrue(PlainTextComponentSerializer.plainText().serialize(text.getValue()).startsWith("3 extra copies"));
        new TemplateCopies(labels, null).inspect(player, table);
        verify(labels).showPrivateText(player, base.clone().subtract(0, .35, .2), text.getValue(), 100);
        verify(frame, never()).setItem(any());
        verify(template, never()).setAmount(anyInt());
        verify(paper, never()).setAmount(anyInt());
        verify(placed, times(3)).hoverTarget(box);
        verifyNoMoreInteractions(placed);
    }

    @Test
    void checksVisibilityAndTheActualTableBeforeLookingUpTheCurrentRecipeByKey() {
        var player = mock(Player.class);
        var labels = mock(ActivityLabels.class);
        var tool = new TemplateCopies(labels, null);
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
