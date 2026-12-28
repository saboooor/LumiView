package io.github.saboooor.lumiview;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Breedable;
import org.bukkit.entity.ChestedHorse;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Display;
import org.bukkit.entity.Goat;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Llama;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Sittable;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Turtle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Follow one inspected animal or trader per viewer for two seconds. */
final class MobLabels implements Listener {
    private record Reading(Breedable target, int id, Location point, Component text, long expiresAt) {}

    private final PacketHolograms.Sender sender;
    private final boolean animals;
    private final boolean traders;
    private final Map<UUID, Reading> readings = new HashMap<>();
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
        inspect(player, animal);
    }

    // Sneak-clicking a tamed mount opens its inventory. Allow a reading without clicking it.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (!event.isSneaking() || player.isDead() || player.hasActiveItem() || !HologramGroup.ACTIVITY.visibleTo(player)) return;
        Material held = player.getInventory().getItemInMainHand().getType();
        Class<? extends Breedable> type;
        if (animals && held == Material.CLOCK) type = Animals.class;
        else if (traders && held == Material.EMERALD) type = AbstractVillager.class;
        else return;
        var target = aimedAt(player, type);
        if (target != null) inspect(player, target);
    }

    static <T extends Breedable> T aimedAt(Player player, Class<T> type) {
        Location eye = player.getEyeLocation();
        var direction = eye.getDirection();
        double range = Sightline.loadedRange(eye, direction, 6, player);
        if (range <= 0) return null;
        var hit = eye.getWorld().rayTrace(eye, direction, range, FluidCollisionMode.NEVER, false, 0,
                entity -> type.isInstance(entity) && !entity.isInvisible()
                        && entity.isTrackedBy(player) && player.canSee(entity));
        return hit != null && type.isInstance(hit.getHitEntity()) ? type.cast(hit.getHitEntity()) : null;
    }

    private void inspect(Player player, Breedable target) {
        Location point = visiblePoint(player, target);
        if (point == null) return;

        Reading previous = readings.remove(player.getUniqueId());
        if (previous != null) sender.destroy(player, previous.id());
        int id = sender.nextEntityId();
        Component text = statusFor(target, player.getUniqueId());
        sender.spawnText(player, id, UUID.randomUUID(), point, text, ActivityLabels.BACKGROUND_ARGB,
                0f, .32f, Display.Billboard.CENTER);
        readings.put(player.getUniqueId(), new Reading(target, id, point, text, tick + 40));
    }

    static Location visiblePoint(Player player, Breedable target) {
        if (!HologramGroup.ACTIVITY.visibleTo(player) || !target.isValid() || target.isInvisible()
                || player.getWorld() != target.getWorld() || !player.canSee(target) || !target.isTrackedBy(player)) {
            return null;
        }
        Location point = target.getLocation().add(0, target.getHeight() + .2, 0);
        return player.isChunkSent(Chunk.getChunkKey(point.getBlockX() >> 4, point.getBlockZ() >> 4))
                && player.getEyeLocation().distanceSquared(point) <= 8 * 8 ? point : null;
    }

    static Component statusFor(Breedable target, UUID viewer) {
        Component text = status(target);
        if (!(target instanceof Tameable pet) || !(target instanceof Sittable companion)
                || !pet.isTamed() || !viewer.equals(pet.getOwnerUniqueId())) return text;
        var maximum = pet.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return text;
        return text.append(Component.newline()).append(petCondition(
                pet.getHealth(), maximum.getValue(), companion.isSitting()));
    }

    static Component petCondition(double health, double maximum, boolean sitting) {
        double hearts = Math.round(health * 5) / 10.0;
        double total = Math.round(maximum * 5) / 10.0;
        return Component.text(hearts + "/" + total + " ♥" + (sitting ? " · Sitting" : ""),
                health <= maximum / 4 ? NamedTextColor.RED : NamedTextColor.AQUA);
    }

    static Component status(Breedable target) {
        if (target instanceof AbstractVillager trader) return TraderStatus.text(trader);
        Animals animal = (Animals) target;
        int age = animal.getAge();
        Component status = ageStatus(animal, age);
        if (age < 0) return status;
        String detail = switch (animal) {
            case Horse horse -> temper(horse) + horseTraits(horse.getAttribute(Attribute.MAX_HEALTH),
                    horse.getAttribute(Attribute.MOVEMENT_SPEED), horse.getAttribute(Attribute.JUMP_STRENGTH));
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
            case Goat goat -> "Horns " + ((goat.hasLeftHorn() ? 1 : 0) + (goat.hasRightHorn() ? 1 : 0)) + "/2";
            default -> null;
        };
        if (detail == null) return status;
        return status.append(Component.newline()).append(Component.text(detail, NamedTextColor.AQUA));
    }

    private static String temper(AbstractHorse horse) {
        if (horse.isTamed()) return "Tamed";
        int maximum = horse.getMaxDomestication();
        return maximum > 0 ? "Temper " + horse.getDomestication() + "/" + maximum : "Untamed";
    }

    static String horseTraits(AttributeInstance health, AttributeInstance speed, AttributeInstance jump) {
        if (health == null || speed == null || jump == null) return "";
        // Compare inherited base values without temporary effects or equipment bonuses.
        double hearts = Math.round(health.getBaseValue() * 5) / 10.0;
        double movement = Math.round(speed.getBaseValue() * 1000) / 1000.0;
        double strength = Math.round(jump.getBaseValue() * 1000) / 1000.0;
        return " · " + hearts + " ♥\nSpeed " + movement + " · Jump " + strength;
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

    void refresh() {
        if (readings.isEmpty()) return;
        tick += 2;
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
            Component text = statusFor(reading.target(), entry.getKey());
            boolean moved = reading.point().distanceSquared(point) > .0001;
            boolean changed = !reading.text().equals(text);
            if (moved) sender.teleport(player, reading.id(), point);
            if (changed) sender.updateText(player, reading.id(), text);
            if (moved || changed) {
                entry.setValue(new Reading(reading.target(), reading.id(), point, text, reading.expiresAt()));
            }
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) { readings.remove(event.getPlayer().getUniqueId()); }

    @EventHandler
    public void changeWorld(PlayerChangedWorldEvent event) { readings.remove(event.getPlayer().getUniqueId()); }

    void disable() {
        readings.forEach((viewer, reading) -> {
            Player player = Bukkit.getPlayer(viewer);
            if (player != null) sender.destroy(player, reading.id());
        });
        readings.clear();
    }
}
