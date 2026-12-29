package io.github.saboooor.lumiview;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.BundleContents;
import io.papermc.paper.datacomponent.item.ChargedProjectiles;
import io.papermc.paper.datacomponent.item.Fireworks;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import io.papermc.paper.datacomponent.item.LodestoneTracker;
import io.papermc.paper.datacomponent.item.PotionContents;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.datacomponent.item.WritableBookContent;
import io.papermc.paper.datacomponent.item.WrittenBookContent;
import io.papermc.paper.inventory.tooltip.TooltipContext;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.tags.BannerPatternTagKeys;
import io.papermc.paper.registry.keys.tags.InstrumentTagKeys;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.banner.Pattern;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.TropicalFish;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;

/** Access Paper item components without copying unrelated item metadata. */
final class ItemComponents {
    private ItemComponents() {}

    private static final List<Material> PATTERN_ITEMS = Arrays.stream(Material.values())
            .filter(type -> type.name().endsWith("_BANNER_PATTERN")).toList();

    // Several private components have no typed Paper accessor.
    static final List<String> PRIVATE_KEYS = List.of(
            "written_book_content", "writable_book_content", "container", "bundle_contents", "container_loot",
            "lodestone_tracker", "map_decorations", "lock", "custom_data", "entity_data", "bucket_entity_data",
            "block_entity_data", "bees", "sulfur_cube_content", "use_remainder", "charged_projectiles");

    private static final class Model {
        static final List<DataComponentType> PRIVATE = PRIVATE_KEYS.stream().map(NamespacedKey::minecraft)
                .map(Registry.DATA_COMPONENT_TYPE::getOrThrow).toList();
        // Paper exposes the lock component through its registry without a typed accessor.
        static final DataComponentType LOCK = Registry.DATA_COMPONENT_TYPE.getOrThrow(NamespacedKey.minecraft("lock"));
        static final DataComponentType BEES = Registry.DATA_COMPONENT_TYPE.getOrThrow(NamespacedKey.minecraft("bees"));
    }

    static List<ItemStack> packedContents(ItemStack item) {
        boolean bundle = CarriedStorage.bundle(item.getType());
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, bundle ? DataComponentTypes.BUNDLE_CONTENTS : DataComponentTypes.CONTAINER)) {
            return null;
        }
        if (item.hasData(DataComponentTypes.CONTAINER_LOOT) || item.hasData(Model.LOCK)) return null;
        if (bundle) {
            var contents = item.getData(DataComponentTypes.BUNDLE_CONTENTS);
            return contents == null ? null : contents.contents();
        }
        var contents = item.getData(DataComponentTypes.CONTAINER);
        return contents == null ? null : contents.contents();
    }

    static boolean specialBundleWeight(ItemStack item) {
        return item.hasData(DataComponentTypes.BUNDLE_CONTENTS) || item.isDataOverridden(Model.BEES);
    }

    static ItemStack fillBundle(ItemStack bundle, List<ItemStack> pieces) {
        var contents = packedContents(bundle);
        if (contents == null || !contents.isEmpty() || !canBundle(bundle, pieces)) return null;
        // One slot per piece keeps the arrangement in order, even with repeated samples.
        return withContents(bundle, pieces);
    }

    static ItemStack emptyBundle(ItemStack bundle, List<ItemStack> pieces) {
        return canBundle(bundle, pieces) ? withContents(bundle, List.of()) : null;
    }

    private static boolean canBundle(ItemStack bundle, List<ItemStack> pieces) {
        if (!CarriedStorage.bundle(bundle.getType()) || bundle.getAmount() != 1 || bundle.getMaxStackSize() != 1
                || !DisplaySupplies.fitsBundle(pieces)) return false;
        for (var piece : pieces) {
            if (piece.hasData(Model.BEES)
                    || piece.hasData(DataComponentTypes.BUNDLE_CONTENTS) || piece.hasData(DataComponentTypes.CONTAINER)
                    || piece.hasData(DataComponentTypes.CONTAINER_LOOT) || piece.hasData(Model.LOCK)) return false;
        }
        return true;
    }

    private static ItemStack withContents(ItemStack bundle, List<ItemStack> pieces) {
        var packed = bundle.clone();
        packed.setData(DataComponentTypes.BUNDLE_CONTENTS, BundleContents.bundleContents(pieces));
        return packed;
    }

    static List<DataComponentType> privateTypes(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (display == null) return Model.PRIVATE;
        boolean names = hidesName(display);
        boolean lore = hides(display, DataComponentTypes.LORE);
        if (!names && !lore) return Model.PRIVATE;

        // Hidden tooltip fields would still travel in the model packet.
        var fields = new ArrayList<>(Model.PRIVATE);
        if (names) {
            fields.add(DataComponentTypes.CUSTOM_NAME);
            fields.add(DataComponentTypes.ITEM_NAME);
        }
        if (lore) fields.add(DataComponentTypes.LORE);
        return fields;
    }

    // A signed title can supply the effective name even without a custom name.
    static boolean hidesName(ItemStack item) {
        return hidesName(item.getData(DataComponentTypes.TOOLTIP_DISPLAY));
    }

    static boolean hidesName(TooltipDisplay display) {
        return display != null && hides(display, DataComponentTypes.CUSTOM_NAME,
                DataComponentTypes.ITEM_NAME, DataComponentTypes.WRITTEN_BOOK_CONTENT, DataComponentTypes.WRITABLE_BOOK_CONTENT);
    }

    static boolean hides(TooltipDisplay display, DataComponentType... fields) {
        if (display == null) return false;
        if (display.hideTooltip()) return true;
        var hidden = display.hiddenComponents();
        for (var field : fields) if (hidden.contains(field)) return true;
        return false;
    }

    static Component customName(ItemStack item) { return item.getData(DataComponentTypes.CUSTOM_NAME); }

    record DyeMix(Color current, Color pigment) {}

    static DyeMix dyeMix(ItemStack armor, ItemStack dye) {
        var gearDisplay = armor.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(gearDisplay) || hides(gearDisplay, DataComponentTypes.DYED_COLOR)) return null;
        var pigment = dyePigment(dye);
        if (pigment == null) return null;
        var current = armor.getData(DataComponentTypes.DYED_COLOR);
        return new DyeMix(current == null ? null : current.color(), pigment);
    }

    static Color dyePigment(ItemStack dye) {
        var pigment = dyeColor(dye);
        return pigment == null ? null : pigment.getColor();
    }

    static DyeColor dyeColor(ItemStack dye) {
        var display = dye.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.DYE)) return null;
        return dye.getData(DataComponentTypes.DYE);
    }

    // AIR represents an empty pattern slot. A custom layer may have no matching pattern item at all.
    static Material loomSlot(Pattern layer) {
        var patterns = RegistryAccess.registryAccess().getRegistry(RegistryKey.BANNER_PATTERN);
        var name = patterns.getKey(layer.getPattern());
        if (name == null) return null;
        var key = RegistryKey.BANNER_PATTERN.typedKey(name);
        var free = BannerPatternTagKeys.NO_ITEM_REQUIRED;
        if (patterns.hasTag(free) && patterns.getTag(free).contains(key)) return Material.AIR;
        for (var type : PATTERN_ITEMS) {
            var options = type.getDefaultData(DataComponentTypes.PROVIDES_BANNER_PATTERNS);
            if (options != null && options.contains(key)) return type;
        }
        return null;
    }

    static ArmorStyle armorStyle(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display)) return null;
        var trim = hides(display, DataComponentTypes.TRIM) ? null : item.getData(DataComponentTypes.TRIM);
        var dye = hides(display, DataComponentTypes.DYED_COLOR) ? null : item.getData(DataComponentTypes.DYED_COLOR);
        if (trim == null && dye == null) return null;
        var armor = trim == null ? null : trim.armorTrim();
        return new ArmorStyle(armor == null ? null : armor.getPattern().description(),
                armor == null ? null : armor.getMaterial().description(), dye == null ? null : dye.color());
    }

    static boolean visibleBlock(ItemStack item) {
        return !item.isEmpty() && item.getType().isBlock() && !hidesName(item);
    }

    static boolean beaconBase(ItemStack item) {
        return visibleMaterial(item, Tag.BEACON_BASE_BLOCKS);
    }

    static boolean conduitFrame(ItemStack item) {
        return visibleMaterial(item, Tag.CONDUIT_EFFECT_BLOCK);
    }

    static boolean portalFrame(Material type) {
        return Tag.NETHER_PORTAL_FRAME != null && Tag.NETHER_PORTAL_FRAME.isTagged(type);
    }

    static boolean snapsHorn(Material type) {
        return Tag.SNAPS_GOAT_HORN != null && Tag.SNAPS_GOAT_HORN.isTagged(type);
    }

    static boolean rodBlock(Material type) {
        return Tag.LIGHTNING_RODS != null && Tag.LIGHTNING_RODS.isTagged(type);
    }

    static boolean copperChest(Material type) {
        return Tag.COPPER_CHESTS != null && Tag.COPPER_CHESTS.isTagged(type);
    }

    static boolean copperBlock(Material type) {
        return Tag.COPPER != null && Tag.COPPER.isTagged(type);
    }

    static boolean snifferSoil(Material type) {
        return Tag.SNIFFER_DIGGABLE_BLOCK != null && Tag.SNIFFER_DIGGABLE_BLOCK.isTagged(type);
    }

    static Boolean hatchGround(Material type, boolean turtle) {
        var tag = turtle ? Tag.SAND : Tag.SNIFFER_EGG_HATCH_BOOST;
        return tag == null ? null : tag.isTagged(type);
    }

    // Prefer the vanilla block. A data pack can replace the tag or leave no obtainable item.
    static Material portalSupply() {
        if (portalFrame(Material.OBSIDIAN)) return Material.OBSIDIAN;
        // Paper updates isTagged on reload but an old tag's getValues can retain its initial members.
        var tag = Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.minecraft("nether_portal_frame"), Material.class);
        if (tag == null) return null;
        return tag.getValues().stream().filter(Material::isItem)
                .filter(type -> !type.isAir()).min(Enum::compareTo).orElse(null);
    }

    static boolean piglinArmor(Material type) {
        return Tag.ITEMS_PIGLIN_SAFE_ARMOR != null && Tag.ITEMS_PIGLIN_SAFE_ARMOR.isTagged(type);
    }

    static boolean piglinLoved(Material type) {
        return Tag.ITEMS_PIGLIN_LOVED != null && Tag.ITEMS_PIGLIN_LOVED.isTagged(type);
    }

    static boolean frogFood(ItemStack item) {
        return visibleMaterial(item, Tag.ITEMS_FROG_FOOD);
    }

    static boolean excludedFromBoats(EntityType type) {
        var excluded = Tag.ENTITY_TYPES_CANNOT_BE_PUSHED_ONTO_BOATS;
        return excluded != null && excluded.isTagged(type);
    }

    static boolean permitsAgeLock(EntityType type) {
        var excluded = Tag.ENTITY_TYPES_CANNOT_BE_AGE_LOCKED;
        return excluded != null && !excluded.isTagged(type);
    }

    static boolean sulfurFood(ItemStack item) {
        return visibleMaterial(item, Tag.ITEMS_SULFUR_CUBE_FOOD);
    }

    // AIR means a visible cube without a block. A null result must suppress the entire comparison.
    static Material sulfurBlock(ItemStack bucket) {
        var display = bucket.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.SULFUR_CUBE_CONTENT)) return null;
        var content = bucket.getData(DataComponentTypes.SULFUR_CUBE_CONTENT);
        if (content == null) return Material.AIR;
        var block = content.absorbedItem();
        return hidesName(block) ? null : block.getType();
    }

    // Keep tag handles, not their members. Reloaded packs can change or combine groups.
    private static final class SulfurTags {
        static final List<Tag<Material>> TAGS = Arrays.asList(
                Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_BOUNCY, Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_EXPLOSIVE,
                Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_FAST_FLAT, Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_FAST_SLIDING,
                Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_HIGH_RESISTANCE, Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_HOT,
                Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_LIGHT, Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_REGULAR,
                Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_SLOW_BOUNCY, Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_SLOW_FLAT,
                Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_SLOW_SLIDING, Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_STICKY);
    }

    static List<Tag<Material>> sulfurTraits() {
        return SulfurTags.TAGS;
    }

    static boolean swallowable(Material type) {
        return Tag.ITEMS_SULFUR_CUBE_SWALLOWABLE != null && Tag.ITEMS_SULFUR_CUBE_SWALLOWABLE.isTagged(type);
    }

    static Enum<?> bucketVariant(ItemStack bucket) {
        var display = bucket.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display)) return null;
        return switch (bucket.getType()) {
            case AXOLOTL_BUCKET -> hides(display, DataComponentTypes.AXOLOTL_VARIANT)
                    ? null : bucket.getData(DataComponentTypes.AXOLOTL_VARIANT);
            case SALMON_BUCKET -> hides(display, DataComponentTypes.SALMON_SIZE)
                    ? null : bucket.getData(DataComponentTypes.SALMON_SIZE);
            default -> null;
        };
    }

    static Aquarium.Fish fishBucket(ItemStack bucket) {
        var display = bucket.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.TROPICAL_FISH_PATTERN,
                DataComponentTypes.TROPICAL_FISH_BASE_COLOR, DataComponentTypes.TROPICAL_FISH_PATTERN_COLOR)) return null;
        var pattern = bucket.getData(DataComponentTypes.TROPICAL_FISH_PATTERN);
        var body = bucket.getData(DataComponentTypes.TROPICAL_FISH_BASE_COLOR);
        var markings = bucket.getData(DataComponentTypes.TROPICAL_FISH_PATTERN_COLOR);
        return pattern == null || body == null || markings == null ? null : new Aquarium.Fish(pattern, body, markings);
    }

    // Let the server choose a localized species for common combinations and a pattern for others.
    static Component fishName(TropicalFish.Pattern pattern, DyeColor body, DyeColor markings) {
        var sample = ItemStack.of(Material.TROPICAL_FISH_BUCKET);
        sample.setData(DataComponentTypes.TROPICAL_FISH_PATTERN, pattern);
        sample.setData(DataComponentTypes.TROPICAL_FISH_BASE_COLOR, body);
        sample.setData(DataComponentTypes.TROPICAL_FISH_PATTERN_COLOR, markings);
        var lines = sample.computeTooltipLines(TooltipContext.create(), null);
        return lines.size() > 1 ? lines.get(1) : null;
    }

    static boolean lightningRod(ItemStack item) {
        return visibleMaterial(item, Tag.ITEMS_LIGHTNING_RODS);
    }

    private static boolean visibleMaterial(ItemStack item, Tag<Material> tag) {
        // Bukkit.getTag can return null when the server doesn't publish the tag.
        return tag != null && !item.isEmpty() && tag.isTagged(item.getType()) && !hidesName(item);
    }

    // Paper exposes these estimates by material. Check that the stack still uses the default component.
    private static final class Samples {
        static final DataComponentType COMPOST = Registry.DATA_COMPONENT_TYPE.getOrThrow(NamespacedKey.minecraft("compostable"));
        static final DataComponentType FUEL = Registry.DATA_COMPONENT_TYPE.getOrThrow(NamespacedKey.minecraft("cooking_fuel"));
    }

    static boolean compostSample(ItemStack item) {
        return !item.isEmpty() && defaultSample(item, Samples.COMPOST);
    }

    static boolean fuelSample(ItemStack item) {
        return !item.isEmpty() && defaultSample(item, Samples.FUEL);
    }

    static ArmorStats mountArmor(ItemStack item, EntityType mount) {
        if (item.isEmpty()) return null;
        var type = item.getType();
        var allowed = MountArmor.horse(type) ? Tag.ENTITY_TYPES_CAN_WEAR_HORSE_ARMOR
                : MountArmor.nautilus(type) ? Tag.ENTITY_TYPES_CAN_WEAR_NAUTILUS_ARMOR : null;
        if (allowed == null || !allowed.isTagged(mount) || !defaultSample(item, DataComponentTypes.EQUIPPABLE)) return null;
        return armorStats(item, EquipmentSlot.BODY);
    }

    static ArmorStats armorStats(ItemStack item, EquipmentSlot slot) {
        if (!defaultSample(item, DataComponentTypes.ATTRIBUTE_MODIFIERS)) return null;
        var stats = item.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (stats == null) return null;
        int armor = 0, toughness = 0, resistance = 0;
        for (var entry : stats.modifiers()) {
            var modifier = entry.modifier();
            if (modifier.getSlotGroup() != slot.getGroup()
                    || modifier.getOperation() != AttributeModifier.Operation.ADD_NUMBER) return null;
            double value = modifier.getAmount();
            if (entry.attribute() == Attribute.ARMOR) armor += (int) value;
            else if (entry.attribute() == Attribute.ARMOR_TOUGHNESS) toughness += (int) value;
            else if (entry.attribute() == Attribute.KNOCKBACK_RESISTANCE) resistance += (int) Math.round(100 * value);
        }
        if (armor > 0) return new ArmorStats(armor, toughness, resistance);
        return item.getType() == Material.ELYTRA ? ArmorStats.EMPTY : null;
    }

    static boolean permitsSaddle(EntityType type) {
        var allowed = Tag.ENTITY_TYPES_CAN_EQUIP_SADDLE;
        return allowed != null && allowed.isTagged(type);
    }

    static boolean saddle(ItemStack item) {
        return item.getType() == Material.SADDLE && defaultSample(item, DataComponentTypes.EQUIPPABLE);
    }

    static boolean harness(ItemStack item) {
        var tag = Tag.ITEMS_HARNESSES;
        return tag != null && tag.isTagged(item.getType()) && defaultSample(item, DataComponentTypes.EQUIPPABLE);
    }

    private static boolean defaultSample(ItemStack item, DataComponentType type) {
        if (!item.hasData(type) || item.isDataOverridden(type)) return false;
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return !hidesName(display) && !hides(display, type);
    }

    static int burnDuration(ItemStack sample) {
        var item = sample.getType().asItemType();
        if (item == null) return 0;
        try {
            return item.getBurnDuration();
        } catch (IllegalArgumentException | NoSuchElementException unavailable) {
            // Data packs can replace or remove the burn time provider.
            return 0;
        }
    }

    static Integer visibleMapId(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.MAP_ID, DataComponentTypes.MAP_DECORATIONS)) return null;
        var id = item.getData(DataComponentTypes.MAP_ID);
        if (id == null || id.id() < 0) return null;
        // A treasure or explorer map can give away a destination before the player reaches it.
        var targets = item.getData(DataComponentTypes.MAP_DECORATIONS);
        return targets == null || targets.decorations().isEmpty() ? id.id() : null;
    }

    static boolean hidesCompass(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return hidesName(display) || hides(display, DataComponentTypes.LODESTONE_TRACKER);
    }

    static LodestoneTracker lodestone(ItemStack item) { return item.getData(DataComponentTypes.LODESTONE_TRACKER); }

    record Wear(int damage, int maximum) {
        int remaining() { return maximum - damage; }
    }

    // Read the actual components. A custom name or a lore line can also use the item.durability translation.
    static Wear wear(ItemStack item) {
        return wear(item, WearUse.REPAIR);
    }

    static Wear gliderWear(ItemStack item) {
        if (!item.hasData(DataComponentTypes.GLIDER)) return null;
        var gear = item.getData(DataComponentTypes.EQUIPPABLE);
        if (gear == null || gear.slot() != EquipmentSlot.CHEST) return null;
        return wear(item, WearUse.GLIDE);
    }

    static boolean comparisonGear(ItemStack item) {
        return item.getAmount() == 1 && (item.getType() == Material.ENCHANTED_BOOK || item.hasData(DataComponentTypes.MAX_DAMAGE));
    }

    static EquipmentSlot wornSlot(ItemStack item) {
        if (!comparisonGear(item) || !defaultSample(item, DataComponentTypes.EQUIPPABLE)) return null;
        var gear = item.getData(DataComponentTypes.EQUIPPABLE);
        if (gear == null) return null;
        return switch (gear.slot()) {
            case HEAD, CHEST, LEGS, FEET -> gear.slot();
            default -> null;
        };
    }

    static Wear toolWear(ItemStack item) {
        return item.getAmount() == 1 ? wear(item, WearUse.TOOL) : null;
    }

    static boolean arrow(Material type) {
        return Tag.ITEMS_ARROWS != null && Tag.ITEMS_ARROWS.isTagged(type);
    }

    record Horn(Component name, boolean sameGroup) {}

    static Horn horn(ItemStack item, boolean screaming) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.INSTRUMENT)) return null;
        var instrument = item.getData(DataComponentTypes.INSTRUMENT);
        if (instrument == null) return null;
        var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.INSTRUMENT);
        var group = screaming ? InstrumentTagKeys.SCREAMING_GOAT_HORNS : InstrumentTagKeys.REGULAR_GOAT_HORNS;
        var key = registry.getKey(instrument);
        if (key == null || !registry.hasTag(group)) return null;
        boolean matches = registry.getTag(group).contains(RegistryKey.INSTRUMENT.typedKey(key));
        return new Horn(instrument.description(), matches);
    }

    static List<ItemStack> charged(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.CHARGED_PROJECTILES)) return null;
        var load = item.getData(DataComponentTypes.CHARGED_PROJECTILES);
        return load == null ? List.of() : load.projectiles();
    }

    // The client selects the loaded crossbow model by rocket presence. No projectile metadata is needed.
    static Material chargeIcon(List<ItemStack> projectiles) {
        if (projectiles == null || projectiles.isEmpty()) return null;
        for (var shot : projectiles) {
            if (shot.getType() == Material.FIREWORK_ROCKET) return Material.FIREWORK_ROCKET;
        }
        return Material.ARROW;
    }

    static void restoreCharge(ItemStack source, ItemStack model) {
        var icon = chargeIcon(charged(source));
        if (icon != null) model.setData(DataComponentTypes.CHARGED_PROJECTILES,
                ChargedProjectiles.chargedProjectiles(List.of(ItemStack.of(icon))));
    }

    static ProjectileReading.Trident trident(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (item.getAmount() != 1 || hidesName(display) || hides(display, DataComponentTypes.ENCHANTMENTS,
                DataComponentTypes.DAMAGE, DataComponentTypes.MAX_DAMAGE, DataComponentTypes.UNBREAKABLE,
                DataComponentTypes.USE_COOLDOWN)) return null;
        Integer remaining = null;
        if (!item.hasData(DataComponentTypes.UNBREAKABLE)) {
            Integer damage = item.getData(DataComponentTypes.DAMAGE);
            Integer maximum = item.getData(DataComponentTypes.MAX_DAMAGE);
            if (damage == null || damage < 0 || maximum == null || maximum < 1 || damage > maximum) return null;
            remaining = maximum - damage;
        }
        return new ProjectileReading.Trident(remaining, item.getEnchantmentLevel(Enchantment.RIPTIDE),
                item.getEnchantmentLevel(Enchantment.LOYALTY), item.getEnchantmentLevel(Enchantment.CHANNELING) > 0);
    }

    static Wear mendingWear(ItemStack item) {
        if (item.getAmount() != 1 || item.getType() == Material.ENCHANTED_BOOK) return null;
        var wear = wear(item);
        if (wear == null || hides(item.getData(DataComponentTypes.TOOLTIP_DISPLAY), DataComponentTypes.ENCHANTMENTS)
                || item.getEnchantmentLevel(Enchantment.MENDING) <= 0) return null;
        return wear;
    }

    private enum WearUse { REPAIR, GLIDE, TOOL }

    private static Wear wear(ItemStack item, WearUse use) {
        Integer damage = item.getData(DataComponentTypes.DAMAGE);
        if (damage == null || damage < (use == WearUse.REPAIR ? 1 : 0) || item.hasData(DataComponentTypes.UNBREAKABLE)) return null;
        Integer maximum = item.getData(DataComponentTypes.MAX_DAMAGE);
        if (maximum == null || maximum < 1 || maximum < damage) return null;
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.DAMAGE, DataComponentTypes.MAX_DAMAGE)) return null;
        if (use == WearUse.GLIDE && hides(display, DataComponentTypes.GLIDER, DataComponentTypes.EQUIPPABLE)) return null;
        return new Wear(damage, maximum);
    }

    private static DataComponentType.Valued<ItemEnchantments> enchantments(ItemStack item) {
        // Only enchanted books use stored enchantments, even on items carrying both components.
        return item.getType() == Material.ENCHANTED_BOOK
                ? DataComponentTypes.STORED_ENCHANTMENTS : DataComponentTypes.ENCHANTMENTS;
    }

    static boolean materialRepair(ItemStack gear) {
        // The anvil requires an enchantment component even for a repair with raw materials.
        return gear.hasData(enchantments(gear)) && gear.hasData(DataComponentTypes.REPAIRABLE)
                && !hides(gear.getData(DataComponentTypes.TOOLTIP_DISPLAY), DataComponentTypes.REPAIRABLE);
    }

    static boolean anvilPair(ItemStack first, ItemStack second) {
        // Stored enchantments select the book recipe, even on custom gear.
        return first.hasData(enchantments(first)) && !second.hasData(DataComponentTypes.STORED_ENCHANTMENTS);
    }

    static Integer priorWork(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hides(display, DataComponentTypes.REPAIR_COST)) return null;
        int cost = item.getDataOrDefault(DataComponentTypes.REPAIR_COST, 0);
        return cost < 0 ? null : cost;
    }

    static boolean plainSacrifice(ItemStack item) {
        var key = enchantments(item);
        if (hides(item.getData(DataComponentTypes.TOOLTIP_DISPLAY), key)) return false;
        var data = item.getData(key);
        return data == null || data.enchantments().isEmpty();
    }

    static ItemEnchantments visibleEnchantments(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.ENCHANTMENTS, DataComponentTypes.STORED_ENCHANTMENTS)) {
            return null;
        }
        return item.getData(enchantments(item));
    }

    static GrindstoneReading grinding(ItemStack item) {
        var data = visibleEnchantments(item);
        if (data == null) return null;
        int cost = 0, removed = 0, curses = 0;
        for (var entry : data.enchantments().entrySet()) {
            var enchantment = entry.getKey();
            if (enchantment.isCursed()) {
                curses++;
            } else {
                int value = enchantment.getMinModifiedCost(entry.getValue());
                if (value < 0 || value > Integer.MAX_VALUE - cost) return null;
                cost += value;
                removed++;
            }
        }
        return new GrindstoneReading(cost, removed, curses);
    }

    static WrittenBookContent writtenBook(ItemStack item) { return item.getData(DataComponentTypes.WRITTEN_BOOK_CONTENT); }

    static WritableBookContent draft(ItemStack item) { return item.getData(DataComponentTypes.WRITABLE_BOOK_CONTENT); }

    static Fireworks rocket(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return hidesName(display) || hides(display, DataComponentTypes.FIREWORKS)
                ? null : item.getData(DataComponentTypes.FIREWORKS);
    }

    static FireworkEffect star(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return hidesName(display) || hides(display, DataComponentTypes.FIREWORK_EXPLOSION)
                ? null : item.getData(DataComponentTypes.FIREWORK_EXPLOSION);
    }

    static boolean collarDye(ItemStack item, boolean wolf) {
        var tag = wolf ? Tag.ITEMS_WOLF_COLLAR_DYES : Tag.ITEMS_CAT_COLLAR_DYES;
        return tag != null && tag.isTagged(item.getType());
    }

    static boolean allaySample(ItemStack item) {
        if (item.isEmpty()) return false;
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return !hidesName(display) && !hides(display, DataComponentTypes.POTION_CONTENTS);
    }

    // Allays ignore names, damage and enchantments, but compare the whole potion component.
    static boolean matchesAllay(ItemStack filter, ItemStack sample) {
        return filter.getType() == sample.getType() && Objects.equals(
                filter.getData(DataComponentTypes.POTION_CONTENTS), sample.getData(DataComponentTypes.POTION_CONTENTS));
    }

    static boolean collarSample(ItemStack item) {
        return collarSample(item, false) || collarSample(item, true);
    }

    static boolean collarSample(ItemStack item, boolean wolf) {
        return !item.isEmpty() && collarDye(item, wolf) && dyeColor(item) != null;
    }

    static boolean petFood(ItemStack item) {
        return petFood(item, true) || petFood(item, false);
    }

    static boolean petFood(ItemStack item, boolean wolf) {
        if (item.isEmpty()) return false;
        var tag = wolf ? Tag.ITEMS_WOLF_FOOD : Tag.ITEMS_CAT_FOOD;
        return tag != null && tag.isTagged(item.getType()) && (wolf || !collarDye(item, false)) && petNutrition(item) > 0;
    }

    static boolean catTreat(ItemStack item) {
        return visibleMaterial(item, Tag.ITEMS_CAT_FOOD);
    }

    static boolean parrotTreat(ItemStack item) {
        return visibleMaterial(item, Tag.ITEMS_PARROT_FOOD);
    }

    static boolean parrotPoison(ItemStack item) {
        return visibleMaterial(item, Tag.ITEMS_PARROT_POISONOUS_FOOD);
    }

    static boolean nautilusTreat(ItemStack item) {
        return visibleMaterial(item, Tag.ITEMS_NAUTILUS_TAMING_ITEMS);
    }

    static boolean nautilusFood(ItemStack item) {
        var tag = Tag.ITEMS_NAUTILUS_FOOD;
        return tag != null && !item.isEmpty() && tag.isTagged(item.getType()) && nautilusHealing(item) > 0;
    }

    static long nautilusHealing(ItemStack item) {
        return petHealing(item, 2);
    }

    static int petNutrition(ItemStack item) {
        return (int) petHealing(item, 1);
    }

    private static long petHealing(ItemStack item, long multiplier) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hidesName(display) || hides(display, DataComponentTypes.FOOD, DataComponentTypes.CONSUMABLE)) return -1;
        // Tamed animals accept tagged items even without player food or drinking components.
        var food = item.getData(DataComponentTypes.FOOD);
        return food == null ? 1 : multiplier * food.nutrition();
    }

    static FoodProperties food(ItemStack item) {
        var food = item.getData(DataComponentTypes.FOOD);
        if (food == null || !Float.isFinite(food.saturation()) || !item.hasData(DataComponentTypes.CONSUMABLE)) return null;
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return hidesName(display) || hides(display, DataComponentTypes.FOOD, DataComponentTypes.CONSUMABLE) ? null : food;
    }

    record Brew(List<PotionEffect> effects, float scale) {}

    static boolean hidesBrew(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        return hidesName(display) || hides(display, DataComponentTypes.POTION_CONTENTS, DataComponentTypes.POTION_DURATION_SCALE);
    }

    static ItemStack waterBottle() {
        var water = ItemStack.of(Material.POTION);
        water.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents().potion(PotionType.WATER));
        return water;
    }

    static String brewBase(ItemStack item) {
        if (hidesBrew(item)) return null;
        var contents = item.getData(DataComponentTypes.POTION_CONTENTS);
        if (contents == null || !contents.customEffects().isEmpty()) return null;
        try {
            var potion = contents.potion();
            if (potion == null) return null;
            var key = potion.getKey();
            return key.getNamespace().equals(NamespacedKey.MINECRAFT) ? key.getKey() : null;
        } catch (IllegalArgumentException | NoSuchElementException unavailable) {
            // An inline potion may have no Bukkit registry entry.
            return null;
        }
    }

    static Brew brew(ItemStack item) {
        return brew(item, item);
    }

    // Imbuing copies the source effects, but duration scaling belongs to the result.
    static Brew brew(ItemStack source, ItemStack result) {
        var contents = source.getData(DataComponentTypes.POTION_CONTENTS);
        if (contents == null || hidesBrew(source) || source != result && hidesBrew(result)) return null;
        float scale = result.getDataOrDefault(DataComponentTypes.POTION_DURATION_SCALE, 1f);
        return Float.isFinite(scale) && scale >= 0 ? new Brew(contents.allEffects(), scale) : null;
    }

    record Disc(Component description, int ticks, int signal) {}

    static Disc disc(ItemStack item) {
        var display = item.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (hides(display, DataComponentTypes.JUKEBOX_PLAYABLE)) return null;
        var playable = item.getData(DataComponentTypes.JUKEBOX_PLAYABLE);
        if (playable == null) return null;
        var song = playable.jukeboxSong();
        int ticks = (int) Math.ceil(song.getLengthInSeconds() * 20);
        return new Disc(song.getDescription(), ticks, song.getComparatorOutput());
    }
}
