package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.datacomponent.item.ItemEnchantments;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class RepairEstimatesTest extends ItemComponentFixture {
    private final ActivityLabels labels = mock(ActivityLabels.class);
    private final SneakInspections listener = new SneakInspections(List.of(new RepairEstimates(labels, true, true, true, true)));
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final Block target = mock(Block.class);
    private final ItemStack gear = mock(ItemStack.class);
    private final ItemStack material = mock(ItemStack.class);
    private final PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);

    @BeforeEach
    void setup() {
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(gear);
        when(inventory.getItemInOffHand()).thenReturn(material);
        when(gear.isRepairableBy(material)).thenReturn(true);
        components.when(() -> ItemComponents.materialRepair(gear)).thenReturn(true);
        components.when(() -> ItemComponents.wear(gear)).thenReturn(new ItemComponents.Wear(249, 250));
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
                .append(Component.newline()).append(Component.text("5 needed · 4 held", NamedTextColor.GOLD))
                .appendNewline().append(Component.text("Survival · 4 levels", NamedTextColor.GREEN));
        verify(labels).showPrivateText(player, new Location(world, 1.5, 65.15, 5.5), expected, 60);
        verify(gear, never()).setItemMeta(any());
        verify(gear, never()).computeTooltipLines(any(), any());
        verify(material, never()).setAmount(anyInt());
        verify(target, never()).getState(anyBoolean());
        assertFalse(sneak.isCancelled());
    }

    @Test
    void twoToolsAtASmithingTableUseOneTraceAndOnlyThePlayersCurrentGear() {
        var pick = mock(Material.class);
        when(pick.translationKey()).thenReturn("item.minecraft.iron_pickaxe");
        when(gear.getType()).thenReturn(pick);
        when(material.getType()).thenReturn(pick);
        when(gear.getAmount()).thenReturn(1);
        when(material.getAmount()).thenReturn(1);
        when(gear.isRepairableBy(material)).thenReturn(false);
        when(target.getType()).thenReturn(Material.SMITHING_TABLE);
        var empty = mock(ItemEnchantments.class);
        when(empty.enchantments()).thenReturn(Map.of());
        components.when(() -> ItemComponents.comparisonGear(gear)).thenReturn(true);
        components.when(() -> ItemComponents.comparisonGear(material)).thenReturn(true);
        components.when(() -> ItemComponents.visibleEnchantments(gear)).thenReturn(empty);
        components.when(() -> ItemComponents.visibleEnchantments(material)).thenReturn(empty);
        components.when(() -> ItemComponents.toolWear(gear)).thenReturn(new ItemComponents.Wear(249, 250));
        components.when(() -> ItemComponents.toolWear(material)).thenReturn(new ItemComponents.Wear(0, 250));

        listener.onSneak(sneak);
        var plain = PlainTextComponentSerializer.plainText();
        verify(labels).showPrivateText(same(player), eq(new Location(world, 1.5, 65.15, 5.5)),
                argThat(text -> plain.serialize(text).equals("Main · item.minecraft.iron_pickaxe · 1/250 durability\n"
                        + "Offhand · item.minecraft.iron_pickaxe · 250/250 durability\nNo enchantments")), eq(100));
        verify(world).rayTraceBlocks(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false));
        verify(player.getInventory(), never()).getItem(any(EquipmentSlot.class));
        clearInvocations(labels);
        components.when(() -> ItemComponents.visibleEnchantments(material)).thenReturn(null);
        listener.onSneak(sneak);
        verifyNoInteractions(labels);
        verify(gear, never()).setAmount(anyInt());
        verify(material, never()).setAmount(anyInt());
        verify(target, never()).getState(anyBoolean());
        assertFalse(sneak.isCancelled());
    }

    @Test
    void comparisonsOnlyIncludeVisibleArmorForTheSameSlotInViewerOrder() {
        var type = mock(Material.class);
        when(type.translationKey()).thenReturn("item.minecraft.diamond_chestplate");
        var wear = new ItemComponents.Wear(0, 100);
        var diamond = new GearComparison(type, wear, Map.of(), EquipmentSlot.CHEST, new ArmorStats(8, 2, 0));
        var plain = PlainTextComponentSerializer.plainText();
        var iron = new GearComparison(type, wear, Map.of(), EquipmentSlot.CHEST, new ArmorStats(6, 0, 0));
        assertTrue(plain.serialize(diamond.compare(iron)).contains("Armor 8 → 6 · Toughness 2 → 0"));
        assertTrue(plain.serialize(iron.compare(diamond)).contains("Armor 6 → 8 · Toughness 0 → 2"));
        var hidden = new GearComparison(type, wear, Map.of(), EquipmentSlot.CHEST, null);
        var boots = new GearComparison(type, wear, Map.of(), EquipmentSlot.FEET, new ArmorStats(3, 3, 10));
        for (var other : List.of(hidden, boots)) {
            assertFalse(plain.serialize(diamond.compare(other)).contains("Armor "));
            assertFalse(plain.serialize(other.compare(diamond)).contains("Armor "));
        }
    }

    @Test
    void emptyOffhandReadsOnlyTheMatchingWornSlotAtAVisibleTable() {
        var inventory = player.getInventory();
        when(material.isEmpty()).thenReturn(true);
        when(target.getType()).thenReturn(Material.SMITHING_TABLE);
        components.when(() -> ItemComponents.wornSlot(gear)).thenReturn(EquipmentSlot.CHEST);
        var worn = mock(ItemStack.class);
        var type = mock(Material.class);
        when(type.translationKey()).thenReturn("item.minecraft.iron_chestplate");
        var empty = mock(ItemEnchantments.class);
        when(empty.enchantments()).thenReturn(Map.of());
        for (var item : List.of(gear, worn)) {
            when(item.getType()).thenReturn(type);
            when(item.getAmount()).thenReturn(1);
            components.when(() -> ItemComponents.visibleEnchantments(item)).thenReturn(empty);
            components.when(() -> ItemComponents.toolWear(item)).thenReturn(new ItemComponents.Wear(5, 100));
        }
        when(inventory.getItem(EquipmentSlot.CHEST)).thenReturn(null, worn);
        when(player.isChunkSent(0L)).thenReturn(false);
        listener.onSneak(sneak);
        verify(inventory, never()).getItem(any(EquipmentSlot.class));
        when(player.isChunkSent(0L)).thenReturn(true);
        listener.onSneak(sneak);
        verifyNoInteractions(labels);
        listener.onSneak(sneak);
        verify(inventory, times(2)).getItem(EquipmentSlot.CHEST);
        verify(inventory, times(2)).getItem(any(EquipmentSlot.class));
        var plain = PlainTextComponentSerializer.plainText();
        verify(labels).showPrivateText(same(player), any(), argThat(text ->
                plain.serialize(text).contains("Worn · item.minecraft.iron_chestplate · 95/100")), eq(100));
        components.when(() -> ItemComponents.visibleEnchantments(worn)).thenReturn(null);
        listener.onSneak(sneak);
        verifyNoMoreInteractions(labels);
        verify(gear, never()).isRepairableBy(any());
        assertFalse(sneak.isCancelled());
    }

    @ParameterizedTest
    @ValueSource(strings = {"disabled", "main", "offhand", "unsent", "wrongTable"})
    void theSmithingGestureRequiresTwoCandidatesAndAVisibleStation(String reason) {
        when(target.getType()).thenReturn(reason.equals("wrongTable") ? Material.ANVIL : Material.SMITHING_TABLE);
        components.when(() -> ItemComponents.comparisonGear(gear)).thenReturn(!reason.equals("main"));
        components.when(() -> ItemComponents.comparisonGear(material)).thenReturn(!reason.equals("offhand"));
        if (reason.equals("unsent")) when(player.isChunkSent(0L)).thenReturn(false);
        var smith = new RepairEstimates(labels, false, false, false, !reason.equals("disabled"));
        smith.inspect(player, gear);
        verifyNoInteractions(labels);
        components.verify(() -> ItemComponents.visibleEnchantments(any()), never());
        if (!reason.equals("wrongTable")) verify(world, never()).rayTraceBlocks(any(), any(), anyDouble(), any(), anyBoolean());
    }

    @Test
    void chargesTwoLevelsForCombiningEvenWhenTheResultIsCapped() {
        pair();
        components.when(() -> ItemComponents.plainSacrifice(material)).thenReturn(true);
        components.when(() -> ItemComponents.wear(gear)).thenReturn(new ItemComponents.Wear(10, 250));
        components.when(() -> ItemComponents.priorWork(gear)).thenReturn(3);
        components.when(() -> ItemComponents.priorWork(material)).thenReturn(7);
        listener.onSneak(sneak);
        var expected = Component.text("Anvil · 250/250 durability", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("240 + 70 + 30 bonus · 90 excess", NamedTextColor.GOLD))
                .appendNewline().append(Component.text("Survival · 12 levels", NamedTextColor.GREEN));
        verify(labels).showPrivateText(eq(player), any(), eq(expected), eq(60));
    }

    @ParameterizedTest
    @CsvSource({"1,64,0,0,1 level", "62,64,31,7,39 levels", "63,64,31,7,40 levels · Too expensive",
            "249,2,1,0,3 levels", "249,64,0,0,5 levels", "249,1,2147483647,2147483647,2147483647 levels · Too expensive"})
    void costsUseBothPriorWorkValuesAndOnlyThePiecesActuallyConsumed(
            int damage, int held, int left, int right, String price) {
        components.when(() -> ItemComponents.wear(gear)).thenReturn(new ItemComponents.Wear(damage, 250));
        components.when(() -> ItemComponents.priorWork(gear)).thenReturn(left);
        components.when(() -> ItemComponents.priorWork(material)).thenReturn(right);
        when(material.getAmount()).thenReturn(held);
        var estimate = RepairEstimates.materialEstimate(gear, material);
        String text = PlainTextComponentSerializer.plainText().serialize(estimate);
        assertTrue(text.endsWith("Survival · " + price), text);
    }

    @Test
    void hiddenWorkCostsLeaveTheDurabilityEstimateAlone() {
        components.when(() -> ItemComponents.priorWork(gear)).thenReturn(null).thenReturn(1);
        components.when(() -> ItemComponents.priorWork(material)).thenReturn(1).thenReturn(null);
        var durability = RepairEstimates.estimate(gear, 4, false);
        assertEquals(durability, RepairEstimates.materialEstimate(gear, material));
        assertEquals(durability, RepairEstimates.materialEstimate(gear, material));
    }

    @Test
    void capsTheRepairAtFullDurabilityEvenWithLargeCustomLimits() {
        components.when(() -> ItemComponents.wear(gear)).thenReturn(new ItemComponents.Wear(1, Integer.MAX_VALUE));
        Component expected = Component.text("Durability · 2147483646 → 2147483647/2147483647", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("1 needed · 32 held", NamedTextColor.GREEN));
        assertEquals(expected, RepairEstimates.estimate(gear, 32, false));
        components.when(() -> ItemComponents.wear(gear)).thenReturn(new ItemComponents.Wear(1, 3));
        assertNull(RepairEstimates.estimate(gear, 32, false));
    }

    @Test
    void aPairOfWornPickaxesShowsTheAnvilBonusWithoutMutatingEitherHand() {
        pair();
        components.when(() -> ItemComponents.plainSacrifice(material)).thenReturn(false);
        listener.onSneak(sneak);
        var expected = Component.text("Anvil · 140/250 durability", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("40 + 70 + 30 bonus", NamedTextColor.GOLD));
        verify(labels).showPrivateText(player, new Location(world, 1.5, 65.15, 5.5), expected, 60);
        verify(gear, never()).setItemMeta(any());
        verify(material, never()).setItemMeta(any());
        components.verify(() -> ItemComponents.priorWork(gear), never());
        verify(gear, never()).setAmount(anyInt());
        verify(material, never()).setAmount(anyInt());
        verify(target, never()).getState(anyBoolean());
    }

    private void pair() {
        when(gear.isRepairableBy(material)).thenReturn(false);
        when(gear.getType()).thenReturn(Material.IRON_PICKAXE);
        when(material.getType()).thenReturn(Material.IRON_PICKAXE);
        when(gear.getAmount()).thenReturn(1);
        when(material.getAmount()).thenReturn(1);
        components.when(() -> ItemComponents.anvilPair(gear, material)).thenReturn(true);
        components.when(() -> ItemComponents.wear(gear)).thenReturn(new ItemComponents.Wear(210, 250));
        components.when(() -> ItemComponents.wear(material)).thenReturn(new ItemComponents.Wear(180, 250));
    }

    @Test
    void theMainHandDeterminesTheCapAndBonusEvenWithDifferentCustomMaxima() {
        var first = new ItemComponents.Wear(20, 101);
        var second = new ItemComponents.Wear(200, 240);
        assertEquals(Component.text("Anvil · 101/101 durability", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("81 + 40 + 12 bonus · 32 excess", NamedTextColor.GOLD)),
                RepairEstimates.combine(first, second, false));
        assertEquals(Component.text("Anvil · 149/240 durability", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("40 + 81 + 28 bonus", NamedTextColor.GOLD)),
                RepairEstimates.combine(second, first, false));
    }

    @Test
    void enchantedBookWithPlainOffhandBookShowsXpAndCurseCountOnlyAtAGrindstone() {
        when(gear.getType()).thenReturn(Material.ENCHANTED_BOOK);
        when(gear.getAmount()).thenReturn(1);
        when(gear.isRepairableBy(material)).thenReturn(false);
        when(material.getType()).thenReturn(Material.BOOK);
        components.when(() -> ItemComponents.grinding(gear)).thenReturn(new GrindstoneReading(11, 2, 1));
        listener.onSneak(sneak);
        when(target.getType()).thenReturn(Material.GRINDSTONE);
        new RepairEstimates(labels, true, false, true, false).inspect(player, gear);
        verifyNoInteractions(labels);
        listener.onSneak(sneak);
        var expected = Component.text("Grindstone · 6–11 XP", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("Removes 2 enchantments", NamedTextColor.RED))
                .appendNewline().append(Component.text("1 curse stays", NamedTextColor.GOLD));
        verify(labels).showPrivateText(player, new Location(world, 1.5, 65.15, 5.5), expected, 60);
        verify(gear, never()).setItemMeta(any());
        verify(material, never()).setAmount(anyInt());
        verify(target, never()).getState(anyBoolean());
        components.verify(() -> ItemComponents.grinding(material), never());
    }

    @Test
    void skipsStacksAndOrdinaryOrConcealedItemsBeforeTracing() {
        when(gear.getAmount()).thenReturn(2, 1);
        when(gear.isRepairableBy(material)).thenReturn(false);
        when(material.getType()).thenReturn(Material.BOOK);
        components.when(() -> ItemComponents.grinding(gear)).thenReturn(new GrindstoneReading(0, 0, 0)).thenReturn(null);
        for (int i = 0; i < 3; i++) listener.onSneak(sneak);
        components.verify(() -> ItemComponents.grinding(gear), times(2));
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(labels);
    }

    @Test
    void sumsCostsBeforeRoundingAndAvoidsPartialTotals() {
        pair();
        when(target.getType()).thenReturn(Material.GRINDSTONE);
        var one = new GrindstoneReading(3, 1, 0);
        var two = new GrindstoneReading(7, 1, 1);
        components.when(() -> ItemComponents.grinding(gear)).thenReturn(one);
        components.when(() -> ItemComponents.grinding(material)).thenReturn(two, null, new GrindstoneReading(Integer.MAX_VALUE, 1, 0));
        listener.onSneak(sneak);
        var base = RepairEstimates.combine(new ItemComponents.Wear(210, 250), new ItemComponents.Wear(180, 250), true);
        verify(labels).showPrivateText(player, new Location(world, 1.5, 65.15, 5.5),
                base.appendNewline().append(Component.text("5–9 XP", NamedTextColor.GREEN)), 60);
        assertSame(base, GrindstoneReading.withExperience(base, gear, material));
        assertSame(base, GrindstoneReading.withExperience(base, gear, material));
    }

    @Test
    void handlesOnlyCursesAndSmallOrLargeRolls() {
        assertEquals(Component.text("Grindstone · 0 XP", NamedTextColor.AQUA)
                        .appendNewline().append(Component.text("2 curses stay", NamedTextColor.GOLD)),
                new GrindstoneReading(0, 0, 2).preview());
        assertEquals("1 XP", GrindstoneReading.experience(1));
        assertEquals("1 XP", GrindstoneReading.experience(2));
        assertEquals("2–3 XP", GrindstoneReading.experience(3));
        assertEquals("1073741824–2147483647 XP", GrindstoneReading.experience(Integer.MAX_VALUE));
    }

    @Test
    void grindingUsesAFivePercentBonusAndWarnsAboutEnchantmentLoss() {
        pair();
        when(target.getType()).thenReturn(Material.GRINDSTONE);
        listener.onSneak(sneak);
        var expected = Component.text("Grindstone · 122/250 durability", NamedTextColor.AQUA)
                .appendNewline().append(Component.text("40 + 70 + 12 bonus", NamedTextColor.GOLD))
                .appendNewline().append(Component.text("Removes non-curse enchantments", NamedTextColor.RED));
        verify(labels).showPrivateText(player, new Location(world, 1.5, 65.15, 5.5), expected, 60);
        verify(target, never()).getState(anyBoolean());
        verify(gear, never()).setItemMeta(any());
        verify(material, never()).setItemMeta(any());
    }

    @Test
    void grindstoneUsesTheHigherCustomMaximumInEitherOrder() {
        var small = new ItemComponents.Wear(20, 101);
        var large = new ItemComponents.Wear(200, 240);
        for (boolean reverse : List.of(true, false)) {
            var result = RepairEstimates.combine(reverse ? small : large, reverse ? large : small, true);
            assertEquals("Grindstone · 133/240 durability", ((net.kyori.adventure.text.TextComponent) result).content());
        }
    }

    @Test
    void grindingRequiresTwoWornItemsEvenIfOneIsARepairMaterial() {
        when(target.getType()).thenReturn(Material.GRINDSTONE);
        listener.onSneak(sneak);
        pair();
        components.when(() -> ItemComponents.wear(material)).thenReturn(null);
        listener.onSneak(sneak);
        verifyNoInteractions(labels);
    }

    @Test
    void stationSettingsAreIndependent() {
        pair();
        var grindOnly = new RepairEstimates(labels, false, true, false, false);
        grindOnly.inspect(player, gear);
        when(target.getType()).thenReturn(Material.GRINDSTONE);
        new RepairEstimates(labels, true, false, false, false).inspect(player, gear);
        verifyNoInteractions(labels);
        grindOnly.inspect(player, gear);
        verify(labels).showPrivateText(eq(player), any(), any(), eq(60));
    }

    @Test
    void invalidPairsDoNotTraceOrReadTheAnvil() {
        pair();
        when(material.getType()).thenReturn(Material.IRON_AXE, Material.IRON_PICKAXE);
        when(gear.getAmount()).thenReturn(2, 1);
        when(material.getAmount()).thenReturn(2, 1);
        components.when(() -> ItemComponents.anvilPair(gear, material)).thenReturn(false);
        var anvilOnly = new RepairEstimates(labels, true, false, false, false);
        for (int i = 0; i < 4; i++) anvilOnly.inspect(player, gear);
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(labels);
    }

    @Test
    void ignoreMissingWearNoBenefitAndOverflow() {
        pair();
        components.when(() -> ItemComponents.wear(material)).thenReturn(null);
        listener.onSneak(sneak);
        components.when(() -> ItemComponents.wear(material)).thenReturn(new ItemComponents.Wear(1, 1));
        components.when(() -> ItemComponents.wear(gear)).thenReturn(null, new ItemComponents.Wear(1, 8),
                new ItemComponents.Wear(1, Integer.MAX_VALUE));
        for (int i = 0; i < 3; i++) listener.onSneak(sneak);
        verifyNoInteractions(labels);
    }

    @Test
    void anExplicitMaterialRepairTakesPrecedenceOverTheMatchingType() {
        pair();
        when(gear.isRepairableBy(material)).thenReturn(true);
        listener.onSneak(sneak);
        var expected = RepairEstimates.estimate(gear, 1, false)
                .appendNewline().append(Component.text("Survival · 1 level", NamedTextColor.GREEN));
        verify(labels).showPrivateText(player, new Location(world, 1.5, 65.15, 5.5), expected, 60);
        components.verify(() -> ItemComponents.anvilPair(gear, material), never());
    }

    @Test
    void unsupportedMaterialRepairsNeverFallBackToCombiningTheSameGear() {
        pair();
        when(gear.isRepairableBy(material)).thenReturn(true);
        components.when(() -> ItemComponents.materialRepair(gear)).thenReturn(false);
        listener.onSneak(sneak);
        verifyNoInteractions(labels);
        components.verify(() -> ItemComponents.anvilPair(gear, material), never());
        when(target.getType()).thenReturn(Material.GRINDSTONE);
        listener.onSneak(sneak);
        verify(labels).showPrivateText(eq(player), any(), any(), eq(60));
    }

    @Test
    void requiresVisibleWearAndVisibleMaterials() {
        components.when(() -> ItemComponents.wear(gear)).thenReturn(null, new ItemComponents.Wear(249, 250));
        listener.onSneak(sneak);
        components.when(() -> ItemComponents.hidesName(material)).thenReturn(true);
        listener.onSneak(sneak);
        components.verify(() -> ItemComponents.wear(gear));
        verifyNoInteractions(labels);
    }

    @Test
    void skipsConcealedDamageEvenWithAMatchingTranslationOnTheItem() {
        components.when(() -> ItemComponents.wear(gear)).thenReturn(null);
        when(gear.computeTooltipLines(any(), any())).thenReturn(List.of(Component.translatable("item.durability")));
        listener.onSneak(sneak);
        verify(gear, never()).computeTooltipLines(any(), any());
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
        components.verify(() -> ItemComponents.wear(gear), never());
        verifyNoInteractions(labels);
    }

    private Wolf aimAtWolf() {
        when(player.getInventory().getItemInMainHand()).thenReturn(material);
        when(material.getType()).thenReturn(Material.ARMADILLO_SCUTE);
        when(gear.getType()).thenReturn(Material.WOLF_ARMOR);
        components.when(() -> ItemComponents.wear(gear)).thenReturn(new ItemComponents.Wear(49, 64));
        Wolf wolf = mock(Wolf.class);
        when(wolf.getWorld()).thenReturn(world);
        when(wolf.isValid()).thenReturn(true);
        when(wolf.isTamed()).thenReturn(true);
        UUID owner = player.getUniqueId();
        when(wolf.getOwnerUniqueId()).thenReturn(owner);
        when(wolf.isTrackedBy(player)).thenReturn(true);
        when(player.canSee(wolf)).thenReturn(true);
        when(wolf.getLocation()).thenAnswer(call -> new Location(world, 1, 64, 5));
        when(wolf.getHeight()).thenReturn(.8);
        var equipment = mock(EntityEquipment.class);
        when(wolf.getEquipment()).thenReturn(equipment);
        when(equipment.getItem(EquipmentSlot.BODY)).thenReturn(gear);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenReturn(new RayTraceResult(new Vector(1, 64, 5), wolf));
        return wolf;
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void usesOneEighthForWornArmorAndLeavesTheWolfAndScutesUntouched(boolean sitting) {
        Wolf wolf = aimAtWolf();
        when(wolf.isSitting()).thenReturn(sitting);
        new SneakInspections(List.of(new RepairEstimates(labels, false, false, true, false))).onSneak(sneak);
        Component result = Component.text("Durability · 15 → 47/64", NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text("7 needed · 4 held", NamedTextColor.GOLD));
        if (!sitting) result = result.append(Component.newline())
                .append(Component.text("Have your wolf sit to repair", NamedTextColor.GRAY));
        verify(labels).showInspection(player, new Location(world, 1, 65, 5), result);
        verify(wolf, never()).setSitting(anyBoolean());
        verify(gear, never()).getItemMeta();
        verify(material, never()).setAmount(anyInt());
    }

    @Test
    void doesNotInspectAnotherPlayersWolfOrHiddenOrUntrackedEquipment() {
        Wolf wolf = aimAtWolf();
        UUID owner = player.getUniqueId();
        when(wolf.getOwnerUniqueId()).thenReturn(UUID.randomUUID(), owner);
        listener.onSneak(sneak);
        when(wolf.isInvisible()).thenReturn(true, false);
        listener.onSneak(sneak);
        when(wolf.isTrackedBy(player)).thenReturn(false, true);
        listener.onSneak(sneak);
        verify(wolf, never()).getEquipment();
        when(gear.isRepairableBy(material)).thenReturn(false, true);
        listener.onSneak(sneak);
        components.verify(() -> ItemComponents.wear(gear), never());
        components.when(() -> ItemComponents.wear(gear)).thenReturn(null);
        listener.onSneak(sneak);
        verifyNoInteractions(labels);
    }

    @Test
    void anvilAndAnimalSettingsAreIndependent() {
        new SneakInspections(List.of(new RepairEstimates(labels, false, false, true, false))).onSneak(sneak);
        when(gear.getType()).thenReturn(Material.ARMADILLO_SCUTE);
        when(material.isEmpty()).thenReturn(true);
        new SneakInspections(List.of(new RepairEstimates(labels, true, false, false, false))).onSneak(sneak);
        verify(player, never()).getEyeLocation();
        verifyNoInteractions(labels);
    }
}
