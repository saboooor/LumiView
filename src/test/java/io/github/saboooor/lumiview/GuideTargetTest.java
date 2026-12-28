package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.CopperBulb;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GuideTargetTest {
    private final Player viewer = mock(Player.class);
    private final World world = mock(World.class);
    private final YamlConfiguration config = new YamlConfiguration();
    private final PlacedItems placed = mock(PlacedItems.class);
    private final Block block = mock(Block.class);
    private final Vector point = new Vector(3, 65, 6);
    private Entity target;

    @BeforeEach
    void setup() {
        when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
        when(viewer.getEyeLocation()).thenReturn(new Location(world, 3, 65, 3));
        when(viewer.isChunkSent(0L)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.rayTrace(any(), any(), eq(6.0), eq(FluidCollisionMode.NEVER), eq(false), eq(0.0), any()))
                .thenAnswer(call -> {
                    if (target == null) return new RayTraceResult(point, block, BlockFace.NORTH);
                    Predicate<Entity> filter = call.getArgument(6);
                    return filter.test(target) ? new RayTraceResult(point, target) : null;
                });
    }

    private String here() {
        var result = PlayerGuide.page("lv", "HERE", config, viewer, placed);
        assertTrue(result.children().stream().anyMatch(part -> ClickEvent.runCommand("/lv help here").equals(part.clickEvent())));
        return PlainTextComponentSerializer.plainText().serialize(result);
    }

    @ParameterizedTest
    @CsvSource({"OAK_SHELF,open storage", "CHISELED_BOOKSHELF,shelf slot", "PITCHER_CROP,bone meal",
            "BAMBOO_WALL_HANGING_SIGN,honeycomb", "WEATHERED_LIGHTNING_ROD,honeycomb",
            "DECORATED_POT,crafting recipe", "RED_WALL_BANNER,loom layers", "RESPAWN_ANCHOR,glowstone",
            "SOUL_CAMPFIRE,lit campfires", "SMOKER,burning furnaces", "BREWING_STAND,brewing stands",
            "CHIPPED_ANVIL,damaged gear", "REDSTONE_LAMP,redstone torch", "STONE,within six blocks",
            "OBSIDIAN,flint and steel", "NETHER_PORTAL,flint and steel", "CRYING_OBSIDIAN,within six blocks"})
    void offersRelevantControlsWithoutReadingOrChangingInventories(Material type, String action) {
        when(block.getType()).thenReturn(type);
        String page = here();
        assertTrue(page.contains(action), page);
        assertFalse(page.contains("sneak-punch"));
        assertFalse(page.contains("/lv present"));
        verify(block, never()).getState(anyBoolean());
        verify(block, never()).getState();
        verify(viewer, never()).getInventory();
        verify(viewer, never()).getPersistentDataContainer();
    }

    @Test
    void overlappingActionsAreFilteredIndividuallyAndDoNotReportPrivateReadings() {
        var bulb = mock(CopperBulb.class);
        when(block.getBlockData()).thenReturn(bulb);
        when(block.getType()).thenReturn(Material.WAXED_WEATHERED_COPPER_BULB);
        String page = here();
        assertTrue(page.contains("honeycomb"));
        assertTrue(page.contains("redstone torch"));
        assertFalse(page.contains("Weathered"));
        config.set("wax-inspection", false);
        page = here();
        assertFalse(page.contains("honeycomb"));
        assertTrue(page.contains("redstone torch"));
        config.set("world-displays", false);
        assertFalse(here().contains("redstone torch"));
        verifyNoInteractions(bulb);
    }

    @Test
    void refreshUsesTheCurrentTargetAndPreservesIndependentReadingPermissions() {
        when(block.getType()).thenReturn(Material.FURNACE, Material.BREWING_STAND, Material.SWEET_BERRY_BUSH,
                Material.CHISELED_BOOKSHELF);
        String page = here();
        assertTrue(page.contains("burning furnaces"));
        assertFalse(page.contains("brewing stands"));
        config.set("brewing-stands", false);
        assertFalse(here().contains("clock"));
        page = here();
        assertTrue(page.contains("bone meal"));
        assertFalse(page.contains("both hands empty"));
        config.set("shelves", false);
        assertFalse(here().contains("signed book"));
        config.set("read-chiseled-books", true);
        assertTrue(here().contains("signed book"));
    }

    private <T extends Entity> T lookAt(Class<T> type) {
        T entity = mock(type);
        when(entity.isTrackedBy(viewer)).thenReturn(true);
        when(viewer.canSee(entity)).thenReturn(true);
        target = entity;
        return entity;
    }

    @Test
    void creatureHelpRequiresASentVisibleTargetAndNeverReadsEquipmentOrOffers() {
        Wolf wolf = lookAt(Wolf.class);
        when(viewer.isChunkSent(0L)).thenReturn(false, true);
        assertFalse(here().contains("armored wolf"));
        when(wolf.isInvisible()).thenReturn(true, false);
        assertFalse(here().contains("armored wolf"));
        when(wolf.isTrackedBy(viewer)).thenReturn(false, true);
        assertFalse(here().contains("armored wolf"));
        when(viewer.canSee(wolf)).thenReturn(false, true);
        assertFalse(here().contains("armored wolf"));
        assertTrue(here().contains("armored wolf"));
        verify(wolf, never()).getEquipment();
        Villager villager = lookAt(Villager.class);
        assertTrue(here().contains("emerald"));
        assertFalse(here().contains("animal"));
        verify(villager, never()).getRecipes();
        verify(villager, never()).getInventory();
    }

    @Test
    void playerHelpDoesNotQueryPrivateOffersOrHandsAndOtherPluginsHitboxesAreIgnored() {
        Player friend = lookAt(Player.class);
        when(friend.canSee(viewer)).thenReturn(false, true);
        assertFalse(here().contains("pin copy"));
        String page = here();
        assertTrue(page.contains("pin copy"));
        assertTrue(page.contains("/lv present"));
        verify(friend, never()).getInventory();
        var box = lookAt(Interaction.class);
        when(placed.isHitbox(box)).thenReturn(false, true);
        assertFalse(here().contains("sneak-punch"));
        assertTrue(here().contains("sneak-punch"));
        verify(placed, never()).hoverTarget(any());
    }
}
