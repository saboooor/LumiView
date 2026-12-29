package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.PluginCommandYamlParser;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

/** Exercise the resources Gradle actually processes for a fresh installation. */
class PluginResourcesTest {
    private static PluginDescriptionFile descriptor() throws Exception {
        try (var stream = LumiViewPlugin.class.getResourceAsStream("/plugin.yml")) {
            assertNotNull(stream);
            return new PluginDescriptionFile(stream);
        }
    }

    @Test
    @SuppressWarnings("deprecation") // Paper's plugin.yml command parser asks the plugin for its description.
    void documentedShortcutResolvesToTheSamePermissionAndHandler() throws Exception {
        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getDescription()).thenReturn(descriptor());
        var commands = new SimpleCommandMap(mock(Server.class), new HashMap<>());
        commands.registerAll("lumiview", PluginCommandYamlParser.parse(plugin));
        var primary = commands.getCommand("lumiview");
        assertNotNull(primary);
        assertSame(primary, commands.getCommand("lv"));
        assertEquals("lumiview.toggle", primary.getPermission());
        var player = mock(Player.class);
        when(plugin.isEnabled()).thenReturn(true);
        when(player.hasPermission("lumiview.toggle")).thenReturn(true);
        when(plugin.onCommand(eq(player), same(primary), eq("lv"), any())).thenReturn(true);
        assertTrue(commands.dispatch(player, "lv help match"));
        verify(plugin).onCommand(player, primary, "lv", new String[]{"help", "match"});
    }

    @Test
    void descriptorDeclaresThePluginDependencyAndMatchesCommandCompletions() throws Exception {
        var info = descriptor();
        assertEquals(LumiViewPlugin.class.getName(), info.getMain());
        assertFalse(info.getVersion().contains("${"));
        assertTrue(info.getDepend().contains("packetevents"));

        var command = mock(Command.class);
        when(command.getName()).thenReturn("lumiview");
        var plugin = mock(LumiViewPlugin.class, CALLS_REAL_METHODS);
        var player = mock(Player.class);
        var actions = plugin.onTabComplete(player, command, "lumiview", new String[]{""});
        var groups = plugin.onTabComplete(player, command, "lumiview", new String[]{"status", ""});
        var declaration = info.getCommands().get("lumiview");
        assertNotNull(declaration);
        var topics = plugin.onTabComplete(player, command, "lumiview", new String[]{"help", ""});
        var presentation = plugin.onTabComplete(player, command, "lumiview", new String[]{"present", ""});
        var pin = plugin.onTabComplete(player, command, "lumiview", new String[]{"pin", ""});
        var privacy = plugin.onTabComplete(player, command, "lumiview", new String[]{"privacy", ""});
        var measure = plugin.onTabComplete(player, command, "lumiview", new String[]{"measure", ""});
        var play = plugin.onTabComplete(player, command, "lumiview", new String[]{"play", ""});
        var controls = actions.stream().filter(action -> !List.of("help", "present", "pin", "locate", "privacy", "measure", "play")
                .contains(action)).toList();
        assertEquals(List.of("status", "stop", "private", "offer", "compare", "16", "64", "list", "check", "fill", "shell", "border", "frame"), presentation);
        assertEquals(List.of("frame"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "private", "fr"}));
        assertEquals(List.of("list"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "private", "li"}));
        assertEquals(List.of("missing"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "private", "m"}));
        assertEquals(List.of("packed"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "private", "missing", "p"}));
        assertEquals(List.of("packed"), plugin.onTabComplete(player, command, "lv", new String[]{"present", "check", "p"}));
        assertEquals(List.of("stop"), plugin.onTabComplete(player, command, "lv", new String[]{"measure", "compare", "s"}));
        assertEquals("/lumiview measure [" + String.join("|", measure)
                + "]\n/lumiview measure view [list|packed|time|group|lap]\n/lumiview measure group [lap]\n/lumiview measure time [stop]"
                + "\n/lumiview measure compare [stop]\n/lumiview measure checkpoint [undo|clear]"
                + "\n/lumiview measure rotate [right|left|half]\n/lumiview measure mirror [x|z]"
                + "\n/lumiview play [" + String.join("|", play) + "]\n/lumiview play match [rock|paper|shears|stop]"
                + "\n/lumiview locate [missing|request|room]"
                + "\n/lumiview locate list [1-12 [packed]]\n/lumiview locate find <words...>\n/lumiview locate packed [words...]"
                + "\n/lumiview privacy [" + String.join("|", privacy)
                + "]\n/lumiview pin <" + String.join("|", pin)
                + ">\n/lumiview present [status|stop|offer|compare|amount [item]|list [packed]|check [packed]|fill|shell|border|frame]"
                + "\n/lumiview present private [amount [item]|list|missing [packed]|fill|shell|border|frame]\n/lumiview help ["
                + String.join("|", topics) + "] [page|all]\n/lumiview help find <words...>\n"
                + "/lumiview help item <item> [page|all]\n/lumiview <" + String.join("|", controls)
                + "> [" + String.join("|", groups) + "]", declaration.get("usage"));
        assertEquals("lumiview.toggle", declaration.get("permission"));
        try (var bukkit = mockStatic(Bukkit.class)) {
            var server = mock(Server.class);
            when(server.getPluginManager()).thenReturn(mock(PluginManager.class));
            bukkit.when(Bukkit::getServer).thenReturn(server);
            assertTrue(info.getPermissions().stream().anyMatch(permission ->
                    permission.getName().equals("lumiview.toggle") && permission.getDefault() == PermissionDefault.TRUE));
        }
    }

    @Test
    void freshInstallKeepsExtraDetailsPrivateAndRunsScheduledTasks(@TempDir Path directory) throws Exception {
        var config = new YamlConfiguration();
        try (var stream = LumiViewPlugin.class.getResourceAsStream("/config.yml")) {
            assertNotNull(stream);
            config.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        assertFalse(config.getBoolean("shelf-stock-counts", true));
        assertFalse(config.getBoolean("compact-models", true));
        assertFalse(config.getBoolean("read-placed-books", true));
        assertFalse(config.getBoolean("book-pile-index", true));
        assertFalse(config.getBoolean("read-indexed-books", true));
        assertFalse(config.getBoolean("bookshelf-index", true));
        assertFalse(config.getBoolean("read-chiseled-books", true));
        assertFalse(config.getBoolean("read-framed-books", true));
        assertTrue(config.getBoolean("place-treasures"));
        assertTrue(config.getBoolean("place-tools"));
        assertTrue(config.getBoolean("place-samples"));
        assertTrue(config.getBoolean("place-plants"));
        assertTrue(config.getBoolean("place-lanterns"));
        assertTrue(config.getBoolean("repeat-displays"));
        assertTrue(config.getBoolean("bundle-displays"));
        assertTrue(config.getBoolean("place-discs"));
        assertTrue(config.getBoolean("place-artifacts"));
        assertTrue(config.getBoolean("place-dyes"));
        assertTrue(config.getBoolean("place-arrows"));
        assertTrue(config.getBoolean("carried-storage"));
        assertTrue(config.getBoolean("hand-games"));
        assertEquals(6000, config.getInt("dropped-item-lifetimes.default"));
        assertTrue(config.getConfigurationSection("dropped-item-lifetimes.items").getKeys(false).isEmpty());
        assertTrue(config.getConfigurationSection("dropped-item-lifetimes.worlds").getKeys(false).isEmpty());
        assertTrue(config.getBoolean("food-readings"));
        assertTrue(config.getBoolean("potion-readings"));
        assertTrue(config.getBoolean("shelf-finder"));
        assertTrue(config.getBoolean("item-presentations"));
        assertTrue(config.getBoolean("spyglass-pins"));
        assertTrue(config.getBoolean("pin-sharing"));
        assertTrue(config.getBoolean("block-measurements"));
        assertTrue(config.getBoolean("measurement-sharing"));
        assertTrue(config.getBoolean("compass-readings"));
        assertTrue(config.getBoolean("moon-calendar"));
        assertTrue(config.getBoolean("weather-clock"));
        assertTrue(config.getBoolean("fishing-clock"));
        assertTrue(config.getBoolean("projectile-readings"));
        assertTrue(config.getBoolean("map-planning"));
        assertTrue(config.getBoolean("beacon-planning"));
        assertTrue(config.getBoolean("conduit-planning"));
        assertTrue(config.getBoolean("portal-estimates"));
        assertTrue(config.getBoolean("light-readings"));
        assertTrue(config.getBoolean("pot-recipes"));
        assertTrue(config.getBoolean("archaeology-hints"));
        assertTrue(config.getBoolean("banner-patterns"));
        assertTrue(config.getBoolean("armor-designs"));
        assertTrue(config.getBoolean("template-copies"));
        assertTrue(config.getBoolean("wax-inspection"));
        assertTrue(config.getBoolean("anvil-estimates"));
        assertTrue(config.getBoolean("enchanting-rooms"));
        assertTrue(config.getBoolean("grindstone-estimates"));
        assertTrue(config.getBoolean("mending-estimates"));
        assertTrue(config.getBoolean("farm-inspection"));
        assertTrue(config.getBoolean("trader-inspection"));
        assertTrue(config.getBoolean("crafting-notes"));
        assertEquals(0, config.getInt("shelf-page-seconds", -1));

        var plugin = mock(LumiViewPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(plugin.namespace()).thenReturn("lumiview");
        var logger = mock(Logger.class);
        when(plugin.getLogger()).thenReturn(logger);
        doCallRealMethod().when(plugin).onEnable();
        doCallRealMethod().when(plugin).onDisable();
        doCallRealMethod().when(plugin).onCommand(any(), any(), anyString(), any());
        var manager = mock(PluginManager.class);
        var scheduler = mock(BukkitScheduler.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            plugin.onEnable();
            var viewer = mock(Player.class);
            var command = mock(Command.class);
            when(command.getName()).thenReturn("lumiview");
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"MEASURE"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "CLEAR"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "TIME"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "time", "Stop"}));
            verify(viewer, times(4)).sendMessage(any(net.kyori.adventure.text.Component.class));
            config.set("measurement-sharing", false);
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "ViEw"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "share"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "view", "Time"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "group"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "view", "group"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "VIEW", "Lap"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "GROUP", "LAP"}));
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"measure", "LAP"}));
            verify(viewer, times(7)).sendMessage(net.kyori.adventure.text.Component.text(
                    "Measurement sharing is disabled on this server.", net.kyori.adventure.text.format.NamedTextColor.GRAY));
            config.set("measurement-sharing", true);
            verify(viewer, never()).getInventory();
            verify(manager, never()).registerEvents(isA(BookReading.class), any());
            verify(manager).registerEvents(isA(ShelfUpdates.class), same(plugin));
            verify(manager).registerEvents(isA(PlacedItems.class), same(plugin));
            verify(manager).registerEvents(isA(ProcessingTimers.class), same(plugin));
            verify(manager).registerEvents(isA(SpyglassPins.class), same(plugin));
            verify(manager).registerEvents(isA(FarmInspection.class), same(plugin));
            verify(manager).registerEvents(isA(PickupGoals.class), same(plugin));
            verify(manager).registerEvents(isA(ContainerSignal.class), same(plugin));
            verify(manager).registerEvents(isA(MobLabels.class), same(plugin));
            verify(manager).registerEvents(isA(CraftingNotes.class), same(plugin));
            var inspections = ArgumentCaptor.forClass(SneakInspections.class);
            verify(manager).registerEvents(inspections.capture(), same(plugin));
            assertTrue(inspections.getValue().tools().stream().anyMatch(BlockMeasurements.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(DisplayInspection.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(FoodReading.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(CompassReading.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(WaypointBook.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(SpyglassPins.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(MoonCalendar.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(WeatherClock.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(ProjectileReading.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(TargetScores.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(MendingReading.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(FuelReading.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(ItemPresentations.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(DroppedItemLabels.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(PortalEstimates.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(BeaconPlanning.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(ConduitPlanning.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(LightReading.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(ReactionGame.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(tool -> tool instanceof BrushInspection brush
                    && brush.archaeology()));
            assertTrue(inspections.getValue().tools().stream().anyMatch(TemplateCopies.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(WaxInspection.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(tool -> tool instanceof RepairEstimates repairs && repairs.smithing()));
            assertTrue(inspections.getValue().tools().stream().anyMatch(EnchantingRoom.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(FishingSpot.class::isInstance));
            assertTrue(inspections.getValue().tools().stream().anyMatch(RedstoneLabels.class::isInstance));
            checkSneakListeners(manager, plugin);
            var tasks = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler, atLeastOnce()).runTaskTimer(same(plugin), tasks.capture(), anyLong(), anyLong());
            tasks.getAllValues().forEach(Runnable::run);
            plugin.onDisable();
            config.set("read-chiseled-books", true);
            config.set("placed-items", false);
            config.set("shelves", false);
            config.set("hover-labels", false);
            plugin.onEnable();
            verify(manager).registerEvents(eq(new BookReading(true, false)), same(plugin));
            var packs = mock(PlayerInventory.class);
            when(viewer.getInventory()).thenReturn(packs);
            when(packs.getStorageContents()).thenReturn(new ItemStack[36]);
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"LOCATE", "Packed", "oak", "log"}));
            verify(viewer).sendMessage(net.kyori.adventure.text.Component.text(
                    "No matches in carried boxes or bundles.", net.kyori.adventure.text.format.NamedTextColor.GRAY));
            config.set("carried-storage", false);
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"locate", "packed"}));
            verify(viewer).sendMessage(net.kyori.adventure.text.Component.text(
                    "Carried storage checks are disabled on this server.", net.kyori.adventure.text.format.NamedTextColor.GRAY));
            verify(packs, never()).getItemInMainHand();
            verify(packs).getStorageContents();
            config.set("carried-storage", true);
            assertTrue(plugin.onCommand(viewer, command, "lv", new String[]{"LOCATE", "Room"}));
            verify(viewer).sendMessage(net.kyori.adventure.text.Component.text(
                    "Hold a visible stack other than a shulker box or bundle.", net.kyori.adventure.text.format.NamedTextColor.GRAY));
            plugin.onDisable();
            config.set("read-chiseled-books", false);
            config.set("read-framed-books", true);
            config.set("bookshelf-index", true);
            config.set("beacon-planning", false);
            config.set("conduit-planning", false);
            config.set("enchanting-rooms", false);
            config.set("template-copies", false);
            plugin.onEnable();
            verify(manager).registerEvents(eq(new BookReading(false, true)), same(plugin));
            var listeners = ArgumentCaptor.forClass(SneakInspections.class);
            verify(manager, times(3)).registerEvents(listeners.capture(), same(plugin));
            assertTrue(listeners.getValue().tools().stream().anyMatch(DisplayInspection.class::isInstance));
            assertTrue(listeners.getValue().tools().stream().noneMatch(BeaconPlanning.class::isInstance));
            assertTrue(listeners.getValue().tools().stream().noneMatch(ConduitPlanning.class::isInstance));
            assertTrue(listeners.getValue().tools().stream().noneMatch(EnchantingRoom.class::isInstance));
            assertTrue(listeners.getValue().tools().stream().noneMatch(TemplateCopies.class::isInstance));
            plugin.onDisable();
            verifyNoInteractions(logger);
        }
    }

    private static void checkSneakListeners(PluginManager manager, LumiViewPlugin plugin) throws ReflectiveOperationException {
        var viewer = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        var item = mock(ItemStack.class);
        when(viewer.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(item);
        when(inventory.getItemInOffHand()).thenReturn(mock(ItemStack.class));
        when(item.getType()).thenReturn(Material.DIRT);
        var registered = ArgumentCaptor.forClass(Listener.class);
        verify(manager, atLeastOnce()).registerEvents(registered.capture(), same(plugin));
        for (var listener : registered.getAllValues()) {
            for (var method : listener.getClass().getMethods()) {
                if (method.isAnnotationPresent(EventHandler.class) && method.getParameterCount() == 1
                        && method.getParameterTypes()[0] == PlayerToggleSneakEvent.class) {
                    method.invoke(listener, new PlayerToggleSneakEvent(viewer, true));
                }
            }
        }
        verify(inventory).getItemInMainHand();
    }
}
