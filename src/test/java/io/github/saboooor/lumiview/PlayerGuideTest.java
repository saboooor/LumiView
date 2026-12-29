package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class PlayerGuideTest extends ItemComponentFixture {
    // Location only holds a weak reference. Keep the eye's world alive throughout the guide traversal.
    private final World world = mock(World.class);
    private final YamlConfiguration config = new YamlConfiguration();
    private final Player player = mock(Player.class);
    private final ItemStack held = mock(ItemStack.class);
    private final ItemStack secondary = mock(ItemStack.class);

    @BeforeEach
    void setup() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getEyeLocation()).thenReturn(new Location(world, 0, 64, 0));
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(held);
        when(inventory.getItemInOffHand()).thenReturn(secondary);
        when(secondary.getType()).thenReturn(Material.STICK);
        when(secondary.getAmount()).thenReturn(1);
        when(held.getType()).thenReturn(Material.CLOCK);
        when(held.getAmount()).thenReturn(1);
    }

    @AfterEach
    void reset() { HologramGroup.clear(); }

    private String page(String topic) {
        return PlainTextComponentSerializer.plainText().serialize(PlayerGuide.page("lv", topic, "all", config, player, null));
    }

    @Test
    void farmGuideReadsTheAnimalSwitchOncePerRequestAndKeepsHarvestHintsIndependent() {
        var settings = spy(new YamlConfiguration());
        var plain = PlainTextComponentSerializer.plainText();
        String enabled = plain.serialize(PlayerGuide.page("lv", "farm", "all", settings, player, null));
        assertTrue(enabled.contains("pitcher pod"));
        verify(settings).getBoolean("animal-inspection", true);
        settings.set("animal-inspection", false);
        String disabled = plain.serialize(PlayerGuide.page("lv", "farm", "all", settings, player, null));
        assertFalse(disabled.contains("pitcher pod"));
        assertTrue(disabled.contains("private tally"));
        verify(settings, times(2)).getBoolean("animal-inspection", true);
    }

    @Test
    void theGuideOnlySuggestsRepeatingWhenSomeRepeatableCategoryIsEnabled() {
        when(secondary.getType()).thenReturn(Material.CRAFTING_TABLE);
        assertTrue(page("offhand").contains("repeat a display"));
        for (var category : List.of("plants", "treasures", "lanterns", "samples")) config.set("place-" + category, false);
        assertTrue(page("offhand").contains("repeat a display"));
        config.set("place-artifacts", false);
        assertTrue(page("offhand").contains("repeat a display"));
        config.set("place-dyes", false);
        assertTrue(page("offhand").contains("repeat a display"));
        config.set("place-arrows", false);
        assertFalse(page("offhand").contains("repeat a display"));
        config.set("place-plants", true);
        assertTrue(page("offhand").contains("repeat a display"));
        config.set("repeat-displays", false);
        assertFalse(page("offhand").contains("repeat a display"));
        when(secondary.getType()).thenReturn(Material.LEATHER);
        assertTrue(page("offhand").contains("pack a display"));
        assertTrue(page("offhand").contains("unpack"));
        config.set("bundle-displays", false);
        assertFalse(page("offhand").contains("pack a display"));
        assertFalse(page("offhand").contains("unpack"));
    }

    @Test
    void packedDyeTipsDependOnBothReadingsAndWorkWithoutPlacedItems() {
        when(held.getType()).thenReturn(Material.BLUE_BUNDLE);
        when(secondary.getType()).thenReturn(Material.LEATHER_CHESTPLATE);
        config.set("placed-items", false);
        assertTrue(page("hands").contains("bundle of 1–8 dyes"));
        config.set("carried-storage", false);
        assertFalse(page("hands").contains("bundle of 1–8 dyes"));
        config.set("carried-storage", true);
        config.set("armor-designs", false);
        assertFalse(page("hands").contains("bundle of 1–8 dyes"));
    }

    @Test
    void heldShardHelpDisappearsWhenAnimalReadingsAreOff() {
        when(held.getType()).thenReturn(Material.AMETHYST_SHARD);
        assertTrue(page("held").contains("duplication"));
        config.set("animal-inspection", false);
        assertFalse(page("held").contains("duplication"));
    }

    @Test
    void onlyVisibleOffhandSamplesSuggestTheAllayFilter() {
        when(held.getType()).thenReturn(Material.NOTE_BLOCK);
        when(secondary.getType()).thenReturn(Material.STRING);
        components.when(() -> ItemComponents.visibleBlock(held)).thenReturn(true);
        assertTrue(page("held").contains("item filter"));
        assertFalse(page("hands").contains("item filter"));
        assertTrue(page("hands").contains("Swap hands"));
        components.when(() -> ItemComponents.allaySample(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("item filter"));
        assertFalse(page("hands").contains("Swap hands"));
        config.set("world-displays", false);
        assertFalse(page("hands").contains("item filter"));
    }

    @Test
    void theGuideShowsPetCollarsOnlyForVisibleDyeSamples() {
        when(held.getType()).thenReturn(Material.CLOCK);
        when(secondary.getType()).thenReturn(Material.BLUE_DYE);
        assertFalse(page("hands").contains("collar"));
        components.when(() -> ItemComponents.collarSample(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("collar"));
        assertTrue(page("offhand").contains("collar"));
        config.set("armor-designs", false);
        assertTrue(page("hands").contains("collar"));
        config.set("animal-inspection", false);
        assertFalse(page("hands").contains("collar"));
    }

    @Test
    void theSmithingComparisonNeedsTwoGearItemsAndFollowsWorkshopNotes() {
        config.set("item-presentations", false);
        components.when(() -> ItemComponents.comparisonGear(held)).thenReturn(true);
        assertFalse(page("hands").contains("compare durability"));
        components.when(() -> ItemComponents.comparisonGear(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("compare durability"));
        config.set("crafting-notes", false);
        assertFalse(page("hands").contains("compare durability"));
    }

    @Test
    void wornGearLookupExplainsTheEmptyOffhandAndFollowsWorkshopNotes() {
        components.when(() -> ItemComponents.wornSlot(held)).thenReturn(EquipmentSlot.HEAD);
        assertTrue(page("held").contains("what you wear"));
        assertFalse(page("hands").contains("what you wear"));
        when(secondary.isEmpty()).thenReturn(true);
        when(secondary.getType()).thenReturn(Material.AIR);
        assertTrue(page("hands").contains("what you wear"));
        assertTrue(page("offhand").contains("Try paper"));
        config.set("crafting-notes", false);
        assertFalse(page("held").contains("what you wear"));
    }

    @Test
    void recipeNotesFollowTheActivitySettingsAndTheBookInEitherLookup() {
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(secondary.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(page("held").contains("private recipe notes"));
        assertTrue(page("offhand").contains("private recipe notes"));
        assertTrue(page("offhand").contains("private cut list"));
        assertTrue(page("offhand").contains("?17x =oak_fence"));
        assertTrue(page("offhand").contains("private smithing note"));
        assertTrue(page("offhand").contains("Keep template"));
        assertTrue(page("offhand").contains("private anvil quote"));
        config.set("anvil-estimates", false);
        assertFalse(page("offhand").contains("private anvil quote"));
        config.set("anvil-estimates", true);
        config.set("template-copies", false);
        assertTrue(page("offhand").contains("private smithing note"));
        assertFalse(page("offhand").contains("Keep template"));
        assertTrue(page("offhand").contains("measured fill"));
        config.set("block-measurements", false);
        assertFalse(page("offhand").contains("measured fill"));
        config.set("block-measurements", true);
        config.set("crafting-notes", false);
        assertFalse(page("offhand").contains("measured fill"));
        assertFalse(page("offhand").contains("private cut list"));
        assertFalse(page("offhand").contains("?17x =oak_fence"));
        assertFalse(page("offhand").contains("private smithing note"));
        assertFalse(page("offhand").contains("private anvil quote"));
        assertFalse(page("offhand").contains("private recipe notes"));
        config.set("crafting-notes", true);
        config.set("world-displays", false);
        assertFalse(page("workshop").contains("private recipe notes"));
    }

    @Test
    void bookAndQuillInEitherHandTeachesHowToTakePriceNotes() {
        when(secondary.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(page("held").contains("price quotes"));
        assertTrue(page("offhand").contains("price quotes"));
        assertTrue(page("offhand").contains("?17x =bread"));
        assertTrue(page("offhand").contains("Copy list"));
        config.set("trader-inspection", false);
        assertFalse(page("offhand").contains("price quotes"));
        assertFalse(page("offhand").contains("?17x =bread"));
        verify(secondary, never()).getItemMeta();
    }

    @Test
    void guidePairsTheClockWithVisiblePetFood() {
        when(held.getType()).thenReturn(Material.CLOCK);
        when(secondary.getType()).thenReturn(Material.COD);
        components.when(() -> ItemComponents.petFood(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("healing"));
        assertTrue(page("offhand").contains("healing"));
        components.when(() -> ItemComponents.petFood(secondary)).thenReturn(false);
        assertFalse(page("hands").contains("healing"));
        assertTrue(page("held").contains("healing"));
        config.set("animal-inspection", false);
        assertFalse(page("held").contains("healing"));
    }

    @Test
    void deathNotesAndMissingSuppliesUseOppositeHands() {
        when(held.getType()).thenReturn(Material.RECOVERY_COMPASS);
        when(secondary.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(page("hands").contains("save your last death"));
        assertFalse(page("hands").contains("missing supplies sparkle"));
        when(secondary.getType()).thenReturn(Material.RECOVERY_COMPASS);
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertFalse(page("hands").contains("save your last death"));
        assertTrue(page("hands").contains("missing supplies sparkle"));
    }

    @Test
    void wheatAndClockExplainBothDirectionsWithoutSwappingThePlayer() {
        when(held.getType()).thenReturn(Material.WHEAT);
        when(secondary.getType()).thenReturn(Material.CLOCK);
        assertTrue(page("hands").contains("mark its wool"));
        assertFalse(page("hands").contains("different adult sheep"));
        when(held.getType()).thenReturn(Material.CLOCK);
        when(secondary.getType()).thenReturn(Material.WHEAT);
        assertTrue(page("hands").contains("different adult sheep"));
        assertFalse(page("hands").contains("mark its wool"));
        config.set("animal-inspection", false);
        assertFalse(page("hands").contains("different adult sheep"));
    }

    @Test
    void optionalPackedRequestDraftsFollowStorageAndActivitySettings() {
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(page("held").contains("present list packed"));
        assertTrue(page("held").contains("Copy missing"));
        assertTrue(page("held").contains("private supply note"));
        assertTrue(page("held").contains("/lv present private list"));
        assertTrue(page("held").contains("/lv present private missing"));
        config.set("carried-storage", false);
        assertFalse(page("held").contains("present list packed"));
        assertTrue(page("held").contains("present list"));
        config.set("carried-storage", true);
        config.set("world-displays", false);
        assertFalse(page("held").contains("present list packed"));
        assertFalse(page("held").contains("private supply note"));
        assertFalse(page("held").contains("/lv present private list"));
        assertFalse(page("held").contains("/lv present private missing"));
        assertTrue(page("held").contains("present list"));
    }

    @Test
    void openWaterInstructionsFollowFishingHints() {
        when(held.getType()).thenReturn(Material.FISHING_ROD);
        assertTrue(page("held").contains("open water"));
        assertTrue(page("held").contains("fish approaching"));
        when(secondary.getType()).thenReturn(Material.CLOCK);
        assertTrue(page("hands").contains("fish approaching"));
        config.set("fishing-clock", false);
        assertFalse(page("hands").contains("fish approaching"));
        assertTrue(page("held").contains("open water"));
        config.set("fishing-clock", true);
        config.set("fishing-hints", false);
        assertFalse(page("held").contains("fish approaching"));
        assertFalse(page("held").contains("open water"));
        assertFalse(page("explore").contains("bite cue"));
    }

    @Test
    void theServingPreviewIsIndependentOfTabletopPlacement() {
        when(held.getType()).thenReturn(Material.HONEY_BOTTLE);
        config.set("placed-items", false);
        assertFalse(page("held").contains("one serving"));
        var food = mock(io.papermc.paper.datacomponent.item.FoodProperties.class);
        components.when(() -> ItemComponents.food(held)).thenReturn(food);
        assertTrue(page("held").contains("one serving"));
        when(held.getType()).thenReturn(Material.PAPER);
        assertTrue(page("held").contains("one serving"));
        assertFalse(page("held").contains("tabletop food"));
        config.set("food-readings", false);
        assertFalse(page("inspect").contains("one serving"));
        config.set("food-readings", true);
        config.set("world-displays", false);
        assertFalse(page("inspect").contains("one serving"));
    }

    @Test
    void paperHelpIncludesDiscCollectionsOnlyWhenInspectionsAreEnabled() {
        when(held.getType()).thenReturn(Material.PAPER);
        assertTrue(page("held").contains("disc collection"));
        config.set("world-displays", false);
        assertFalse(page("held").contains("disc collection"));
        config.set("world-displays", true);
        config.set("redstone-labels", false);
        assertFalse(page("held").contains("disc collection"));
        config.set("redstone-labels", true);
        config.set("placed-items", false);
        assertFalse(page("held").contains("disc collection"));
    }

    @Test
    void publicBookshelfIndexIsIndependentOfPageReadingHoverAndPlacement() {
        when(held.getType()).thenReturn(Material.PAPER);
        assertFalse(page("held").contains("title index"));
        for (var key : List.of("hover-labels", "placed-items", "shelves", "read-chiseled-books")) config.set(key, false);
        config.set("bookshelf-index", true);
        assertTrue(page("held").contains("title index"));
        assertFalse(page("shelves").contains("feather"));
        config.set("world-displays", false);
        assertFalse(page("held").contains("title index"));
    }

    @Test
    void publicPileIndexRequiresOptInAndDisplaysButDoesNotGrantBookReading() {
        when(held.getType()).thenReturn(Material.PAPER);
        assertFalse(page("edit").contains("pile index"));
        config.set("book-pile-index", true);
        assertTrue(page("edit").contains("pile index"));
        assertTrue(page("held").contains("pile index"));
        assertFalse(page("edit").contains("read a signed book"));
        when(secondary.getType()).thenReturn(Material.FEATHER);
        config.set("read-indexed-books", true);
        assertFalse(page("hands").contains("offhand feathers"));
        config.set("read-placed-books", true);
        assertTrue(page("hands").contains("offhand feathers"));
        config.set("world-displays", false);
        assertFalse(page("edit").contains("pile index"));
        assertFalse(page("hands").contains("offhand feathers"));
        config.set("world-displays", true);
        config.set("placed-items", false);
        assertFalse(page("held").contains("pile index"));
    }

    @Test
    void everyButtonUsesThePlayersAliasAndEveryPageHasAWayBack() {
        Component menu = PlayerGuide.menu("lv");
        var links = menu.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(PlayerGuide.TOPICS.stream().map(name -> ClickEvent.runCommand("/lv help " + name)).toList(), links);
        for (String topic : PlayerGuide.TOPICS) {
            var detail = PlayerGuide.page("lv", topic, "1", config, player, null);
            assertTrue(detail.children().stream().anyMatch(line -> ClickEvent.runCommand("/lv help").equals(line.clickEvent())));
            assertTrue(page(topic).contains("• "));
        }
        assertEquals(menu, PlayerGuide.page("lv", "not-a-page", "1", config, player, null));
    }

    @Test
    void theHorseComparisonHasADifferentActionInEachHandOrder() {
        when(held.getType()).thenReturn(Material.SADDLE);
        when(secondary.getType()).thenReturn(Material.CLOCK);
        String mark = page("hands");
        assertTrue(mark.contains("mark its traits"), mark);
        assertFalse(mark.contains("compare hearts"));
        when(held.getType()).thenReturn(Material.CLOCK);
        when(secondary.getType()).thenReturn(Material.SADDLE);
        String compare = page("hands");
        assertTrue(compare.contains("compare hearts"), compare);
        assertFalse(compare.contains("mark its traits"));
        config.set("animal-inspection", false);
        assertFalse(page("hands").contains("compare hearts"));
    }

    @Test
    void capturedCubeComparisonRequiresTwoBucketsInTheHandsGuide() {
        when(held.getType()).thenReturn(Material.SULFUR_CUBE_BUCKET);
        assertTrue(page("held").contains("check its block"));
        assertFalse(page("hands").contains("compare blocks and traits"));
        when(secondary.getType()).thenReturn(Material.SULFUR_CUBE_BUCKET);
        assertTrue(page("hands").contains("compare blocks and traits"));
        config.set("animal-inspection", false);
        assertFalse(page("hands").contains("compare blocks and traits"));
    }

    @Test
    void reversingClockAndStringSwitchesFromTimingToAddingACheckpoint() {
        when(held.getType()).thenReturn(Material.STRING);
        when(secondary.getType()).thenReturn(Material.CLOCK);
        assertTrue(page("hands").contains("Time run or Lap"));
        assertFalse(page("hands").contains("add a checkpoint"));
        when(held.getType()).thenReturn(Material.CLOCK);
        when(secondary.getType()).thenReturn(Material.STRING);
        assertTrue(page("hands").contains("add a checkpoint"));
        assertFalse(page("hands").contains("Swap hands"));
        components.when(() -> ItemComponents.hidesName(secondary)).thenReturn(true);
        assertFalse(page("hands").contains("add a checkpoint"));
        components.when(() -> ItemComponents.hidesName(secondary)).thenReturn(false);
        config.set("block-measurements", false);
        assertFalse(page("hands").contains("add a checkpoint"));
    }

    @Test
    void bothHandsShowOnlyUsablePairsAndRefreshTheCurrentSlotsWithoutChangingEither() {
        when(held.getType()).thenReturn(Material.STRING);
        when(secondary.getType()).thenReturn(Material.SPECTRAL_ARROW);
        var result = PlayerGuide.page("lv", "HANDS", "all", config, player, null);
        var clicks = result.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.runCommand("/lv help"), ClickEvent.runCommand("/lv help hands")), clicks);
        String text = page("hands");
        assertTrue(text.contains("connected border"));
        assertFalse(text.contains("ordinary arrow"));
        assertFalse(text.contains("two corners"));
        assertFalse(text.contains("Swap hands"));
        when(held.getType()).thenReturn(Material.LEAD);
        when(secondary.getType()).thenReturn(Material.CRAFTING_TABLE);
        assertTrue(page("hands").contains("repeat a display"));
        config.set("repeat-displays", false);
        assertFalse(page("hands").contains("repeat a display"));
        verify(player, never()).getEyeLocation();
        verify(player.getInventory(), never()).getStorageContents();
        verify(player.getInventory(), never()).setItemInMainHand(any());
        verify(player.getInventory(), never()).setItemInOffHand(any());
    }

    @ParameterizedTest
    @CsvSource({"CLOCK,BOWL,which foods", "LEAD,HOPPER,one piece", "POPPY,FLOWER_POT,tabletop plants",
            "BOOK,CLOCK,full moon", "WRITABLE_BOOK,CHEST,loose supplies", "RED_DYE,LEATHER_HELMET,dye slots",
            "SPYGLASS,STRING,64 blocks", "FIREWORK_ROCKET,PAPER,explosive rockets", "DIAMOND,BRUSH,one replacement",
            "LEAD,SLIME_BALL,trade places", "STICKY_PISTON,SLIME_BALL,trade places", "CLOCK,GOLDEN_CARROT,foal traits",
            "RECOVERY_COMPASS,FEATHER,live turns", "WRITABLE_BOOK,FEATHER,matching page",
            "WRITABLE_BOOK,LEAD,walking tour",
            "WRITABLE_BOOK,INK_SAC,Copy waypoint", "WRITABLE_BOOK,SPYGLASS,own marker",
            "CLOCK,FEATHER,jump height", "CLOCK,LIGHT_BLUE_WOOL,lamb color",
            "LEAD,IRON_CHAIN,matching slots", "PISTON,IRON_CHAIN,matching slots",
            "STRING,WATER_BUCKET,water tiles", "STRING,LEATHER_BOOTS,stairs", "STRING,MINECART,rails",
            "STRING,TORCH,torch positions", "STRING,SOUL_TORCH,torch positions", "STRING,COPPER_TORCH,torch positions",
            "SPYGLASS,MINECART,from your marker",
            "STRING,FLINT_AND_STEEL,portal frame", "SPYGLASS,FLINT_AND_STEEL,from your marker",
            "STRING,FURNACE_MINECART,powered rails", "SPYGLASS,FURNACE_MINECART,from your marker",
            "BRUSH,STRING,two pieces on one display",
            "BRUSH,IRON_CHAIN,two visible displays",
            "POTION,NETHER_WART,standard mix", "SPLASH_POTION,DRAGON_BREATH,standard mix",
            "FLINT,FEATHER,ordinary arrows", "GLOWSTONE_DUST,ARROW,spectral arrows",
            "LINGERING_POTION,ARROW,tipped arrows", "SPYGLASS,ARROW,from your marker", "SPYGLASS,LEATHER_BOOTS,from your marker",
            "BLUE_BUNDLE,LEATHER,pack a display", "GUNPOWDER,PAPER,flight levels",
            "RED_BUNDLE,WOLF_ARMOR,bundle of 1–8 dyes", "BUNDLE,LEATHER_BOOTS,bundle of 1–8 dyes"})
    void suggestsASwapOnlyWhenItWouldEnableACombination(Material main, Material other, String tip) {
        when(held.getType()).thenReturn(other);
        when(secondary.getType()).thenReturn(main);
        String reversed = page("hands");
        assertTrue(reversed.contains("Swap hands"), reversed);
        assertTrue(reversed.contains(tip), reversed);
        when(held.getType()).thenReturn(main);
        when(secondary.getType()).thenReturn(other);
        String direct = page("hands");
        assertFalse(direct.contains("Swap hands"), direct);
        assertTrue(direct.contains(tip), direct);
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"OAK_STAIRS", "BRICK_SLAB"})
    void handOrderSeparatesRoofPlanningFromBlockEstimates(Material tool) {
        when(held.getType()).thenReturn(tool);
        when(secondary.getType()).thenReturn(Material.STRING);
        assertTrue(page("hands").contains("gable roof"));
        assertFalse(page("hands").contains("fill and shell"));
        when(held.getType()).thenReturn(Material.STRING);
        when(secondary.getType()).thenReturn(tool);
        components.when(() -> ItemComponents.visibleBlock(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("fill and shell"));
        assertFalse(page("hands").contains("gable roof"));
        config.set("block-measurements", false);
        assertFalse(page("explore").contains("gable roof"));
    }

    @Test
    void aStairSampleAndBootsExplainHowToPriceTheLandings() {
        when(held.getType()).thenReturn(Material.OAK_STAIRS);
        when(secondary.getType()).thenReturn(Material.LEATHER_BOOTS);
        assertTrue(page("hands").contains("matching full blocks"));
        when(held.getType()).thenReturn(Material.OAK_SLAB);
        assertFalse(page("hands").contains("matching full blocks"));
        when(held.getType()).thenReturn(Material.OAK_STAIRS);
        config.set("block-measurements", false);
        assertFalse(page("hands").contains("matching full blocks"));
    }

    @Test
    void mapWallMeasurementWorksWithEitherFrameAndNeedsNoMapData() {
        config.set("map-planning", false);
        for (var frame : List.of(Material.ITEM_FRAME, Material.GLOW_ITEM_FRAME)) {
            when(secondary.getType()).thenReturn(frame);
            when(held.getType()).thenReturn(Material.STRING);
            assertTrue(page("hands").contains("map wall"));
            when(held.getType()).thenReturn(Material.PAPER);
            assertTrue(page("hands").contains("zoom"));
            when(held.getType()).thenReturn(Material.MAP);
            assertFalse(page("hands").contains("map wall"));
        }
        config.set("block-measurements", false);
        assertFalse(page("offhand").contains("map wall"));
    }

    @Test
    void snowballLayersAndMaterialChecksAreSeparateFromTheGhastlingTool() {
        when(held.getType()).thenReturn(Material.STRING);
        when(secondary.getType()).thenReturn(Material.SNOWBALL);
        assertTrue(page("hands").contains("dome layer"));
        assertFalse(page("hands").contains("ghastling"));
        when(held.getType()).thenReturn(Material.GLASS);
        components.when(() -> ItemComponents.visibleBlock(held)).thenReturn(true);
        assertTrue(page("hands").contains("price the whole dome"));
        for (var tool : List.of(Material.LEAD, Material.STICK, Material.ARROW, Material.SPECTRAL_ARROW)) {
            when(secondary.getType()).thenReturn(tool);
            assertTrue(page("hands").contains("price the rim"));
            assertFalse(page("hands").contains("price the whole dome"));
        }
        when(secondary.getType()).thenReturn(Material.SNOWBALL);
        config.set("block-measurements", false);
        assertFalse(page("offhand").contains("dome"));
        when(held.getType()).thenReturn(Material.SNOWBALL);
        assertTrue(page("held").contains("ghastling"));
    }

    @Test
    void aBrushAndNotebookHaveDifferentUsesInEachHandOrder() {
        when(held.getType()).thenReturn(Material.BRUSH);
        when(secondary.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(page("hands").contains("sherds and bricks"));
        assertTrue(page("hands").contains("pattern items"));
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        when(secondary.getType()).thenReturn(Material.BRUSH);
        assertTrue(page("hands").contains("one replacement"));
        assertFalse(page("hands").contains("sherds and bricks"));
        config.set("pot-recipes", false);
        assertFalse(page("inspect").contains("sherds and bricks"));
        assertTrue(page("inspect").contains("pattern items"));
        config.set("banner-patterns", false);
        assertFalse(page("inspect").contains("pattern items"));
    }

    @Test
    void measuredRequestsRequireMeasurementsAndPublicPresentations() {
        components.when(() -> ItemComponents.visibleBlock(held)).thenReturn(true);
        assertTrue(page("held").contains("/lv present fill"));
        assertTrue(page("inspect").contains("/lv present fill"));
        config.set("block-measurements", false);
        assertFalse(page("held").contains("/lv present fill"));
        config.set("block-measurements", true);
        config.set("item-presentations", false);
        assertFalse(page("inspect").contains("/lv present fill"));
    }

    @Test
    void aClockAndVisibleFuelExplainTheFurnacePreview() {
        when(held.getType()).thenReturn(Material.CLOCK);
        when(secondary.getType()).thenReturn(Material.COAL);
        assertFalse(page("hands").contains("standard recipes"));
        components.when(() -> ItemComponents.fuelSample(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("standard recipes"));
        assertTrue(page("offhand").contains("standard recipes"));
        config.set("furnaces", false);
        assertFalse(page("hands").contains("standard recipes"));
    }

    @Test
    void compostAdviceRecognizesAnOffhandSampleAndFollowsFarmSettings() {
        when(held.getType()).thenReturn(Material.BONE_MEAL);
        when(secondary.getType()).thenReturn(Material.WHEAT_SEEDS);
        components.when(() -> ItemComponents.compostSample(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("fill chance"));
        assertTrue(page("offhand").contains("composter"));
        assertTrue(page("held").contains("composter"));
        config.set("farm-inspection", false);
        assertFalse(page("hands").contains("fill chance"));
    }

    @Test
    void showsBottleEstimatesForVisibleDamagedMendingGear() {
        when(held.getType()).thenReturn(Material.EXPERIENCE_BOTTLE);
        when(secondary.getType()).thenReturn(Material.ELYTRA);
        assertFalse(page("hands").contains("bottle counts"));
        components.when(() -> ItemComponents.mendingWear(secondary)).thenReturn(new ItemComponents.Wear(7, 432));
        assertTrue(page("hands").contains("bottle counts"));
        assertTrue(page("offhand").contains("Mending"));
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
        assertFalse(page("hands").contains("bottle counts"));
        config.set("mending-estimates", false);
        assertFalse(page("offhand").contains("Mending"));
    }

    @Test
    void aPlainBookInTheOffhandShowsHowToPreviewGrindstoneExperience() {
        when(secondary.getType()).thenReturn(Material.BOOK);
        assertTrue(page("offhand").contains("grindstone XP"));
        assertFalse(page("hands").contains("grindstone XP"));
        components.when(() -> ItemComponents.grinding(held)).thenReturn(new GrindstoneReading(5, 1, 0));
        assertTrue(page("hands").contains("grindstone XP"));
        config.set("grindstone-estimates", false);
        assertFalse(page("offhand").contains("grindstone XP"));
        assertFalse(page("hands").contains("grindstone XP"));
    }

    @Test
    void paperSelectsABeaconTierOnlyWhenPlanningIsEnabled() {
        when(held.getType()).thenReturn(Material.BEACON);
        when(secondary.getType()).thenReturn(Material.PAPER);
        assertTrue(page("hands").contains("choose a tier"));
        assertTrue(page("held").contains("pyramid"));
        assertTrue(page("offhand").contains("pyramid"));
        when(held.getType()).thenReturn(Material.IRON_BLOCK);
        components.when(() -> ItemComponents.beaconBase(held)).thenReturn(true);
        assertTrue(page("held").contains("next full layer"));
        config.set("beacon-planning", false);
        assertFalse(page("held").contains("next full layer"));
        when(held.getType()).thenReturn(Material.BEACON);
        assertFalse(page("hands").contains("pyramid"));
        assertFalse(page("explore").contains("pyramid"));
    }

    @Test
    void twoFilledMapsCanBeComparedWhenMapPlanningIsOn() {
        when(held.getType()).thenReturn(Material.FILLED_MAP);
        when(secondary.getType()).thenReturn(Material.FILLED_MAP);
        assertTrue(page("hands").contains("map wall"));
        assertTrue(page("offhand").contains("map wall"));
        assertFalse(page("hands").contains("empty map"));
        when(secondary.getType()).thenReturn(Material.PAPER);
        assertTrue(page("hands").contains("return to its edge"));
        assertFalse(page("hands").contains("map wall"));
        when(secondary.getType()).thenReturn(Material.FEATHER);
        assertTrue(page("hands").contains("map center"));
        when(secondary.getType()).thenReturn(Material.MAP);
        assertTrue(page("hands").contains("missing panel"));
        assertFalse(page("hands").contains("return to its edge"));
        config.set("map-planning", false);
        assertFalse(page("held").contains("map wall"));
        assertFalse(page("held").contains("return to its edge"));
        assertFalse(page("hands").contains("missing panel"));
        assertFalse(page("held").contains("map center"));
    }

    @Test
    void templatePricingWorksForTrimsAndUpgradesAndHasItsOwnSetting() {
        when(held.getType()).thenReturn(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        when(secondary.getType()).thenReturn(Material.PAPER);
        config.set("armor-designs", false);
        assertTrue(page("held").contains("smithing template"));
        assertTrue(page("hands").contains("per extra copy"));
        when(held.getType()).thenReturn(Material.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE);
        assertTrue(page("hands").contains("per extra copy"));
        when(held.getType()).thenReturn(Material.CRAFTING_TABLE);
        assertTrue(page("hands").contains("displayed smithing template"));
        config.set("template-copies", false);
        assertFalse(page("hands").contains("displayed smithing template"));
        when(held.getType()).thenReturn(Material.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE);
        assertFalse(page("hands").contains("per extra copy"));
        assertFalse(page("offhand").contains("smithing template"));
    }

    @Test
    void switchingTheInkAndStringChangesTheGuideFromMarkingToRetracing() {
        when(held.getType()).thenReturn(Material.STRING);
        when(secondary.getType()).thenReturn(Material.GLOW_INK_SAC);
        assertTrue(page("hands").contains("brief outline"));
        when(held.getType()).thenReturn(Material.GLOW_INK_SAC);
        when(secondary.getType()).thenReturn(Material.STRING);
        String redraw = page("hands");
        assertTrue(redraw.contains("redraw your last box"));
        assertFalse(redraw.contains("brief outline"));
        when(secondary.getType()).thenReturn(Material.PAPER);
        assertTrue(page("hands").contains("see their outline"));
        config.set("measurement-sharing", false);
        assertFalse(page("hands").contains("see their outline"));
        when(secondary.getType()).thenReturn(Material.STRING);
        assertTrue(page("hands").contains("redraw your last box"));
        config.set("block-measurements", false);
        assertFalse(page("hands").contains("redraw your last box"));
    }

    @Test
    void featherAndCompassKeepShelfFindingAndTravelInSeparateHandOrders() {
        when(held.getType()).thenReturn(Material.FEATHER);
        when(secondary.getType()).thenReturn(Material.COMPASS);
        assertTrue(page("hands").contains("Matching previews"));
        assertFalse(page("hands").contains("live turns"));
        config.set("shelf-finder", false);
        assertTrue(page("hands").contains("Swap hands"));
        assertTrue(page("hands").contains("live turns"));
        when(held.getType()).thenReturn(Material.COMPASS);
        when(secondary.getType()).thenReturn(Material.FEATHER);
        assertFalse(page("hands").contains("Swap hands"));
        assertTrue(page("hands").contains("follows your marker"));
        config.set("spyglass-pins", false);
        assertFalse(page("hands").contains("follows your marker"));
        config.set("compass-readings", false);
        assertFalse(page("hands").contains("live turns"));
    }

    @Test
    void handsPrioritizeTheCurrentOrderAndRecognizeAnExplicitlyEmptySlot() {
        when(held.getType()).thenReturn(Material.PAPER);
        when(secondary.getType()).thenReturn(Material.COMPASS);
        String search = page("hands");
        assertTrue(search.contains("Matching previews"));
        assertFalse(search.contains("saved respawn"));
        assertFalse(search.contains("Swap hands"));
        config.set("shelf-finder", false);
        assertTrue(page("hands").contains("Swap hands"));
        assertTrue(page("hands").contains("saved respawn"));
        config.set("shelf-finder", true);
        when(held.getType()).thenReturn(Material.AIR);
        when(held.isEmpty()).thenReturn(true);
        String request = page("hands");
        assertTrue(request.contains("locate request"));
        assertFalse(request.contains("Matching previews"));
        when(secondary.getType()).thenReturn(Material.RECOVERY_COMPASS);
        assertTrue(page("hands").contains("locate missing"));
        when(secondary.getType()).thenReturn(Material.BRUSH);
        assertTrue(page("hands").contains("No two-hand controls"));
    }

    @Test
    void exactHandHintsCoverBuildingSamplesAndRepairsButSkipUnrelatedItems() {
        when(held.getType()).thenReturn(Material.STRING);
        when(secondary.getType()).thenReturn(Material.STONE);
        components.when(() -> ItemComponents.visibleBlock(secondary)).thenReturn(true);
        assertTrue(page("hands").contains("shell costs"));
        when(held.getType()).thenReturn(Material.SPYGLASS);
        assertTrue(page("hands").contains("Price a build from your marker"));
        config.set("block-measurements", false);
        assertFalse(page("hands").contains("from your marker"));
        when(held.getType()).thenReturn(Material.IRON_PICKAXE);
        when(secondary.getType()).thenReturn(Material.IRON_INGOT);
        components.when(() -> ItemComponents.wear(held)).thenReturn(new ItemComponents.Wear(40, 250));
        assertTrue(page("hands").contains("No two-hand controls"));
        when(held.isRepairableBy(secondary)).thenReturn(true);
        assertFalse(page("hands").contains("repair material"));
        components.when(() -> ItemComponents.materialRepair(held)).thenReturn(true);
        assertTrue(page("hands").contains("repair material"));
        assertFalse(page("hands").contains("grindstone"));
        when(held.isRepairableBy(secondary)).thenReturn(false);
        when(secondary.getType()).thenReturn(Material.IRON_PICKAXE);
        components.when(() -> ItemComponents.wear(secondary)).thenReturn(new ItemComponents.Wear(50, 250));
        assertTrue(page("hands").contains("grindstone"));
        assertFalse(page("hands").contains("anvil"));
        components.when(() -> ItemComponents.anvilPair(held, secondary)).thenReturn(true);
        assertTrue(page("hands").contains("anvil"));
        assertFalse(page("hands").contains("repair material"));
    }

    @Test
    void offhandSearchFollowsServerSettingsAndRefreshWithoutInspectingPrimaryItems() {
        var result = PlayerGuide.page("lv", "OFFHAND", "all", config, player, null);
        var clicks = result.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.runCommand("/lv help"), ClickEvent.runCommand("/lv help offhand")), clicks);
        assertTrue(page("offhand").contains("building samples"));
        config.set("place-samples", false);
        assertFalse(page("offhand").contains("building samples"));
        when(secondary.getType()).thenReturn(Material.PAPER);
        assertTrue(page("offhand").contains("offhand to reverse"));
        assertFalse(page("offhand").contains("tabletop food"));
        assertTrue(page("offhand").contains("private packing list"));
        config.set("carried-storage", false);
        assertFalse(page("offhand").contains("private packing list"));
        config.set("world-displays", false);
        assertTrue(page("offhand").contains("counterclockwise"));
        assertFalse(page("offhand").contains("lowered spyglass"));
        when(secondary.getType()).thenReturn(Material.AIR);
        when(secondary.isEmpty()).thenReturn(true);
        assertTrue(page("offhand").contains("Try paper"));
        verify(player.getInventory(), never()).getItemInMainHand();
        verify(player, never()).getEyeLocation();
        verify(secondary, never()).clone();
        verify(secondary, never()).getItemMeta();
    }

    @ParameterizedTest
    @CsvSource({"APPLE,food", "BOOK,book", "POTION,potion", "EMERALD,ingot"})
    void eitherHandPlacementIsAlsoAvailableInTheOffhandGuide(Material material, String name) {
        when(secondary.getType()).thenReturn(material);
        assertTrue(page("offhand").contains(name + " in either hand"));
        config.set("placed-items", false);
        assertFalse(page("offhand").contains("in either hand"));
    }

    @ParameterizedTest
    @CsvSource({"COMPASS,Matching previews", "COMPASS,book and quill", "RECOVERY_COMPASS,missing supplies",
            "GLOW_INK_SAC,brief outline", "GLOWSTONE_DUST,center", "FLOWER_POT,tabletop plants", "CLOCK,next full moon",
            "STRING,spyglass", "NAME_TAG,label your marker", "BRUSH,banner design", "BRUSH,one replacement", "BRUSH,decorated pot",
            "SCAFFOLDING,walkway height", "CHEST,loose supplies", "BRUSH,trim and dye color", "REDSTONE,repeater positions", "PAPER,batch time",
            "PAPER,firework", "LEAD,circle", "COMPASS,locate request", "STICK,one per post", "BOWL,which foods",
            "ARROW,roofline", "SPECTRAL_ARROW,connected border",
            "LEATHER_HORSE_ARMOR,dye slots", "WOLF_ARMOR,dye slots", "HOPPER,move one piece",
            "CRAFTING_TABLE,repeat a display",
            "WRITABLE_BOOK,packing goals", "REDSTONE_TORCH,disc length", "PAPER,one serving", "PAPER,saved respawn"})
    void offhandTipsShowTheMatchingPartner(Material material, String tip) {
        when(secondary.getType()).thenReturn(material);
        assertTrue(page("offhand").contains(tip));
        assertFalse(page("offhand").contains("/lv present"));
    }

    @Test
    void handLookupsReadDamageOnceAndSuggestTheAppropriateRole() {
        components.when(() -> ItemComponents.wear(secondary)).thenReturn(new ItemComponents.Wear(5, 120));
        String result = page("offhand");
        assertTrue(result.contains("two worn tools"));
        assertTrue(result.contains("grindstone"));
        assertFalse(result.contains("repair material"));
        components.verify(() -> ItemComponents.wear(secondary));
        components.when(() -> ItemComponents.visibleBlock(secondary)).thenReturn(true);
        assertTrue(page("offhand").contains("shell costs"));
        components.when(() -> ItemComponents.wear(held)).thenReturn(new ItemComponents.Wear(5, 120));
        assertFalse(page("held").contains("repair material"));
        components.when(() -> ItemComponents.materialRepair(held)).thenReturn(true);
        assertTrue(page("held").contains("repair material"));
        components.verify(() -> ItemComponents.wear(held), times(2));
    }

    @Test
    void heldRefreshUsesTheCurrentItemAndNeverPublishesIt() {
        var page = PlayerGuide.page("lv", "held", "all", config, player, null);
        var clicks = page.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.runCommand("/lv help"), ClickEvent.runCommand("/lv help held")), clicks);
        assertTrue(page("held").contains("animal"));
        assertTrue(page("held").contains("tool or clock"));
        assertTrue(page("held").contains("campfires"));
        when(held.getType()).thenReturn(Material.EMERALD);
        assertFalse(page("held").contains("clock"));
        assertTrue(page("held").contains("gem"));
        assertTrue(page("held").contains("villager"));
        config.set("place-treasures", false);
        assertFalse(page("held").contains("gem"));
        assertTrue(page("held").contains("villager"));
        config.set("trader-inspection", false);
        assertTrue(page("held").contains("/lv present"));
        assertTrue(page("held").contains("/lv present status"));
        config.set("item-presentations", false);
        assertTrue(page("held").contains("No special controls"));
        verify(held, never()).clone();
        verify(player, never()).getPersistentDataContainer();
    }

    @ParameterizedTest
    @CsvSource({"WRITTEN_BOOK,Stack up to four", "HONEY_BOTTLE,bottle or potion", "APPLE,food", "BRUSH,clockwise",
            "BRUSH,suspicious sand",
            "IRON_PICKAXE,offhand", "STICK,turn a display", "FEATHER,top book", "COMPASS,Matching previews",
            "STICK,offhand to reverse", "FEATHER,offhand to go back", "BRUSH,counterclockwise",
            "LEAD,pull a display", "LEAD,circle", "STRING,arch", "STRING,one per post", "STRING,diagonal path",
            "WATER_BUCKET,9 × 9", "BUCKET,existing water", "LAPIS_LAZULI,active bookshelves",
            "PISTON,push a display", "STICKY_PISTON,push a display",
            "LEAD,repeat a display", "PISTON,repeat a display", "STICKY_PISTON,repeat a display",
            "SHIELD,banner design", "GREEN_BANNER,banner design", "DECORATED_POT,pot in your main hand",
            "STRING,measure", "STRING,measure rotate", "STRING,measure mirror x", "STRING,measure move",
            "BONE_MEAL,berry plants", "SPYGLASS,zoomed", "FISHING_ROD,bite cue", "GLOWSTONE,anchor",
            "OAK_BOAT,boarding width", "BAMBOO_CHEST_RAFT,boarding width",
            "CARROT_ON_A_STICK,at a pig", "WARPED_FUNGUS_ON_A_STICK,at a strider",
            "RECOVERY_COMPASS,bearing", "ARMADILLO_SCUTE,armored wolf", "REDSTONE_TORCH,note block",
            "LEATHER_BOOTS,trim and dye color", "DIAMOND_CHESTPLATE,trim and dye color",
            "LEATHER_HORSE_ARMOR,tabletop dye palette", "WOLF_ARMOR,tabletop dye palette",
            "RED_DYE,four dyes", "RED_DYE,dye slots", "LIGHT_BLUE_DYE,dye slots",
            "CLOCK,next full moon", "BOOK,next full moon",
            "BOW,next arrow", "CROSSBOW,loaded crossbow", "TIPPED_ARROW,four arrows", "TRIDENT,Riptide", "FIREWORK_ROCKET,elytra", "FIREWORK_STAR,firework", "ELYTRA,glide time",
            "MUSIC_DISC_WAIT,disc length", "MUSIC_DISC_CREATOR_MUSIC_BOX,disc length",
            "MUSIC_DISC_STAL,display up to four discs",
            "LANTERN,decorative lanterns", "WAXED_OXIDIZED_COPPER_LANTERN,decorative lanterns",
            "HEART_POTTERY_SHERD,four artifacts", "FLOW_BANNER_PATTERN,four artifacts",
            "NETHERITE_UPGRADE_SMITHING_TEMPLATE,four artifacts",
            "WRITABLE_BOOK,?iron", "WRITABLE_BOOK,/lv present list", "HONEYCOMB,check wax", "FLINT_AND_STEEL,portal",
            "TORCH,read light", "SOUL_TORCH,read light", "COPPER_TORCH,read light", "CHERRY_PLANKS,building samples",
            "STONE,building samples", "COBBLESTONE,building samples", "POLISHED_DEEPSLATE,building samples",
            "PAPER,matching supplies", "FLOWER_POT,tabletop plants", "OAK_SAPLING,flower pot", "ALLIUM,flower pot",
            "GREEN_SHULKER_BOX,packing list", "BUNDLE,packing list"})
    void heldControlsMatchTheGestureForEachItem(Material material, String expected) {
        when(held.getType()).thenReturn(material);
        assertTrue(page("held").contains(expected));
        assertFalse(page("held").contains("sneak-punch with an empty main hand"));
        assertEquals(CarriedStorage.bundle(material), page("held").contains("pack a display"));
    }

    @Test
    void emptyHandsAndDamagedGearGiveDifferentSuggestions() {
        when(held.getAmount()).thenReturn(0);
        when(held.getType()).thenReturn(Material.AIR);
        when(held.isEmpty()).thenReturn(true);
        String empty = page("held");
        assertTrue(empty.contains("sneak-punch"));
        assertTrue(empty.contains("farmland"));
        assertFalse(empty.contains("/lv present to show"));
        assertTrue(empty.contains("/lv present 64 oak_log"));
        assertTrue(empty.contains("/lv present private 64 oak_log"));
        config.set("item-presentations", false);
        assertFalse(page("held").contains("/lv present 64 oak_log"));
        config.set("item-presentations", true);
        assertTrue(empty.contains("/lv locate request"));
        when(held.getAmount()).thenReturn(1);
        when(held.getType()).thenReturn(Material.IRON_AXE);
        when(held.isEmpty()).thenReturn(false);
        assertFalse(page("held").contains("anvil"));
        components.when(() -> ItemComponents.wear(held)).thenReturn(new ItemComponents.Wear(5, 250));
        assertTrue(page("held").contains("anvil"));
        assertTrue(page("held").contains("two worn tools"));
        config.set("anvil-estimates", false);
        assertFalse(page("held").contains("two worn tools"));
        assertTrue(page("held").contains("grindstone"));
        config.set("grindstone-estimates", false);
        assertFalse(page("held").contains("grindstone"));
        config.set("anvil-estimates", true);
        assertTrue(page("held").contains("two worn tools"));
        verify(held, never()).computeTooltipLines(any(), any());
        components.when(() -> ItemComponents.wear(held)).thenReturn(null);
        components.when(() -> ItemComponents.hidesName(held)).thenReturn(true);
        assertFalse(page("held").contains("/lv present"));
        assertFalse(page("held").contains("anvil"));
    }

    @Test
    void framedBookReadingIsIndependentOfTheOtherLibraryAndHoverOptions() {
        when(held.getType()).thenReturn(Material.FEATHER);
        config.set("hover-labels", false);
        config.set("placed-items", false);
        config.set("read-chiseled-books", true);
        assertFalse(page("held").contains("framed signed book"));
        config.set("read-chiseled-books", false);
        config.set("read-framed-books", true);
        assertTrue(page("held").contains("framed signed book"));
        assertTrue(page("inspect").contains("framed signed book"));
        assertFalse(page("shelves").contains("signed book"));
    }

    @Test
    void showsIndependentSavedChoicesDuringGlobalHideAndUsesExplicitActions() {
        HologramGroup.DROPS.setHidden(player, true);
        HologramGroup.GLOBAL.setHidden(player, true);
        var settings = PlayerGuide.page("lv", "SeTTings", "1", config, player, null);
        var links = settings.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of("help", "help settings", "show", "hide hover", "show drops", "hide blocks",
                "hide workstations", "hide activity", "hide animations", "privacy on")
                .stream().map(s -> ClickEvent.runCommand("/lv " + s)).toList(), links);
        assertTrue(page("settings").contains("Inventory privacy  Off [Enable]"));
        HologramGroup.setPrivateInventory(player, true);
        assertTrue(page("settings").contains("Inventory privacy  On [Disable]"));
        assertTrue(page("settings").contains("Group choices stay saved"));
        assertTrue(page("settings").contains("drops  Off [Show]"));
        assertTrue(page("settings").contains("hover  On [Hide]"));
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void refreshIsPersonalAndReflectsChanges() {
        Player other = mock(Player.class);
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        HologramGroup.ACTIVITY.setHidden(other, true);
        assertTrue(page("settings").contains("activity  On [Hide]"));
        HologramGroup.ACTIVITY.setHidden(player, true);
        assertTrue(page("settings").contains("activity  Off [Show]"));
        assertTrue(page("settings").contains("animations also requires activity"));
        assertFalse(page("settings").contains("Group choices stay saved"));
    }

    @Test
    void listsOnlyAvailableGesturesAndHonorsDefaultOffOptions() {
        assertTrue(page("inspect").contains("read light"));
        assertTrue(page("inspect").contains("packing list"));
        assertTrue(page("inspect").contains("check what you carry"));
        assertTrue(page("inspect").contains("?64x oak log"));
        assertTrue(page("inspect").contains("search a held box"));
        assertTrue(page("inspect").contains("packing goals"));
        assertTrue(page("inspect").contains("?64x =stone"));
        assertTrue(page("inspect").contains("/lv locate packed oak log"));
        assertTrue(page("inspect").contains("/lv locate room"));
        config.set("carried-storage", false);
        assertFalse(page("inspect").contains("locate packed"));
        assertFalse(page("inspect").contains("locate room"));
        assertFalse(page("inspect").contains("packing list"));
        assertFalse(page("inspect").contains("check what you carry"));
        assertFalse(page("inspect").contains("?64x oak log"));
        assertFalse(page("inspect").contains("search a held box"));
        assertFalse(page("inspect").contains("packing goals"));
        assertTrue(page("place").contains("building samples"));
        config.set("place-samples", false);
        assertFalse(page("place").contains("building samples"));
        assertTrue(page("place").contains("tabletop plants"));
        config.set("place-plants", false);
        assertFalse(page("place").contains("tabletop plants"));
        assertTrue(page("place").contains("decorative lanterns"));
        config.set("place-lanterns", false);
        assertFalse(page("place").contains("decorative lanterns"));
        assertTrue(page("place").contains("four discs"));
        config.set("place-discs", false);
        assertFalse(page("place").contains("four discs"));
        assertTrue(page("place").contains("pottery sherds"));
        config.set("place-artifacts", false);
        assertFalse(page("place").contains("pottery sherds"));
        assertTrue(page("place").contains("four dyes"));
        config.set("place-dyes", false);
        assertFalse(page("place").contains("four dyes"));
        assertTrue(page("place").contains("four arrows"));
        config.set("place-arrows", false);
        assertFalse(page("place").contains("four arrows"));
        assertTrue(page("workshop").contains("disc length"));
        config.set("light-readings", false);
        assertFalse(page("inspect").contains("read light"));
        assertFalse(page("edit").contains("signed book"));
        assertFalse(page("shelves").contains("next page"));
        assertFalse(page("shelves").contains("signed book"));
        config.set("read-placed-books", true);
        config.set("shelf-page-seconds", 2);
        config.set("place-tools", false);
        assertTrue(page("shelves").contains("?iron"));
        assertTrue(page("shelves").contains("recovery compass"));
        assertTrue(page("shelves").contains("/lv locate missing"));
        assertTrue(page("shelves").contains("finish one set"));
        when(secondary.getType()).thenReturn(Material.RECOVERY_COMPASS);
        assertTrue(page("offhand").contains("finish one set"));
        config.set("placed-items", false);
        assertFalse(page("offhand").contains("finish one set"));
        assertFalse(page("shelves").contains("finish one set"));
        config.set("placed-items", true);
        assertTrue(page("shelves").contains("/lv locate find oak log"));
        assertTrue(page("shelves").contains("/lv locate list"));
        assertFalse(page("shelves").contains("Packed beside a list entry"));
        config.set("carried-storage", true);
        assertTrue(page("shelves").contains("Packed beside a list entry"));
        config.set("carried-storage", false);
        assertTrue(page("inspect").contains("/lv locate request"));
        config.set("item-presentations", false);
        assertFalse(page("inspect").contains("/lv locate request"));
        config.set("item-presentations", true);
        when(held.getType()).thenReturn(Material.RECOVERY_COMPASS);
        assertTrue(page("held").contains("missing supplies"));
        when(held.getType()).thenReturn(Material.WRITABLE_BOOK);
        assertTrue(page("held").contains("missing supplies"));
        config.set("shelf-finder", false);
        assertFalse(page("inspect").contains("/lv locate request"));
        assertFalse(page("shelves").contains("locate"));
        assertFalse(page("held").contains("missing supplies"));
        assertTrue(page("edit").contains("signed book"));
        assertTrue(page("shelves").contains("next page"));
        config.set("read-chiseled-books", true);
        config.set("shelves", false);
        assertTrue(page("shelves").contains("signed book"));
        assertFalse(page("shelves").contains("open storage"));
        config.set("shelves", true);
        assertFalse(page("shelves").contains("compass"));
        assertFalse(page("shelves").contains("?iron"));
        assertTrue(page("explore").contains("string"));
        assertTrue(page("explore").contains("glow ink sac"));
        assertTrue(page("explore").contains("glowstone dust"));
        assertTrue(page("explore").contains("repeater positions"));
        assertTrue(page("explore").contains("Copy list for rails, wire, scaffolding, obsidian or torches"));
        assertFalse(page("explore").contains("measure packed"));
        assertTrue(page("explore").contains("measure list"));
        config.set("carried-storage", true);
        assertTrue(page("explore").contains("measure packed"));
        config.set("carried-storage", false);
        assertTrue(page("explore").contains("nearby stretch"));
        assertTrue(page("explore").contains("border"));
        assertTrue(page("explore").contains("/lv measure"));
        assertTrue(page("explore").contains("/lv pin share"));
        assertTrue(page("explore").contains("/lv pin copy"));
        assertTrue(page("explore").contains("lowered spyglass"));
        config.set("pin-sharing", false);
        assertFalse(page("explore").contains("lowered spyglass"));
        assertFalse(page("explore").contains("pin share"));
        assertTrue(page("explore").contains("/lv pin status"));
        assertTrue(page("explore").contains("pin clear"));
        assertTrue(page("explore").contains("ordinary compass"));
        assertTrue(page("explore").contains("next full moon"));
        assertTrue(page("explore").contains("firework"));
        assertTrue(page("explore").contains("glide time"));
        config.set("firework-readings", false);
        assertFalse(page("explore").contains("firework"));
        assertFalse(page("explore").contains("glide time"));
        assertTrue(page("explore").contains("Riptide"));
        assertTrue(page("explore").contains("loaded crossbow"));
        config.set("projectile-readings", false);
        assertFalse(page("explore").contains("loaded crossbow"));
        assertFalse(page("explore").contains("Riptide"));
        config.set("moon-calendar", false);
        assertFalse(page("explore").contains("next full moon"));
        assertTrue(page("explore").contains("lightning rod"));
        config.set("weather-clock", false);
        assertFalse(page("explore").contains("lightning rod"));
        assertTrue(page("explore").contains("active spyglass marker"));
        assertTrue(page("explore").contains("corner up to 64 blocks"));
        assertTrue(page("explore").contains("from a marker"));
        assertTrue(page("explore").contains("from your marker"));
        config.set("spyglass-pins", false);
        assertFalse(page("explore").contains("from your marker"));
        assertFalse(page("explore").contains("from a marker"));
        assertFalse(page("explore").contains("active spyglass marker"));
        assertFalse(page("explore").contains("corner up to 64 blocks"));
        assertTrue(page("explore").contains("/lv measure time"));
        assertTrue(page("explore").contains("/lv measure view time"));
        assertTrue(page("explore").contains("/lv measure view lap"));
        assertTrue(page("explore").contains("/lv measure group lap"));
        assertTrue(page("explore").contains("/lv measure group"));
        assertTrue(page("explore").contains("/lv measure view group"));
        when(held.getType()).thenReturn(Material.STRING);
        when(secondary.getType()).thenReturn(Material.CLOCK);
        assertTrue(page("hands").contains("click Time run"));
        config.set("measurement-sharing", false);
        assertFalse(page("explore").contains("/lv measure view time"));
        assertFalse(page("explore").contains("/lv measure view lap"));
        assertTrue(page("explore").contains("/lv measure lap"));
        assertFalse(page("explore").contains("/lv measure group"));
        assertFalse(page("explore").contains("/lv measure view group"));
        assertTrue(page("explore").contains("/lv measure time"));
        assertTrue(page("explore").contains("saved respawn"));
        assertFalse(page("explore").contains("pin clear"));
        assertFalse(page("explore").contains("pin status"));
        assertTrue(page("explore").contains("bearing"));
        config.set("compass-readings", false);
        assertFalse(page("explore").contains("saved respawn"));
        assertFalse(page("explore").contains("bearing"));
        assertTrue(page("explore").contains("portal"));
        assertTrue(page("explore").contains("Fire Resistance"));
        config.set("portal-estimates", false);
        assertFalse(page("explore").contains("estimate coordinates"));
        assertTrue(page("explore").contains("portal frame"));
        assertFalse(page("explore").contains("Fire Resistance"));
        config.set("block-measurements", false);
        assertFalse(page("explore").contains("portal frame"));
        assertFalse(page("explore").contains("/lv measure"));
        assertFalse(page("explore").contains("string"));
        assertFalse(page("explore").contains("glow ink sac"));
        assertFalse(page("explore").contains("glowstone dust"));
        assertFalse(page("explore").contains("repeater positions"));
        assertFalse(page("explore").contains("border"));
        assertTrue(page("farm").contains("bone meal"));
        assertTrue(page("farm").contains("water bucket"));
        assertTrue(page("farm").contains("existing water with an empty bucket"));
        assertTrue(page("farm").contains("clear exit"));
        config.set("farm-inspection", false);
        assertFalse(page("farm").contains("clear exit"));
        assertFalse(page("farm").contains("existing water with an empty bucket"));
        assertTrue(page("farm").contains("sulfur cube"));
        assertFalse(page("farm").contains("soil with a water bucket"));
        assertTrue(page("farm").contains("drying time"));
        assertFalse(page("farm").contains("bone meal"));
        assertFalse(page("farm").contains("farmland"));
        assertTrue(page("inspect").contains("emerald"));
        assertTrue(page("inspect").contains("decorated pot"));
        assertTrue(page("inspect").contains("pot in your main hand"));
        config.set("pot-recipes", false);
        assertFalse(page("inspect").contains("decorated pot"));
        assertFalse(page("inspect").contains("pot in your main hand"));
        assertTrue(page("inspect").contains("suspicious sand"));
        config.set("archaeology-hints", false);
        assertFalse(page("inspect").contains("suspicious sand"));
        assertTrue(page("inspect").contains("loom layers"));
        assertTrue(page("inspect").contains("banner design"));
        assertTrue(page("inspect").contains("honeycomb"));
        config.set("wax-inspection", false);
        assertFalse(page("inspect").contains("honeycomb"));
        config.set("banner-patterns", false);
        assertFalse(page("inspect").contains("banner design"));
        assertFalse(page("inspect").contains("loom layers"));
        config.set("trader-inspection", false);
        assertFalse(page("inspect").contains("emerald"));
        assertTrue(page("farm").contains("animal"));
        assertTrue(page("workshop").contains("clock"));
        assertTrue(page("workshop").contains("anvil"));
        assertTrue(page("workshop").contains("redstone torch"));
        config.set("redstone-labels", false);
        assertFalse(page("workshop").contains("redstone torch"));
        assertTrue(page("inspect").contains("/lv present"));
        assertTrue(page("inspect").contains("/lv present private"));
        assertTrue(page("inspect").contains("/lv present offer"));
        assertTrue(page("inspect").contains("/lv present compare"));
        config.set("item-presentations", false);
        assertFalse(page("inspect").contains("present"));
        assertFalse(page("place").contains("tool"));
        config.set("world-displays", false);
        assertTrue(page("inspect").contains("armor stands"));
        assertTrue(page("farm").contains("disabled"));
        assertTrue(page("workshop").contains("disabled"));
        assertTrue(page("explore").contains("disabled"));
        config.set("placed-items", false);
        assertTrue(page("place").contains("disabled"));
        assertTrue(page("edit").contains("disabled"));
    }

    @Test
    void searchesEnabledControlsByAllWordsAndKeepsNavigationReadOnly() {
        var grid = PlainTextComponentSerializer.plainText().serialize(PlayerGuide.find("lv", "water bucket", config));
        assertTrue(grid.contains("water tiles"));
        assertTrue(PlainTextComponentSerializer.plainText().serialize(PlayerGuide.find("lv", "water bucket drying", config))
                .contains("drying time"));
        config.set("animal-inspection", false);
        config.set("block-measurements", false);
        var result = PlayerGuide.find("lv", "  BuCkEt_WATER   ", config);
        var text = PlainTextComponentSerializer.plainText().serialize(result);
        assertTrue(text.contains("9 × 9"), text);
        assertFalse(text.contains("armor stands"));
        var clicks = result.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of(ClickEvent.runCommand("/lv help"), ClickEvent.suggestCommand("/lv help find "),
                ClickEvent.runCommand("/lv help farm"), ClickEvent.runCommand("/lv help farm 2")), clicks);
        assertTrue(text.contains("[Farm] [p2]"));
        config.set("farm-inspection", false);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(PlayerGuide.find("lv", "water bucket", config))
                .contains("No matching"));
        verifyNoInteractions(held);
        verify(player, never()).getPersistentDataContainer();
        verify(player, never()).getEyeLocation();
    }

    @Test
    void repeatedSearchesFollowTheCurrentAliasAndSettingsEvenWhenTheTipCountIsUnchanged() {
        var plain = PlainTextComponentSerializer.plainText();
        var before = PlayerGuide.find("lv", "/lv locate", config);
        assertTrue(plain.serialize(before).contains("/lv locate"));
        assertEquals(before, PlayerGuide.find("lv", "/lv locate", config));
        assertTrue(plain.serialize(PlayerGuide.find("lumiview", "/lv locate", config)).contains("No matching"));
        assertEquals(before, PlayerGuide.find("lv", "/lv locate", config));

        config.set("archaeology-hints", false);
        assertTrue(plain.serialize(PlayerGuide.find("lv", "brushing", config)).contains("No matching"));
        config.set("archaeology-hints", true);
        config.set("wax-inspection", false);
        assertTrue(plain.serialize(PlayerGuide.find("lv", "brushing", config)).contains("suspicious sand"));
        assertTrue(plain.serialize(PlayerGuide.find("lv", "honeycomb wax", config)).contains("No matching"));
        config.set("wax-inspection", true);
        assertTrue(plain.serialize(PlayerGuide.find("lv", "honeycomb wax", config)).contains("wax on copper"));
        verify(player, never()).getInventory();
    }

    @Test
    void broadHelpSearchShowsOneExamplePerTopicAndSkipsInactiveFeatures() {
        var text = PlainTextComponentSerializer.plainText();
        var matches = PlayerGuide.find("lv", "sneak", config);
        var topics = matches.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList();
        assertEquals(topics.stream().distinct().toList(), topics);
        assertTrue(topics.containsAll(List.of(ClickEvent.runCommand("/lv help place"), ClickEvent.runCommand("/lv help farm"),
                ClickEvent.runCommand("/lv help explore"))));
        assertTrue(text.serialize(matches).lines().count() <= 8);
        assertTrue(text.serialize(PlayerGuide.find("lv", "chiseled feather", config)).contains("No matching"));
        config.set("read-chiseled-books", true);
        assertTrue(text.serialize(PlayerGuide.find("lv", "chiseled feather", config)).contains("signed book"));
        assertTrue(text.serialize(PlayerGuide.find("lv", "sneak-right-click", config)).contains("solid top"));
        assertTrue(text.serialize(PlayerGuide.find("lv", "empty  bucket", config)).contains("existing water"));
        assertTrue(text.serialize(PlayerGuide.find("lv", "jukebox", config)).contains("disc length"));
        assertTrue(text.serialize(PlayerGuide.find("lv", "last slot", config)).contains("chiseled bookshelf"));
        config.set("redstone-labels", false);
        assertTrue(text.serialize(PlayerGuide.find("lv", "jukebox", config)).contains("No matching"));
        assertEquals(PlayerGuide.find("lv", "", config), PlayerGuide.find("lv", " __--  ", config));
    }

    @ParameterizedTest
    @CsvSource({"inventory privacy,private", "hide animations,activity", "show drops,hover", "holograms,block",
            "private previews,privacy", "show workstations,animations"})
    void searchingPreferencesOnlyLinksToTheSettingsPage(String query, String hint) {
        var result = PlayerGuide.find("lv", query, config);
        String text = PlainTextComponentSerializer.plainText().serialize(result);
        assertTrue(text.contains("[Settings]"), text);
        assertTrue(text.contains(hint), text);
        assertEquals(List.of(ClickEvent.runCommand("/lv help"), ClickEvent.suggestCommand("/lv help find "),
                ClickEvent.runCommand("/lv help settings")),
                result.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
        assertTrue(PlayerGuide.pageOptions("lv", "settings", config).isEmpty());
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void wordsInASearchNeverBecomeCommandsOrChangePreferences() {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        doCallRealMethod().when(plugin).onTabComplete(any(), any(), anyString(), any());
        var command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"HELP", "FiNd", "glow", "ink"}));
        verify(player).sendMessage(PlayerGuide.find("lv", "glow ink", config));
        assertEquals(List.of("find"), plugin.onTabComplete(player, command, "lv", new String[]{"help", "FI"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"help", "find", ""}).isEmpty());
        var missing = PlayerGuide.find("lv", "/lv hide drops", config);
        assertFalse(PlainTextComponentSerializer.plainText().serialize(missing).contains("/lv hide"));
        assertEquals(List.of(ClickEvent.runCommand("/lv help"), ClickEvent.suggestCommand("/lv help find ")),
                missing.children().stream().map(Component::clickEvent).filter(java.util.Objects::nonNull).toList());
        verify(player, never()).getPersistentDataContainer();
    }

    @Test
    void menuAndCaseInsensitiveHelpNeverWriteVisibilitySettings() {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        doCallRealMethod().when(plugin).onTabComplete(any(), any(), anyString(), any());
        var command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        for (String[] args : List.of(new String[0], new String[]{"HELP"}, new String[]{"help", "show", "drops"})) {
            assertTrue(plugin.onCommand(player, command, "lv", args));
        }
        verify(player, times(3)).sendMessage(PlayerGuide.menu("lv"));
        assertTrue(plugin.onCommand(player, command, "lv", new String[]{"hElP", "pLaCe"}));
        verify(player).sendMessage(PlayerGuide.page("lv", "place", "1", config, player, null));
        assertEquals(List.of("edit", "explore"), plugin.onTabComplete(player, command, "lv", new String[]{"HELP", "E"}));
        assertEquals(List.of("held", "here"), plugin.onTabComplete(player, command, "lv", new String[]{"HELP", "HE"}));
        assertTrue(plugin.onTabComplete(player, command, "lv", new String[]{"help", "drops"}).isEmpty());
        verify(player, never()).getPersistentDataContainer();
    }
}
