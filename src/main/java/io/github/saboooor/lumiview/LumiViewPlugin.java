package io.github.saboooor.lumiview;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Furnace;
import org.bukkit.block.Shelf;
import org.bukkit.block.data.type.Chest.Type;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

/** Shelf items exist only in outgoing block-entity packets, never in world storage. */
public final class LumiViewPlugin extends JavaPlugin implements Listener {
    private static final List<String> ACTIONS = List.of("toggle", "show", "hide", "status", "help", "present", "pin",
            "locate", "privacy", "measure", "play");
    private static final List<String> LIST_ROWS = IntStream.rangeClosed(1, ShelfSearch.MAX_TERMS)
            .mapToObj(Integer::toString).toList();
    private static final List<String> MEASURE_OPTIONS = List.of("share", "view", "stop", "clear", "list", "packed",
            "time", "group", "lap", "checkpoint", "move", "rotate", "mirror", "reverse", "compare", "request");
    private static final Map<String, List<String>> MEASURE_MODES = Map.of(
            "view", List.of("list", "packed", "time", "group", "lap"),
            "compare", List.of("stop"), "time", List.of("stop"), "group", List.of("lap"), "checkpoint", List.of("undo", "clear"),
            "rotate", List.of("right", "left", "half"), "mirror", List.of("x", "z"));
    private ShelfUpdates shelves;
    private PlayerInteractEvent containerCheck;
    private PlacedItems placedItems;
    private HoverLabels hoverLabels;
    private DroppedItemLabels droppedItemLabels;
    private FurnaceLabels furnaceLabels;
    private BrewingStandLabels brewingStandLabels;
    private WorkstationLabels workstationLabels;
    private MobLabels mobLabels;
    private SpyglassPins spyglassPins;
    private TileDisplayLabels tileDisplayLabels;
    private ActivityLabels activityLabels;
    private boolean shelfStockCounts;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        var config = getConfig();
        shelfStockCounts = config.getBoolean("shelf-stock-counts", false);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getOnlinePlayers().forEach(HologramGroup::restore);
        boolean chiseled = config.getBoolean("read-chiseled-books", false);
        boolean framed = config.getBoolean("read-framed-books", false);
        if (chiseled || framed) {
            Bukkit.getPluginManager().registerEvents(new BookReading(chiseled, framed), this);
        }
        if (config.getBoolean("shelves", true)) {
            shelves = new ShelfUpdates(this, config.getInt("shelf-page-seconds", 0), config.getBoolean("shelf-finder", true));
            Bukkit.getPluginManager().registerEvents(shelves, this);
            Bukkit.getScheduler().runTaskTimer(this, shelves::refresh, 1L, 10L);
        }
        if (config.getBoolean("placed-items", true)) {
            placedItems = new PlacedItems(this, config);
            Bukkit.getPluginManager().registerEvents(placedItems, this);
            placedItems.enable();
        }
        if (config.getBoolean("hover-labels", true)) {
            hoverLabels = new HoverLabels(this, placedItems);
            Bukkit.getPluginManager().registerEvents(hoverLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, hoverLabels::refresh, HoverLabels.PERIOD, HoverLabels.PERIOD);
        }
        boolean storage = config.getBoolean("carried-storage", true);
        if (config.getBoolean("dropped-items", true)) {
            droppedItemLabels = new DroppedItemLabels(PacketHolograms.INSTANCE,
                    config.getInt("dropped-item-timer-window-seconds", -1), storage,
                    DropLifetimes.read(config.getConfigurationSection("dropped-item-lifetimes")));
            Bukkit.getPluginManager().registerEvents(droppedItemLabels, this);
            droppedItemLabels.enable();
            Bukkit.getScheduler().runTaskTimer(this, droppedItemLabels::refresh, 2L, 2L);
        }
        if (config.getBoolean("furnaces", true)) {
            furnaceLabels = new FurnaceLabels();
            Bukkit.getPluginManager().registerEvents(furnaceLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, furnaceLabels::refresh, 4L, 4L);
        }
        if (config.getBoolean("brewing-stands", true)) {
            brewingStandLabels = new BrewingStandLabels();
            Bukkit.getPluginManager().registerEvents(brewingStandLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, brewingStandLabels::refresh, 4L, 4L);
        }
        if (config.getBoolean("workstations", true)) {
            workstationLabels = new WorkstationLabels();
            Bukkit.getScheduler().runTaskTimer(this, () -> workstationLabels.refresh(), 2L, 2L);
        }
        if (config.getBoolean("world-displays", true)) {
            activityLabels = new ActivityLabels(this);
            var measurements = config.getBoolean("block-measurements", true)
                    ? new BlockMeasurements(activityLabels, config.getBoolean("measurement-sharing", true)) : null;
            if (config.getBoolean("spyglass-pins", true)) {
                spyglassPins = new SpyglassPins(PacketHolograms.INSTANCE, config.getBoolean("pin-sharing", true), measurements);
                Bukkit.getPluginManager().registerEvents(spyglassPins, this);
                Bukkit.getScheduler().runTaskTimer(this, spyglassPins::refresh, SpyglassPins.PERIOD, SpyglassPins.PERIOD);
            }
            boolean animals = config.getBoolean("animal-inspection", true);
            boolean traders = config.getBoolean("trader-inspection", true);
            var inspections = new ArrayList<SneakInspections.Tool>();
            if (presentationsEnabled()) inspections.add(hoverLabels.presentations);
            if (droppedItemLabels != null) {
                inspections.add(droppedItemLabels);
                if (storage) Bukkit.getPluginManager().registerEvents(new PickupGoals(this), this);
            }
            if (spyglassPins != null) inspections.add(spyglassPins);
            if (animals || traders) {
                mobLabels = new MobLabels(PacketHolograms.INSTANCE, animals, traders);
                inspections.add(mobLabels);
                Bukkit.getPluginManager().registerEvents(mobLabels, this);
                Bukkit.getScheduler().runTaskTimer(this, mobLabels::refresh, 2L, 2L);
            }
            tileDisplayLabels = new TileDisplayLabels();
            Bukkit.getPluginManager().registerEvents(tileDisplayLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, tileDisplayLabels::refresh, 10L, 10L);
            boolean signals = config.getBoolean("redstone-labels", true);
            boolean meals = config.getBoolean("food-readings", true);
            if (meals) inspections.add(new FoodReading(activityLabels));
            if (config.getBoolean("fishing-hints", true)) {
                inspections.add(new FishingSpot(config.getBoolean("fishing-clock", true)));
            }
            if (placedItems != null || meals || config.getBoolean("bookshelf-index", false)) {
                inspections.add(new DisplayInspection(placedItems, activityLabels, config));
            }
            if (storage) inspections.add(new CarriedStorage(activityLabels));
            boolean copies = config.getBoolean("template-copies", true);
            boolean anvils = config.getBoolean("anvil-estimates", true);
            boolean notes = config.getBoolean("crafting-notes", true);
            if (notes) {
                Bukkit.getPluginManager().registerEvents(new CraftingNotes(activityLabels, copies, anvils), this);
            }
            boolean farms = config.getBoolean("farm-inspection", true);
            if (animals || farms) inspections.add(new HarvestInspection(animals, farms));
            if (farms) {
                var farm = new FarmInspection(activityLabels);
                Bukkit.getPluginManager().registerEvents(farm, this);
                inspections.add(farm);
            }
            if (measurements != null) inspections.add(measurements);
            if (config.getBoolean("compass-readings", true)) {
                inspections.add(new CompassReading(activityLabels, spyglassPins));
                inspections.add(new WaypointBook(activityLabels, spyglassPins));
            }
            if (config.getBoolean("moon-calendar", true)) inspections.add(new MoonCalendar(activityLabels));
            if (config.getBoolean("weather-clock", true)) inspections.add(new WeatherClock(activityLabels));
            if (furnaceLabels != null) inspections.add(new FuelReading(activityLabels));
            if (brewingStandLabels != null) inspections.add(new BrewingPlan(activityLabels, notes));
            if (config.getBoolean("firework-readings", true)) inspections.add(new FireworkReading(activityLabels));
            if (config.getBoolean("hand-games", true)) inspections.add(activityLabels.reactions);
            if (config.getBoolean("projectile-readings", true)) {
                inspections.add(new ProjectileReading());
                inspections.add(activityLabels.targetScores);
                inspections.add(new ArrowCrafting(activityLabels));
                Bukkit.getPluginManager().registerEvents(activityLabels.targetScores, this);
            }
            if (config.getBoolean("map-planning", true)) inspections.add(new MapPlanning(activityLabels));
            if (config.getBoolean("beacon-planning", true)) inspections.add(new BeaconPlanning(activityLabels));
            if (config.getBoolean("conduit-planning", true)) inspections.add(new ConduitPlanning(activityLabels));
            if (config.getBoolean("portal-estimates", true)) {
                inspections.add(new PortalEstimates(activityLabels));
            }
            if (config.getBoolean("light-readings", true)) {
                inspections.add(new LightReading(activityLabels));
            }
            if (config.getBoolean("golem-sorting", true)) {
                var sorting = new GolemSorting();
                inspections.add(sorting);
                Bukkit.getPluginManager().registerEvents(sorting, this);
            }
            if (config.getBoolean("wax-inspection", true)) {
                inspections.add(new WaxInspection(activityLabels));
            }
            boolean pots = config.getBoolean("pot-recipes", true);
            boolean banners = config.getBoolean("banner-patterns", true);
            boolean armor = config.getBoolean("armor-designs", true);
            boolean archaeology = config.getBoolean("archaeology-hints", true);
            if (armor) inspections.add(new ArmorDye(activityLabels, placedItems, storage));
            if (copies) inspections.add(new TemplateCopies(activityLabels, placedItems));
            if (pots || banners || armor || archaeology || animals) {
                inspections.add(new BrushInspection(activityLabels, pots, banners, armor, archaeology, animals));
            }
            if (config.getBoolean("enchanting-rooms", true)) inspections.add(new EnchantingRoom(activityLabels));
            if (config.getBoolean("mending-estimates", true)) inspections.add(new MendingReading(activityLabels));
            boolean grindstones = config.getBoolean("grindstone-estimates", true);
            if (anvils || grindstones || animals || notes) {
                inspections.add(new RepairEstimates(activityLabels, anvils, grindstones, animals, notes));
            }
            if (signals) {
                var redstone = new RedstoneLabels(this, activityLabels);
                Bukkit.getPluginManager().registerEvents(redstone, this);
                Bukkit.getPluginManager().registerEvents(new ContainerSignal(), this);
                inspections.add(redstone);
            }
            if (!inspections.isEmpty()) {
                Bukkit.getPluginManager().registerEvents(new SneakInspections(List.copyOf(inspections)), this);
            }
            Bukkit.getPluginManager().registerEvents(new ProcessingTimers(this, activityLabels,
                    furnaceLabels != null, brewingStandLabels != null), this);
            if (config.getBoolean("harvest-hints", true)) {
                Bukkit.getPluginManager().registerEvents(new HarvestHints(activityLabels), this);
            }
            if (config.getBoolean("anchor-charge-hints", true)) {
                Bukkit.getPluginManager().registerEvents(new AnchorCharges(this, activityLabels), this);
            }
            if (config.getBoolean("pot-fill-hints", true)) {
                Bukkit.getPluginManager().registerEvents(new PotDeposits(this, activityLabels), this);
            }
            Bukkit.getPluginManager().registerEvents(activityLabels, this);
            Bukkit.getScheduler().runTaskTimer(this, activityLabels::refresh, 2L, 2L);
        }
        if (tracksBlockEntities()) {
            Bukkit.getWorlds().forEach(world -> {
                for (Chunk chunk : world.getLoadedChunks()) scan(chunk);
            });
        }
    }

    @Override
    public void onDisable() {
        disableModule(activityLabels, ActivityLabels::disable);
        disableModule(tileDisplayLabels, TileDisplayLabels::disable);
        disableModule(mobLabels, MobLabels::disable);
        disableModule(spyglassPins, SpyglassPins::disable);
        disableModule(workstationLabels, WorkstationLabels::disable);
        disableModule(brewingStandLabels, BrewingStandLabels::disable);
        disableModule(furnaceLabels, FurnaceLabels::disable);
        disableModule(droppedItemLabels, DroppedItemLabels::disable);
        disableModule(hoverLabels, HoverLabels::disable);
        disableModule(placedItems, PlacedItems::disable);
        disableModule(shelves, ShelfUpdates::disable);
        HologramGroup.clear();

        // Paper can enable this instance again with a different set of modules.
        activityLabels = null;
        tileDisplayLabels = null;
        mobLabels = null;
        spyglassPins = null;
        workstationLabels = null;
        brewingStandLabels = null;
        furnaceLabels = null;
        droppedItemLabels = null;
        hoverLabels = null;
        placedItems = null;
        shelves = null;
    }

    private <T> void disableModule(T module, Consumer<T> cleanup) {
        if (module == null) return;
        try {
            cleanup.accept(module);
        } catch (RuntimeException failure) {
            // A failed packet send must not leave unrelated models or previews in the world.
            getLogger().log(Level.SEVERE, "Cannot disable " + module.getClass().getSimpleName(), failure);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        HologramGroup.restore(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        forgetDisplays(event.getPlayer());
        HologramGroup.forget(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        forgetDisplays(event.getPlayer());
    }

    // The client discards its entities even if this UUID is back before the next refresh.
    private void forgetDisplays(Player player) {
        var id = player.getUniqueId();
        if (placedItems != null) placedItems.forgetViewer(id);
        if (shelves != null) shelves.forgetViewer(id);
        if (droppedItemLabels != null) droppedItemLabels.forgetViewer(id);
        if (furnaceLabels != null) furnaceLabels.forgetViewer(id);
        if (brewingStandLabels != null) brewingStandLabels.forgetViewer(id);
        if (workstationLabels != null) workstationLabels.forgetViewer(id);
        if (tileDisplayLabels != null) tileDisplayLabels.forgetViewer(id);
        if (activityLabels != null) activityLabels.forgetViewer(id);
        if (spyglassPins != null) spyglassPins.forgetViewer(id);
    }

    private boolean presentationsEnabled() {
        return hoverLabels != null && getConfig().getBoolean("item-presentations", true);
    }

    private boolean storageEnabled() {
        return activityLabels != null && getConfig().getBoolean("carried-storage", true);
    }

    ShelfSearch requestedSupply(Player viewer) {
        var request = presentationsEnabled() ? hoverLabels.presentations.request(viewer) : null;
        return request == null ? null : request.search();
    }

    PlacedStack aimedDisplay(Player viewer) {
        if (placedItems == null) return null;
        var eye = viewer.getEyeLocation();
        if (!placedItems.hasNearbyHitboxes(eye, 6)) return null;
        var hit = Sightline.trace(viewer, eye, 6, Interaction.class);
        return hit != null && hit.getHitEntity() instanceof Interaction box ? placedItems.displayAt(box) : null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("lumiview")) return false;
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can manage personal holograms.", NamedTextColor.RED));
            return true;
        }
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (args.length == 0 || action.equals("help")) {
            if (args.length > 2 && args[1].equalsIgnoreCase("item")) {
                player.sendMessage(PlayerGuide.item(label, args, getConfig()));
            } else if (args.length > 2 && args[1].equalsIgnoreCase("find")) {
                String query = String.join(" ", List.of(args).subList(2, args.length));
                player.sendMessage(PlayerGuide.find(label, query, getConfig()));
            } else if (args.length == 2 || args.length == 3) {
                String selection = args.length == 3 ? args[2] : "1";
                player.sendMessage(PlayerGuide.page(label, args[1], selection, getConfig(), player, placedItems));
            } else {
                player.sendMessage(PlayerGuide.menu(label));
            }
            return true;
        }
        if (action.equals("privacy")) {
            HologramGroup.privacy(player, label, args);
            return true;
        }
        if (action.equals("play")) {
            if (activityLabels == null || !getConfig().getBoolean("hand-games", true)) {
                player.sendMessage(Component.text("Rock, paper, shears is disabled on this server.", NamedTextColor.GRAY));
            } else {
                activityLabels.handGame.command(player, label, args);
            }
            return true;
        }
        if (action.equals("measure")) {
            String option = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
            boolean guest = option.equals("view");
            boolean host = option.equals("group");
            boolean compare = option.equals("compare");
            boolean request = option.equals("request");
            boolean shared = guest || option.equals("share") || option.equals("stop") || host || compare || request;
            String mode = args.length == 3 ? args[2].toLowerCase(Locale.ROOT) : option;
            boolean time = option.equals("time");
            boolean edit = option.equals("checkpoint") || option.equals("move")
                    || option.equals("rotate") || option.equals("mirror") || option.equals("reverse");
            boolean lap = mode.equals("lap");
            if (args.length > 3 || args.length == 3 && !MEASURE_MODES.getOrDefault(option, List.of()).contains(mode)
                    || args.length == 2 && !MEASURE_OPTIONS.contains(option)) {
                player.sendMessage(Component.text("/" + label + " measure [" + String.join("|", MEASURE_OPTIONS) + "]",
                        NamedTextColor.GRAY).appendNewline()
                        .append(Component.text("/" + label + " measure view [" + String.join("|", MEASURE_MODES.get("view")) + "]"))
                        .appendNewline().append(Component.text("/" + label + " measure group [lap]"))
                        .appendNewline().append(Component.text("/" + label + " measure time [stop]"))
                        .appendNewline().append(Component.text("/" + label + " measure compare [stop]"))
                        .appendNewline().append(Component.text("/" + label + " measure checkpoint [undo|clear]"))
                        .appendNewline().append(Component.text("/" + label + " measure rotate [right|left|half]"))
                        .appendNewline().append(Component.text("/" + label + " measure mirror [x|z]")));
            } else if (activityLabels == null || !getConfig().getBoolean("block-measurements", true)) {
                player.sendMessage(Component.text("Block measurements are disabled on this server.", NamedTextColor.GRAY));
            } else if (option.isEmpty()) {
                player.sendMessage(activityLabels.recallMeasurement(player, label));
            } else if (option.equals("clear")) {
                activityLabels.clearMeasurement(player);
                player.sendMessage(Component.text("Measurement cleared.", NamedTextColor.GRAY));
            } else if (edit) {
                player.sendMessage(activityLabels.editMeasurement(player, label, mode));
            } else if (time && mode.equals("stop")) {
                player.sendMessage(activityLabels.stopTrial(player));
            } else if (shared && !getConfig().getBoolean("measurement-sharing", true)) {
                player.sendMessage(Component.text("Measurement sharing is disabled on this server.", NamedTextColor.GRAY));
            } else if (request) {
                if (presentationsEnabled()) hoverLabels.presentations.requestPlan(player, label, activityLabels);
                else player.sendMessage(Component.text("Item presentations are disabled on this server.", NamedTextColor.GRAY));
            } else if (compare) {
                activityLabels.comparisons.command(player, label, mode.equals("stop"));
            } else if (mode.equals("time")) {
                player.sendMessage(activityLabels.timeMeasurement(player, label, guest ? TimeTrial.Mode.GUEST : TimeTrial.Mode.SOLO));
            } else if (host || mode.equals("group")) {
                player.sendMessage(activityLabels.timeMeasurement(player, label, guest ? TimeTrial.Mode.JOIN : TimeTrial.Mode.HOST, lap));
            } else if (lap) {
                player.sendMessage(activityLabels.timeMeasurement(player, label, guest ? TimeTrial.Mode.GUEST : TimeTrial.Mode.SOLO, true));
            } else if (mode.equals("list") || mode.equals("packed")) {
                boolean packed = mode.equals("packed");
                player.sendMessage(packed && !storageEnabled()
                        ? Component.text("Carried storage checks are disabled on this server.", NamedTextColor.GRAY)
                        : activityLabels.measurementSupplies(player, label, guest, new RequestPlan(packed, presentationsEnabled())));
            } else if (guest) {
                var text = activityLabels.viewMeasurement(player, label);
                player.sendMessage(text != null ? text : Component.text(
                        "Aim at a player within five blocks who is sharing a measurement.", NamedTextColor.GRAY));
            } else {
                player.sendMessage(activityLabels.shareMeasurement(player, label, option.equals("share")));
            }
            return true;
        }
        if (action.equals("locate")) {
            boolean room = args.length == 2 && args[1].equalsIgnoreCase("room");
            if (room || args.length >= 2 && args[1].equalsIgnoreCase("packed")) {
                if (!storageEnabled()) {
                    player.sendMessage(Component.text("Carried storage checks are disabled on this server.", NamedTextColor.GRAY));
                } else if (room) {
                    player.sendMessage(PackedLocator.room(player));
                } else {
                    String words = args.length == 2 ? null : String.join(" ", List.of(args).subList(2, args.length));
                    player.sendMessage(PackedLocator.locate(player, label, words,
                            presentationsEnabled() ? hoverLabels.presentations : null));
                }
                return true;
            }
            boolean find = args.length > 2 && args[1].equalsIgnoreCase("find");
            boolean missing = args.length == 2 && args[1].equalsIgnoreCase("missing");
            boolean request = args.length == 2 && args[1].equalsIgnoreCase("request");
            boolean packed = args.length == 4 && args[3].equalsIgnoreCase("packed");
            int row = args.length == 3 || packed ? LIST_ROWS.indexOf(args[2]) + 1 : 0;
            boolean list = (args.length == 2 || row > 0) && args[1].equalsIgnoreCase("list");
            if (args.length != 1 && !missing && !find && !request && !list) {
                player.sendMessage(Component.text("/" + label + " locate [missing|request|room]", NamedTextColor.GRAY)
                        .appendNewline().append(Component.text("/" + label + " locate list [1-12 [packed]]"))
                        .appendNewline().append(Component.text("/" + label + " locate find <words...>"))
                        .appendNewline().append(Component.text("/" + label + " locate packed [words...]")));
            } else if (shelves == null || !shelves.finderEnabled()) {
                player.sendMessage(Component.text("The shelf finder is disabled on this server.", NamedTextColor.GRAY));
            } else if (list) {
                player.sendMessage(shelves.locateList(player, label, row, packed, storageEnabled()));
            } else if (find) {
                player.sendMessage(shelves.find(player, String.join(" ", List.of(args).subList(2, args.length))));
            } else if (request && !presentationsEnabled()) {
                player.sendMessage(Component.text("Item presentations are disabled on this server.", NamedTextColor.GRAY));
            } else if (request) {
                player.sendMessage(shelves.locateRequest(player));
            } else {
                player.sendMessage(shelves.locate(player, missing));
            }
            return true;
        }
        if (action.equals("present")) {
            if (!presentationsEnabled()) {
                player.sendMessage(Component.text("Item presentations are disabled on this server.", NamedTextColor.GRAY));
            } else if (args.length >= 2 && (args[1].equalsIgnoreCase("list") || args[1].equalsIgnoreCase("check"))
                    && (args.length == 2 || args.length == 3 && args[2].equalsIgnoreCase("packed"))) {
                boolean packed = args.length == 3;
                if (packed && !storageEnabled()) {
                    player.sendMessage(Component.text("Carried storage checks are disabled on this server.", NamedTextColor.GRAY));
                } else if (args[1].equalsIgnoreCase("list")) {
                    player.sendMessage(RequestPlan.read(player, label, packed));
                } else if (activityLabels == null) {
                    player.sendMessage(Component.text("Supply notes are disabled on this server.", NamedTextColor.GRAY));
                } else {
                    player.sendMessage(hoverLabels.presentations.check(player, label, packed));
                }
            } else {
                hoverLabels.presentations.command(player, label, args,
                        getConfig().getBoolean("block-measurements", true) ? activityLabels : null, activityLabels != null, storageEnabled());
            }
            return true;
        }
        if (action.equals("pin")) {
            if (spyglassPins == null) {
                player.sendMessage(Component.text("Spyglass markers are disabled on this server.", NamedTextColor.GRAY));
            } else {
                spyglassPins.command(player, label, args);
            }
            return true;
        }
        HologramGroup group = switch (args.length) {
            case 1 -> HologramGroup.GLOBAL;
            case 2 -> HologramGroup.parse(args[1]);
            default -> null;
        };
        if (group == null || !ACTIONS.contains(action)) {
            player.sendMessage(Component.text("Use /" + label + " help for controls and settings.", NamedTextColor.GRAY));
        } else if (group.apply(player, action, label)) {
            // A player can show the group again before its next scheduled refresh.
            if ((group == HologramGroup.GLOBAL || group == HologramGroup.HOVER) && hoverLabels != null) {
                hoverLabels.presentations.forget(player);
            }
            if (group == HologramGroup.GLOBAL || group == HologramGroup.ACTIVITY) {
                if (spyglassPins != null) spyglassPins.clear(player);
                if (activityLabels != null) activityLabels.clear(player);
                if (mobLabels != null) mobLabels.clear(player);
            } else if (group == HologramGroup.ANIMATIONS && activityLabels != null) {
                activityLabels.clearAnimations(player);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("lumiview")) return List.of();
        List<String> options;
        if (args.length == 1) options = ACTIONS;
        else if (args.length == 2 && ACTIONS.contains(args[0].toLowerCase(Locale.ROOT))) {
            options = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "help" -> PlayerGuide.TOPICS;
                case "present" -> List.of("status", "stop", "private", "offer", "compare", "16", "64", "list", "check", "fill", "shell", "border", "frame");
                case "pin" -> SpyglassPins.OPTIONS;
                case "locate" -> List.of("missing", "find", "request", "packed", "room", "list");
                case "privacy" -> HologramGroup.PRIVACY_OPTIONS;
                case "measure" -> MEASURE_OPTIONS;
                case "play" -> HandGame.OPTIONS;
                default -> HologramGroup.OPTIONS;
            };
        } else if (args.length == 3 && args[0].equalsIgnoreCase("locate") && args[1].equalsIgnoreCase("list")) {
            options = LIST_ROWS;
        } else if (args.length == 4 && args[0].equalsIgnoreCase("locate") && args[1].equalsIgnoreCase("list")
                && LIST_ROWS.contains(args[2])) {
            options = List.of("packed");
        } else if (args.length == 3 && args[0].equalsIgnoreCase("play") && args[1].equalsIgnoreCase("match")) {
            options = HandGame.MATCH_OPTIONS;
        } else if (args.length == 3 && args[0].equalsIgnoreCase("measure")) {
            options = MEASURE_MODES.getOrDefault(args[1].toLowerCase(Locale.ROOT), List.of());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("present")
                && (args[1].equalsIgnoreCase("list") || args[1].equalsIgnoreCase("check"))) {
            options = List.of("packed");
        } else if (args.length == 3 && args[0].equalsIgnoreCase("present") && args[1].equalsIgnoreCase("private")) {
            options = List.of("16", "64", "list", "missing", "fill", "shell", "border", "frame");
        } else if (args.length == 4 && args[0].equalsIgnoreCase("present") && args[1].equalsIgnoreCase("private")
                && args[2].equalsIgnoreCase("missing")) {
            options = List.of("packed");
        } else if (args.length >= 3 && args[0].equalsIgnoreCase("present")) {
            return ItemPresentations.itemOptions(args);
        } else if (args.length >= 3 && args[0].equalsIgnoreCase("help") && args[1].equalsIgnoreCase("find")) {
            return PlayerGuide.findOptions(alias, args, getConfig());
        } else if (args.length >= 3 && args[0].equalsIgnoreCase("help") && args[1].equalsIgnoreCase("item")) {
            return PlayerGuide.itemOptions(args);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("help")) {
            options = PlayerGuide.pageOptions(alias, args[1], getConfig());
        } else return List.of();
        String prefix = args[args.length - 1];
        return options.stream()
                .filter(option -> option.regionMatches(true, 0, prefix, 0, prefix.length())).toList();
    }

    private boolean tracksBlockEntities() {
        return shelves != null || furnaceLabels != null || brewingStandLabels != null || tileDisplayLabels != null;
    }

    private void scan(Chunk chunk) {
        if (!tracksBlockEntities()) return;
        // Discovery only needs types and locations. Refresh reads current state later.
        for (BlockState state : chunk.getTileEntities(false)) track(state);
    }

    private void track(BlockState state) {
        if (shelves != null && state instanceof Shelf) shelves.track(state.getLocation());
        else if (furnaceLabels != null && state instanceof Furnace) furnaceLabels.track(state.getLocation());
        else if (brewingStandLabels != null && state instanceof BrewingStand) brewingStandLabels.track(state.getLocation());
        else if (tileDisplayLabels != null && TileDisplayLabels.isSupported(state)) tileDisplayLabels.track(state.getLocation());
    }

    @EventHandler
    public void onLoad(ChunkLoadEvent event) { scan(event.getChunk()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUnload(ChunkUnloadEvent event) {
        if (shelves != null) shelves.unload(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldUnload(WorldUnloadEvent event) {
        if (shelves != null) shelves.unload(event.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (tracksBlockEntities()) track(event.getBlockPlaced().getState(false));
    }

    static Container containerBehind(Shelf shelf) {
        if (!(shelf.getBlockData() instanceof org.bukkit.block.data.type.Shelf data)) return null;
        Block behind = shelf.getBlock().getRelative(data.getFacing().getOppositeFace());
        // Do not load adjacent chunks just to show a preview.
        if (!behind.getWorld().isChunkLoaded(behind.getX() >> 4, behind.getZ() >> 4)) return null;
        if (!(behind.getState(false) instanceof Container container) || container instanceof Shelf) return null;
        // Chests retain their front-facing rule; other containers can have a shelf on any side.
        if (container instanceof Chest chest
                && (!(chest.getBlockData() instanceof org.bukkit.block.data.type.Chest chestData)
                || chestData.getFacing() != data.getFacing())) return null;
        return container;
    }

    private boolean empty(Shelf shelf) { return shelf.getInventory().isEmpty(); }

    static Container previewContainer(Shelf shelf) {
        Container container = containerBehind(shelf);
        return container != null && safeToPreview(container) ? container : null;
    }

    List<ItemStack> shelfPreview(Shelf shelf) {
        if (!empty(shelf)) return List.of();
        PreviewSource source = previewSource(shelf);
        if (source == null) return List.of();
        if (source.page() == 0) return PreviewItems.select(source.contents(), source.offset());
        return PreviewItems.page(source.contents(), source.page(), source.width(), source.offset());
    }

    PreviewItems.Stock shelfStock(Player viewer, Shelf shelf, int slot) {
        if (slot < 0 || slot >= 3) return null;
        if (!empty(shelf)) {
            ItemStack item = shelf.getInventory().getItem(slot);
            return item == null || item.isEmpty() ? null : new PreviewItems.Stock(item, 0);
        }
        if (shelves == null) return null;
        ItemStack shown = shelves.shown(viewer, shelf, slot);
        if (shown == null) return null;
        // The image is cached. A newly locked or unlinked container must still go quiet at once.
        Container container = previewContainer(shelf);
        if (container == null) return null;
        return new PreviewItems.Stock(shown, shelfStockCounts ? PreviewItems.total(container.getInventory(), shown) : 0);
    }

    private record PreviewSource(Inventory contents, long page, int width, int offset) {}

    private PreviewSource previewSource(Shelf shelf) {
        if (shelves == null) return null;
        Container container = previewContainer(shelf);
        if (container == null) return null;
        Inventory inventory = container.getInventory();
        long page = shelves.page();
        PreviewSource single = new PreviewSource(inventory, page, 3, 0);
        if (!(container instanceof Chest chest) || !(inventory.getHolder(false) instanceof DoubleChest pair)
                || !(pair.getLeftSide(false) instanceof Chest left)) return single;
        boolean first = chest.getLocation().equals(left.getLocation());
        // On page zero the first shelf always starts at the beginning, even without a partner.
        if (first && page == 0) return single;
        var other = first ? pair.getRightSide(false) : left;
        if (!(other instanceof Chest partner)
                || !(partner.getBlockData() instanceof org.bukkit.block.data.type.Chest data)) return single;
        Block partnerBlock = partner.getBlock().getRelative(data.getFacing());
        if (!partnerBlock.getWorld().isChunkLoaded(partnerBlock.getX() >> 4, partnerBlock.getZ() >> 4)
                || !(partnerBlock.getState(false) instanceof Shelf partnerShelf)
                || !empty(partnerShelf)) return single;
        Container partnerBehind = containerBehind(partnerShelf);
        return partnerBehind != null && partnerBehind.getLocation().equals(partner.getLocation())
                ? new PreviewSource(inventory, page, 6, first ? 0 : 3) : single;
    }

    static boolean safeToPreview(Container container) {
        if (!InventoryVisibility.canDisplay(container)) return false;
        if (!(container instanceof Chest chest)) return true;
        if (!(chest.getBlockData() instanceof org.bukkit.block.data.type.Chest data)) return false;
        if (data.getType() == Type.SINGLE) return true;
        DoubleChest pair = loadedPair(chest, data);
        return pair != null && pair.getLeftSide(false) instanceof Chest left && pair.getRightSide(false) instanceof Chest right
                && InventoryVisibility.canDisplay(left) && InventoryVisibility.canDisplay(right);
    }

    private static DoubleChest loadedPair(Chest chest, org.bukkit.block.data.type.Chest data) {
        // Left and right are relative to the chest. A left half connects clockwise from its facing.
        int side = data.getType() == Type.LEFT ? 1 : -1;
        int x = chest.getX() - side * data.getFacing().getModZ();
        int z = chest.getZ() + side * data.getFacing().getModX();
        if (!chest.getWorld().isChunkLoaded(x >> 4, z >> 4)) return null;
        return chest.getInventory().getHolder(false) instanceof DoubleChest pair ? pair : null;
    }

    static boolean blocked(Container container) {
        if (!(container instanceof Chest chest)) {
            if (container instanceof org.bukkit.block.ShulkerBox box
                    && box.getBlockData() instanceof org.bukkit.block.data.Directional data) {
                Block base = box.getBlock();
                Block front = base.getRelative(data.getFacing());
                var world = front.getWorld();
                if (!world.isChunkLoaded(front.getX() >> 4, front.getZ() >> 4)) return true;
                // Vanilla tests the half-block swept by the lid, inset to exclude touching faces.
                var lid = BoundingBox.of(front).expand(data.getFacing(), -.5).expand(-1e-6);
                // An opening or closing box already occupies its own sweep.
                return !base.getBoundingBox().overlaps(lid) && world.hasCollisionsIn(lid);
            }
            return false;
        }
        if (!(chest.getBlockData() instanceof org.bukkit.block.data.type.Chest data)) return true;
        if (data.getType() == Type.SINGLE) return chest.isBlocked();
        DoubleChest pair = loadedPair(chest, data);
        return pair == null || !(pair.getLeftSide(false) instanceof Chest left) || !(pair.getRightSide(false) instanceof Chest right)
                || left.isBlocked() || right.isBlocked();
    }

    boolean isContainerCheck(PlayerInteractEvent event) {
        return event == containerCheck;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (shelves == null || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null
                || !ShelfUpdates.isShelf(event.getClickedBlock().getType())
                || !(event.getClickedBlock().getState(false) instanceof Shelf shelf)) return;
        Container container = containerBehind(shelf);
        if (container == null || !empty(shelf)) return;
        // A denied or redirected click can make the server resend the real block entity.
        shelves.invalidate(event.getClickedBlock());
        if (placedItems != null && placedItems.handlesPlacement(event)) return;
        boolean denied = event.useInteractedBlock() == Event.Result.DENY;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        if (denied || event.getHand() != EquipmentSlot.HAND) return;

        // Give protection plugins the linked container interaction to authorize before opening.
        Player player = event.getPlayer();
        double x = player.getX(), y = player.getY(), z = player.getZ();
        PlayerInteractEvent containerEvent = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                event.getItem(), container.getBlock(), event.getBlockFace(), EquipmentSlot.HAND);
        // Preserve the real item and face for protection plugins. Our own placement listener
        // must ignore this exact event, even when a listener opens another shelf recursively.
        PlayerInteractEvent previous = containerCheck;
        containerCheck = containerEvent;
        try {
            Bukkit.getPluginManager().callEvent(containerEvent);
        } finally {
            containerCheck = previous;
        }
        if (containerEvent.useInteractedBlock() == Event.Result.DENY) return;

        // A listener can move the player within this world or change either block.
        Block clicked = event.getClickedBlock();
        if (!player.isOnline() || player.isDead() || !clicked.getWorld().equals(player.getWorld())
                || player.getX() != x || player.getY() != y || player.getZ() != z
                || !clicked.getWorld().isChunkLoaded(clicked.getX() >> 4, clicked.getZ() >> 4)
                || !(clicked.getState(false) instanceof Shelf currentShelf) || !empty(currentShelf)) return;
        Container current = containerBehind(currentShelf);
        if (current == null || container.getType() != current.getType()
                || !container.getBlock().equals(current.getBlock())
                || !safeToPreview(current) || blocked(current)) return;
        player.openInventory(current.getInventory());
    }
}
