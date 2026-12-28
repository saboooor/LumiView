package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.AbstractNautilus;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Armadillo;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Breedable;
import org.bukkit.entity.Camel;
import org.bukkit.entity.ChestedHorse;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Goat;
import org.bukkit.entity.Horse;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Llama;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Sniffer;
import org.bukkit.entity.Sittable;
import org.bukkit.entity.Steerable;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.Tadpole;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Turtle;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.TradeSelectEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.MerchantView;

/** Follow one inspected animal or trader per viewer for two seconds. */
final class MobLabels implements Listener, SneakInspections.Tool {
    private record Reading(Breedable target, int id, Location point, Component text, Component food, long expiresAt) {}
    private record Reference<T>(UUID animal, T value, long expiresAt) {}
    private static final int MARK_TICKS = 600;

    private final PacketHolograms.Sender sender;
    private final boolean animals;
    private final boolean traders;
    private final Map<UUID, Reading> readings = new HashMap<>();
    private final Map<UUID, TradeNotes> notes = new HashMap<>();
    private final Map<UUID, LeashGauge> leads = new HashMap<>();
    private final LinkedHashMap<UUID, Reference<HorseTraits>> horseMarks = new LinkedHashMap<>();
    private final LinkedHashMap<UUID, Reference<DyeColor>> sheepMarks = new LinkedHashMap<>();
    private long tick;

    MobLabels(PacketHolograms.Sender sender, boolean animals, boolean traders) {
        this.sender = sender;
        this.animals = animals;
        this.traders = traders;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInspect(PlayerInteractEntityEvent event) {
        if (!animals || event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof Animals animal)) return;
        Player player = event.getPlayer();
        if (!player.isSneaking() || player.getInventory().getItemInMainHand().getType() != Material.CLOCK) return;
        inspect(player, animal, player.getEyeLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTradeSelect(TradeSelectEvent event) {
        if (!traders || !(event.getWhoClicked() instanceof Player buyer)
                || !(event.getMerchant() instanceof AbstractVillager merchant)) return;
        UUID id = buyer.getUniqueId();
        if (!TradeNotes.recording(buyer, merchant)) {
            notes.remove(id);
            return;
        }
        // Paper fires this event before validating the client-supplied index.
        int index = event.getIndex();
        if (index < 0 || index >= merchant.getRecipeCount()) return;
        var list = notes.get(id);
        if (list == null || !list.matches(merchant)) {
            list = new TradeNotes(merchant);
            notes.put(id, list);
        }
        list.select(index, merchant.getRecipe(index));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTradeClose(InventoryCloseEvent event) {
        if (notes.isEmpty() || !(event.getPlayer() instanceof Player buyer)) return;
        var list = notes.remove(buyer.getUniqueId());
        if (list != null && event.getReason() == InventoryCloseEvent.Reason.PLAYER
                && event.getView() instanceof MerchantView view && view.getMerchant() instanceof AbstractVillager merchant
                && list.matches(merchant) && TradeNotes.recording(buyer, merchant)) list.show(buyer);
    }

    // Sneak-clicking a tamed mount opens its inventory. Allow a reading without clicking it.
    @Override
    public void inspect(Player player, ItemStack item) {
        Material held = item.getType();
        if (animals && GolemFrame.tool(held)) {
            if (!ItemComponents.hidesName(item)) GolemFrame.inspect(player);
            return;
        }
        if (traders && (held == Material.GOLD_INGOT || held == Material.GOLD_NUGGET)) {
            var piglin = aimedMob(player, PiglinAbstract.class);
            if (piglin != null) {
                var sample = held == Material.GOLD_NUGGET ? player.getInventory().getItemInOffHand() : null;
                player.sendActionBar(TraderStatus.barter(piglin, sample));
            }
            return;
        }
        if (traders && (held == Material.EMERALD || held == Material.GOLDEN_APPLE)) {
            var eye = player.getEyeLocation();
            var target = Sightline.matchingEntity(player, eye, 6, mob -> mob instanceof ZombieVillager
                    || held == Material.EMERALD && mob instanceof AbstractVillager);
            if (target instanceof AbstractVillager trader) inspect(player, trader, eye);
            if (target instanceof ZombieVillager zombie && visibleMob(player, zombie)) {
                player.sendActionBar(TraderStatus.cure(zombie));
            }
            return;
        }
        if (animals && BoatTrip.tool(held)) {
            if (!ItemComponents.hidesName(item)) BoatTrip.inspect(player, held);
            return;
        }
        if (animals && MountBoost.tool(held)) {
            if (ItemComponents.hidesName(item)) return;
            var mount = aimedMob(player, Steerable.class);
            if (mount != null) {
                var reading = MountBoost.reading(mount, item, player.getGameMode() == GameMode.CREATIVE);
                if (reading != null) player.sendActionBar(reading);
            }
            return;
        }
        if (animals && held == Material.LEAD) {
            var gauge = LeashGauge.start(player, tick);
            if (gauge == null) leads.remove(player.getUniqueId());
            else leads.put(player.getUniqueId(), gauge);
            return;
        }
        if (animals && held == Material.IRON_INGOT) {
            var mode = player.getGameMode();
            if (mode == GameMode.SPECTATOR || ItemComponents.hidesName(item)) return;
            var golem = aimedMob(player, IronGolem.class);
            if (golem == null) return;
            var repair = Healing.iron(golem, mode == GameMode.CREATIVE ? Integer.MAX_VALUE : item.getAmount());
            if (repair != null) player.sendActionBar(repair);
            return;
        }
        if (animals && held == Material.GOAT_HORN) {
            var eye = player.getEyeLocation();
            var hit = Sightline.trace(player, eye, 6, Goat.class);
            if (hit == null) return;
            if (hit.getHitEntity() instanceof Goat goat) {
                if (visibleMob(player, goat)) compareHorn(player, goat, item);
            } else if (hit.getHitBlock() != null) {
                player.sendActionBar(ItemComponents.snapsHorn(hit.getHitBlock().getType())
                        ? Component.text("This block can break a goat horn", NamedTextColor.GREEN)
                        : Component.text("This block cannot break a goat horn", NamedTextColor.YELLOW));
            }
            return;
        }
        if (animals && (held == Material.BEEHIVE || held == Material.BEE_NEST || held == Material.FLOWER_POT)) {
            var bee = aimedMob(player, Bee.class);
            if (bee != null) {
                player.sendActionBar(HiveReading.memory(player, bee, held == Material.FLOWER_POT));
            }
            return;
        }
        if (animals && held == Material.SEAGRASS) {
            var turtle = aimedMob(player, Turtle.class);
            if (turtle != null) player.sendActionBar(nesting(player, turtle));
            return;
        }
        if (animals && held == Material.BOWL) {
            var cow = aimedMob(player, MushroomCow.class);
            if (cow != null) player.sendActionBar(stew(cow));
            return;
        }
        if (animals && held == Material.PITCHER_POD) {
            var eye = player.getEyeLocation();
            var hit = Sightline.trace(player, eye, 6, Sniffer.class);
            if (hit == null) return;
            if (hit.getHitEntity() instanceof Sniffer sniffer) {
                if (visibleMob(player, sniffer)) player.sendActionBar(SnifferTrail.show(player, sniffer, eye));
            } else if (hit.getHitBlock() != null) {
                player.sendActionBar(ItemComponents.snifferSoil(hit.getHitBlock().getType())
                        ? Component.text("Sniffer · Diggable material", NamedTextColor.GREEN)
                        : Component.text("Sniffer · Unsuitable material", NamedTextColor.YELLOW));
            }
            return;
        }
        if (animals && Aquarium.tool(held)) {
            Aquarium.inspect(player, item);
            return;
        }
        if (animals && Froglights.tool(held)) {
            if (!ItemComponents.hidesName(item)) Froglights.inspect(player, held);
            return;
        }
        if (animals && held == Material.SULFUR_CUBE_BUCKET) {
            var result = SulfurReading.buckets(item, player.getInventory().getItemInOffHand());
            if (result != null) player.sendActionBar(result);
            return;
        }
        if (animals && held == Material.SULFUR) {
            var cube = aimedMob(player, SulfurCube.class);
            if (cube != null) {
                var result = SulfurReading.preview(cube, player.getInventory().getItemInOffHand());
                if (result != null) player.sendActionBar(result);
            }
            return;
        }
        if (animals && (held == Material.SNOWBALL || GhastCare.harness(held))) {
            GhastCare.inspect(player, item);
            return;
        }
        if (animals && held == Material.GOLDEN_DANDELION) {
            if (ItemComponents.hidesName(item)) return;
            var eye = player.getEyeLocation();
            var hit = Sightline.matchingEntity(player, eye, 6, AnimalGrowth::ageTarget);
            if (!(hit instanceof LivingEntity mob) || !visibleMob(player, mob)) return;
            var result = AnimalGrowth.dandelion(mob);
            if (result != null) player.sendActionBar(result);
            return;
        }
        if (animals && held == Material.SLIME_BALL) {
            var eye = player.getEyeLocation();
            var hit = Sightline.matchingEntity(player, eye, 6, target -> target instanceof Tadpole || target instanceof SulfurCube);
            if (!(hit instanceof LivingEntity mob) || !visibleMob(player, mob)) return;
            if (mob instanceof Tadpole tadpole) player.sendActionBar(AnimalGrowth.tadpole(tadpole, item));
            else if (mob instanceof SulfurCube cube) player.sendActionBar(AnimalGrowth.sulfur(cube, item));
            return;
        }
        if (animals && (held == Material.AMETHYST_SHARD || held == Material.NOTE_BLOCK)) {
            var allay = aimedMob(player, Allay.class);
            if (allay == null) return;
            if (held == Material.AMETHYST_SHARD) player.sendActionBar(duplication(allay));
            else compareFilter(player, allay);
            return;
        }
        if (animals && (held == Material.SADDLE || held == Material.WHEAT)) {
            boolean marking = player.getInventory().getItemInOffHand().getType() == Material.CLOCK;
            if (held == Material.SADDLE || marking) inspectPair(player, item, marking);
            return;
        }
        if (!animals || held != Material.CLOCK) return;
        var eye = player.getEyeLocation();
        var target = Sightline.entity(player, eye, Animals.class, 6);
        if (target != null) inspect(player, target, eye);
    }

    private static void compareFilter(Player player, Allay allay) {
        var sample = player.getInventory().getItemInOffHand();
        if (!ItemComponents.allaySample(sample)) return;
        var filter = allay.getEquipment().getItemInMainHand();
        if (filter.isEmpty()) {
            player.sendActionBar(Component.text("Allay · Give it a filter item first", NamedTextColor.GRAY));
        } else if (ItemComponents.allaySample(filter)) {
            player.sendActionBar(ItemComponents.matchesAllay(filter, sample)
                    ? Component.text("Allay · Offhand matches filter", NamedTextColor.GREEN)
                    : Component.text("Allay · Different filter", NamedTextColor.YELLOW));
        }
    }

    private static Component duplication(Allay allay) {
        boolean dancing = allay.isDancing();
        String prefix = dancing ? "Allay · Dancing · " : "Allay · Needs music · ";
        if (allay.canDuplicate()) {
            return dancing ? Component.text(prefix + "Duplication ready", NamedTextColor.GREEN)
                    : Component.text(prefix + "Off cooldown", NamedTextColor.AQUA);
        }
        long ticks = allay.getDuplicationCooldown();
        String wait = ticks > 0 ? ActivityLabels.duration(ticks) + " cooldown" : "Duplication unavailable";
        return Component.text(prefix + wait, NamedTextColor.YELLOW);
    }

    private void inspectPair(Player player, ItemStack item, boolean marking) {
        var target = aimedMob(player, Animals.class);
        if (target == null) return;
        var held = item.getType();
        if (held == Material.SADDLE && (target instanceof Camel || target instanceof AbstractNautilus)) {
            if (!ItemComponents.saddle(item)) return;
            var reading = target instanceof Camel camel ? MountCheck.camel(player, camel)
                    : MountCheck.nautilus(player, (AbstractNautilus) target);
            if (reading != null) player.sendActionBar(reading);
            return;
        }
        if (!marking || target.getAge() < 0) return;
        if (held == Material.SADDLE && target instanceof Horse horse) {
            var traits = HorseTraits.read(horse);
            if (traits == null) return;
            horseMarks.putLast(player.getUniqueId(), new Reference<>(horse.getUniqueId(), traits, tick + MARK_TICKS));
            player.sendActionBar(Component.text("Horse marked · Swap hands to compare for 30s", NamedTextColor.AQUA));
        } else if (held == Material.WHEAT && target instanceof Sheep sheep) {
            var color = sheep.getColor();
            if (color == null) return;
            sheepMarks.putLast(player.getUniqueId(), new Reference<>(sheep.getUniqueId(), color, tick + MARK_TICKS));
            player.sendActionBar(DyeSwatches.WOOL.of(color)
                    .append(Component.text(" marked · Swap hands to compare for 30s", NamedTextColor.AQUA)));
        }
    }

    private void compareSheep(Player player, Sheep sheep, Material other) {
        DyeColor sample;
        if (other == Material.WHEAT) {
            var reference = sheepMarks.get(player.getUniqueId());
            if (reference == null) {
                player.sendActionBar(Component.text("Swap hands and mark a sheep first", NamedTextColor.GRAY));
                return;
            }
            if (reference.animal().equals(sheep.getUniqueId())) {
                player.sendActionBar(Component.text("Aim at a different adult sheep", NamedTextColor.GRAY));
                return;
            }
            sample = reference.value();
        } else {
            sample = LambColor.sample(other);
            if (sample == null) return;
        }
        var color = sheep.getColor();
        if (color != null) player.sendActionBar(LambColor.preview(player, color, sample));
    }

    private void compareHorse(Player player, Horse horse, boolean foal) {
        var reference = horseMarks.get(player.getUniqueId());
        if (reference == null) {
            player.sendActionBar(Component.text(foal ? "Mark a horse with a saddle and offhand clock first"
                    : "Swap hands and mark a horse first", NamedTextColor.GRAY));
            return;
        }
        if (foal && reference.animal().equals(horse.getUniqueId())) {
            player.sendActionBar(Component.text("Aim at a different adult horse", NamedTextColor.GRAY));
            return;
        }
        var traits = HorseTraits.read(horse);
        if (traits != null) player.sendActionBar(foal ? traits.foal(reference.value()) : traits.compare(reference.value()));
    }

    private void inspect(Player player, Breedable target, Location eye) {
        Location point = visiblePoint(player, target, eye);
        if (point == null) return;

        removeReading(player);
        int id = sender.nextEntityId();
        ItemStack offhand = target instanceof Animals ? player.getInventory().getItemInOffHand() : null;
        Material other = offhand == null ? null : offhand.getType();
        if (target instanceof Tameable pet && offhand != null && other != Material.AIR && other != Material.BOWL) {
            var preview = MountArmor.tool(other) ? MountArmor.preview(pet, player.getUniqueId(), offhand)
                    : PetCare.offering(pet, player.getUniqueId(), offhand);
            if (preview != null) player.sendActionBar(preview);
        }
        if (target instanceof Sheep sheep && sheep.getAge() >= 0) compareSheep(player, sheep, other);
        if (target instanceof Horse horse && horse.getAge() >= 0) {
            if (other == Material.FEATHER) {
                var traits = HorseTraits.read(horse);
                if (traits != null) HorseJump.estimate(traits.jump()).show(player, horse.getLocation());
            } else if (other == Material.SADDLE || other == Material.GOLDEN_CARROT) {
                compareHorse(player, horse, other == Material.GOLDEN_CARROT);
            }
        }
        Component food = null;
        if (target instanceof Animals animal && other == Material.BOWL) {
            var supplies = foodOnHand(animal, player.getInventory().getStorageContents());
            food = supplies.list();
            var growth = AnimalGrowth.farm(animal, supplies.portions());
            if (growth != null) player.sendActionBar(growth);
        }
        Component text = describe(target, player.getUniqueId(), food);
        sender.spawnText(player, id, UUID.randomUUID(), point, text, ActivityLabels.BACKGROUND_ARGB,
                0f, .32f, Display.Billboard.CENTER);
        readings.put(player.getUniqueId(), new Reading(target, id, point, text, food, tick + 40));
    }

    private static Component describe(Breedable target, UUID viewer, Component food) {
        Component status = statusFor(target, viewer);
        return food == null ? status : status.appendNewline().append(food);
    }

    record Supplies(Component list, long portions) {}

    // Check actual stacks once per gesture. Data packs and components can change an animal's diet.
    static Supplies foodOnHand(Animals animal, ItemStack[] storage) {
        var counts = new LinkedHashMap<Material, Long>();
        long portions = 0;
        for (var item : storage) {
            if (item == null || item.isEmpty() || ItemComponents.hidesName(item) || !animal.isBreedItem(item)) continue;
            long amount = item.getAmount();
            counts.merge(item.getType(), amount, Long::sum);
            portions += amount;
        }
        if (counts.isEmpty()) return new Supplies(Component.text("No matching food on hand", NamedTextColor.GRAY), 0);
        Component result = Component.text("Food on hand", NamedTextColor.GOLD);
        int rows = 0;
        for (var entry : counts.entrySet()) {
            if (rows == 3) {
                result = result.appendNewline().append(Component.text("+" + (counts.size() - rows) + " more", NamedTextColor.GRAY));
                break;
            }
            result = result.appendNewline().append(Component.translatable(entry.getKey(), NamedTextColor.WHITE))
                    .append(Component.text(" × " + entry.getValue(), NamedTextColor.GREEN));
            rows++;
        }
        return new Supplies(result, portions);
    }

    private static <T extends LivingEntity> T aimedMob(Player player, Class<T> type) {
        var mob = Sightline.entity(player, type, 6);
        return mob != null && visibleMob(player, mob) ? mob : null;
    }

    // Sightline already bounded the ray hit. Only overhead labels also need a nearby anchor.
    static boolean visibleMob(Player player, Entity target) {
        return HologramGroup.ACTIVITY.visibleTo(player) && !player.isDead() && target.isValid()
                && !target.isInvisible() && player.getWorld() == target.getWorld() && Sightline.tracked(player, target);
    }

    static Location visiblePoint(Player player, LivingEntity target) {
        return visiblePoint(player, target, null);
    }

    // A gesture already sampled the eye for its ray. Timer refreshes need a fresh position.
    static Location visiblePoint(Player player, LivingEntity target, Location eye) {
        if (!visibleMob(player, target)) return null;
        Location point = target.getLocation().add(0, target.getHeight() + .2, 0);
        if (eye == null) eye = player.getEyeLocation();
        return eye.getWorld() == point.getWorld() && eye.distanceSquared(point) <= 8 * 8 ? point : null;
    }

    static Component statusFor(Breedable target, UUID viewer) {
        Component text = status(target);
        if (!(target instanceof Tameable pet) || !(target instanceof Sittable companion)
                || !PetCare.ownedBy(pet, viewer)) return text;
        var maximum = pet.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return text;
        return text.append(Component.newline()).append(petCondition(
                pet.getHealth(), maximum.getValue(), companion.isSitting()));
    }

    static Component petCondition(double health, double maximum, boolean sitting) {
        double hearts = Healing.hearts(health);
        double total = Healing.hearts(maximum);
        return Component.text(hearts + "/" + total + " ♥" + (sitting ? " · Sitting" : ""),
                health <= (float) maximum / 4 ? NamedTextColor.RED : NamedTextColor.AQUA);
    }

    static Component status(Breedable target) {
        if (target instanceof AbstractVillager trader) return TraderStatus.text(trader);
        Animals animal = (Animals) target;
        int age = animal.getAge();
        Component status = ageStatus(animal, age);
        if (age < 0) return status;
        String detail = switch (animal) {
            case Horse horse -> {
                var traits = HorseTraits.read(horse);
                yield traits == null ? temper(horse) : temper(horse) + " · " + traits.description();
            }
            case ChestedHorse pack -> {
                int columns = pack instanceof Llama llama ? llama.getStrength() : 5;
                String chest = pack.isCarryingChest() ? "Chest" : "With chest";
                yield temper(pack) + " · " + chest + " " + columns * 3 + " slots";
            }
            case Chicken chicken when !chicken.isChickenJockey() -> {
                int ticks = chicken.getEggLayTime();
                yield ticks <= 0 ? "Egg due" : "Next egg · " + ActivityLabels.duration(ticks);
            }
            case Sheep sheep -> sheep.readyToBeSheared() ? "Ready to shear" : "Sheared";
            case MushroomCow cow when cow.hasEffectsForNextStew() -> "Suspicious stew ready";
            case Bee bee when bee.hasNectar() -> "Carrying nectar";
            case Turtle turtle when turtle.hasEgg() -> turtle.isLayingEgg() ? "Laying eggs" : "Carrying eggs";
            case Goat goat -> horns(goat);
            default -> null;
        };
        if (detail == null) return status;
        return status.append(Component.newline()).append(Component.text(detail, NamedTextColor.AQUA));
    }

    static Component brushing(Armadillo armadillo, ItemStack brush, boolean creative) {
        int age = armadillo.getAge();
        if (age < 0) return ageStatus(armadillo, age);
        // Even a rolled-up adult can be brushed. The last use can break the brush.
        var ready = Component.text("Armadillo · Can brush", NamedTextColor.GREEN);
        if (creative) return ready.append(Component.text(" · No wear in Creative", NamedTextColor.AQUA));
        var wear = ItemComponents.toolWear(brush);
        if (wear == null || wear.remaining() == 0) return ready;
        int uses = Math.ceilDiv(wear.remaining(), 16);
        return ready.append(uses == 1 ? Component.text(" · Brush may break", NamedTextColor.GOLD)
                : Component.text(" · " + uses + " uses at base cost", NamedTextColor.AQUA));
    }

    static Component nesting(Player viewer, Turtle turtle) {
        int age = turtle.getAge();
        if (age < 0) return ageStatus(turtle, age);
        if (!turtle.hasEgg()) return Component.text("No eggs · ", NamedTextColor.GRAY).append(ageStatus(turtle, age));
        if (turtle.isLayingEgg()) return Component.text("Laying eggs", NamedTextColor.GREEN);
        var home = turtle.getHome();
        if (home.getWorld() != viewer.getWorld()) {
            return Component.text("Carrying eggs · Home unavailable", NamedTextColor.GRAY);
        }
        // The turtle's nesting goal measures to the center of its home block, including height.
        if (turtle.getLocation().distanceSquared(home.toCenterLocation()) < 9 * 9) {
            return Component.text("Carrying eggs · Near home · Needs sand with air above", NamedTextColor.GREEN);
        }
        String state = turtle.isGoingHome() ? "Returning with eggs" : "Carrying eggs";
        return Component.text(state + " · Home · ", NamedTextColor.GOLD)
                .append(Component.text(CompassReading.bearing(viewer.getLocation(), home), NamedTextColor.AQUA));
    }

    static Component stew(MushroomCow cow) {
        int age = cow.getAge();
        if (age < 0) return ageStatus(cow, age);
        // A lightning strike can change the variant after the cow takes a flower.
        if (cow.hasEffectsForNextStew()) {
            return Component.text("Suspicious stew ready · Collect with a bowl", NamedTextColor.GREEN);
        }
        return cow.getVariant() == MushroomCow.Variant.BROWN
                ? Component.text("Mushroom stew · Feed a small flower first for suspicious stew", NamedTextColor.GOLD)
                : Component.text("Mushroom stew · Only brown mooshrooms take flowers", NamedTextColor.AQUA);
    }

    private static String horns(Goat goat) {
        return "Horns " + ((goat.hasLeftHorn() ? 1 : 0) + (goat.hasRightHorn() ? 1 : 0)) + "/2";
    }

    private static void compareHorn(Player player, Goat goat, ItemStack held) {
        boolean screaming = goat.isScreaming();
        var horn = ItemComponents.horn(held, screaming);
        if (horn == null) return;
        String family = screaming ? "Screaming goat" : "Regular goat";
        String detail = goat.getAge() < 0 ? "Growing" : horns(goat);
        player.sendActionBar(Component.text(family + " · " + detail + " · ", NamedTextColor.GOLD)
                .append(horn.name()).append(horn.sameGroup() ? Component.text(" · Same group", NamedTextColor.GREEN)
                        : Component.text(" · Other group", NamedTextColor.YELLOW)));
    }

    private static String temper(AbstractHorse horse) {
        if (horse.isTamed()) return "Tamed";
        int maximum = horse.getMaxDomestication();
        return maximum > 0 ? "Temper " + horse.getDomestication() + "/" + maximum : "Untamed";
    }

    private static Component ageStatus(Animals animal, int age) {
        int love = animal.getLoveModeTicks();
        if (love > 0) return Component.text("In love · " + ActivityLabels.duration(love), NamedTextColor.LIGHT_PURPLE);
        if (animal.getAgeLock()) {
            return Component.text(age < 0 ? "Baby · Age locked" : "Adult · Age locked", NamedTextColor.GRAY);
        }
        if (age == 0) return Component.text("Adult", NamedTextColor.GREEN);
        return Component.text((age < 0 ? "Growing · " : "Cooldown · ") + ActivityLabels.duration(age), NamedTextColor.GOLD);
    }

    private <T> void expire(LinkedHashMap<UUID, Reference<T>> marks) {
        while (!marks.isEmpty() && marks.firstEntry().getValue().expiresAt() <= tick) marks.pollFirstEntry();
    }

    void refresh() {
        if (readings.isEmpty() && horseMarks.isEmpty() && sheepMarks.isEmpty() && leads.isEmpty()) return;
        tick += 2;
        if (!leads.isEmpty() && tick % 10 == 0) {
            leads.entrySet().removeIf(entry -> tick >= entry.getValue().expiresAt()
                    || !entry.getValue().show(Bukkit.getPlayer(entry.getKey())));
        }
        expire(horseMarks);
        expire(sheepMarks);
        if (readings.isEmpty()) return;
        var iterator = readings.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            Reading reading = entry.getValue();
            Location point = tick >= reading.expiresAt() ? null : visiblePoint(player, reading.target());
            if (point == null || !reading.point().isWorldLoaded() || point.getWorld() != reading.point().getWorld()) {
                if (player != null) sender.destroy(player, reading.id());
                iterator.remove();
                continue;
            }
            Component text = describe(reading.target(), entry.getKey(), reading.food());
            boolean moved = reading.point().distanceSquared(point) > .0001;
            boolean changed = !reading.text().equals(text);
            if (moved) sender.teleport(player, reading.id(), point);
            if (changed) sender.updateText(player, reading.id(), text);
            if (moved || changed) {
                entry.setValue(new Reading(reading.target(), reading.id(), point, text, reading.food(), reading.expiresAt()));
            }
        }
    }

    void clear(Player player) {
        removeReading(player);
        clearMarks(player);
    }

    private void clearMarks(Player player) {
        notes.remove(player.getUniqueId());
        leads.remove(player.getUniqueId());
        horseMarks.remove(player.getUniqueId());
        sheepMarks.remove(player.getUniqueId());
    }

    private void removeReading(Player player) {
        Reading previous = readings.remove(player.getUniqueId());
        if (previous != null) sender.destroy(player, previous.id());
    }

    private void forget(Player player) {
        readings.remove(player.getUniqueId());
        clearMarks(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) { clear(event.getEntity()); }

    @EventHandler
    public void quit(PlayerQuitEvent event) { forget(event.getPlayer()); }

    @EventHandler
    public void changeWorld(PlayerChangedWorldEvent event) { forget(event.getPlayer()); }

    void disable() {
        readings.forEach((viewer, reading) -> {
            Player player = Bukkit.getPlayer(viewer);
            if (player != null) sender.destroy(player, reading.id());
        });
        readings.clear();
        notes.clear();
        leads.clear();
        horseMarks.clear();
        sheepMarks.clear();
    }
}
