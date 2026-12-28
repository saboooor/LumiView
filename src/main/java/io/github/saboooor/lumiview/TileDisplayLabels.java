package io.github.saboooor.lumiview;

import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.block.Beacon;
import org.bukkit.block.Beehive;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.WritableBookMeta;
import org.bukkit.potion.PotionEffect;

/** Client-side holograms and item previews for supported block entities. */
final class TileDisplayLabels extends BlockLabels {
    static final double RANGE = 12;
    static final float TEXT_SCALE = .26f;
    static final float DISC_SCALE = .28f;
    private static final double FRONT_OFFSET = .54;

    record Snapshot(Component text, Location textLoc, Display.Billboard billboard,
            ItemStack item, Location itemLoc) {}

    TileDisplayLabels() { this(PacketHolograms.INSTANCE); }

    TileDisplayLabels(PacketHolograms.Sender sender) { super(sender, RANGE, 2); }

    static boolean isSupported(BlockState state) {
        return state instanceof Beacon || state instanceof Jukebox
                || state instanceof Beehive || state instanceof Lectern || state instanceof Campfire;
    }

    static Snapshot snapshot(BlockState state, Location base) {
        if (state instanceof Campfire campfire) return campfireSnapshot(campfire, base);
        if (state instanceof Beacon beacon) return beaconSnapshot(beacon, base);
        if (state instanceof Jukebox jukebox) return jukeboxSnapshot(jukebox, base);
        if (state instanceof Beehive beehive) return beehiveSnapshot(beehive, base);
        if (state instanceof Lectern lectern) return lecternSnapshot(lectern, base);
        return null;
    }

    private static Snapshot campfireSnapshot(Campfire campfire, Location base) {
        if (!(campfire.getBlockData() instanceof org.bukkit.block.data.type.Campfire data) || !data.isLit()) {
            return null;
        }
        int cooking = 0;
        int next = Integer.MAX_VALUE;
        for (int i = 0; i < campfire.getSize(); i++) {
            ItemStack item = campfire.getItem(i);
            if (item == null || item.isEmpty() || campfire.isCookingDisabled(i)) continue;
            int total = campfire.getCookTimeTotal(i);
            if (total <= 0) continue;
            cooking++;
            next = Math.min(next, total - Math.max(0, campfire.getCookTime(i)));
        }
        if (cooking == 0) return null;
        String prefix = cooking > 1 ? "Next in " : "";
        String time = next <= 0 ? "Ready" : prefix + Math.ceilDiv(next, 20) + "s";
        Component text = Component.text(cooking + " cooking", NamedTextColor.GOLD)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text(time, NamedTextColor.WHITE));
        return new Snapshot(text, base.clone().add(.5, 1.05, .5), Display.Billboard.CENTER, null, null);
    }

    private static Snapshot beaconSnapshot(Beacon beacon, Location base) {
        int tier = beacon.getTier();
        Component primary = beaconEffect(beacon.getPrimaryEffect());
        if (tier <= 0 && primary == null) return null;
        Component text = beaconText(tier, beacon.getEffectRange(), primary, beaconEffect(beacon.getSecondaryEffect()));
        return new Snapshot(text, base.clone().add(.5, 1.25, .5), Display.Billboard.CENTER, null, null);
    }

    private static Component beaconEffect(PotionEffect effect) {
        return effect == null ? null : beaconEffect(effect.getType().translationKey(), effect.getAmplifier());
    }

    static Component beaconEffect(String key, int amplifier) {
        Component name = Component.translatable(key, NamedTextColor.WHITE);
        if (amplifier <= 0) return name;
        // Choosing the same power twice upgrades the primary effect and leaves the secondary empty.
        Component level = Component.translatable("potion.potency." + amplifier, Long.toString(1L + amplifier));
        return Component.translatable("potion.withAmplifier", NamedTextColor.WHITE, name, level);
    }

    static Component beaconText(int tier, double range, Component primary, Component secondary) {
        Component text = Component.text("Tier " + tier, NamedTextColor.AQUA);
        if (tier > 0 && range >= 0 && Double.isFinite(range)) {
            String blocks = range == (long) range ? Long.toString((long) range) : Double.toString(range);
            text = text.append(Component.text(" · Range " + blocks, NamedTextColor.GRAY));
        }
        if (primary != null) text = text.append(Component.newline()).append(primary);
        if (secondary != null) {
            text = text.append(primary == null ? Component.newline() : Component.text(" + ", NamedTextColor.GRAY))
                    .append(secondary);
        }
        return text;
    }

    private static Snapshot jukeboxSnapshot(Jukebox jukebox, Location base) {
        if (!jukebox.isPlaying()) return null;
        ItemStack record = PacketHolograms.tooltipItem(jukebox.getRecord());
        if (record == null || record.isEmpty()) return null;
        return new Snapshot(record.effectiveName(), base.clone().add(.5, 1.46, .5),
                Display.Billboard.CENTER, record, base.clone().add(.5, 1.22, .5));
    }

    private static Snapshot beehiveSnapshot(Beehive beehive, Location base) {
        if (!(beehive.getBlockData() instanceof org.bukkit.block.data.type.Beehive data)) return null;
        BlockFace facing = data.getFacing();
        int honey = data.getHoneyLevel(), maximum = data.getMaximumHoneyLevel();
        Component text = Component.text(beehive.getEntityCount() + "/" + beehive.getMaxEntities() + " bees", NamedTextColor.YELLOW)
                .append(Component.text(" · ", NamedTextColor.GRAY))
                .append(Component.text("Honey " + honey + "/" + maximum, NamedTextColor.GOLD));
        if (maximum > 0 && honey == maximum) {
            text = text.append(Component.newline()).append(beehive.isSedated()
                    ? Component.text("Smoke detected", NamedTextColor.GREEN)
                    : Component.text("No smoke", NamedTextColor.RED));
        }
        Location loc = new Location(base.getWorld(),
                base.getX() + .5 + facing.getModX() * FRONT_OFFSET,
                base.getY() + .55,
                base.getZ() + .5 + facing.getModZ() * FRONT_OFFSET,
                FurnaceLabels.yawFor(facing), 0f);
        return new Snapshot(text, loc, Display.Billboard.FIXED, null, null);
    }

    private static Snapshot lecternSnapshot(Lectern lectern, Location base) {
        ItemStack book = PacketHolograms.tooltipItem(lectern.getInventory().getItem(0));
        if (book == null || book.isEmpty()) return null;
        int page = lectern.getPage() + 1;
        int pages = book.getItemMeta() instanceof WritableBookMeta meta ? meta.getPageCount() : 0;
        String progress = pages > 0 ? page + "/" + pages : Integer.toString(page);
        Component text = book.effectiveName().append(Component.text(" · p." + progress, NamedTextColor.GRAY));
        return new Snapshot(text, base.clone().add(.5, 1.25, .5), Display.Billboard.CENTER, null, null);
    }

    @Override
    boolean refreshBlock(BlockViewers nearby, BlockHolograms tracked, BlockState state) {
        if (!isSupported(state)) return false;
        update(nearby, tracked, state);
        return true;
    }

    private void update(BlockViewers nearby, BlockHolograms tracked, BlockState state) {
        Location base = tracked.blockLocation;
        Snapshot snap = snapshot(state, base);
        if (snap == null) {
            tracked.destroyAll();
            return;
        }
        BlockFace frontFacing = state instanceof Beehive && state.getBlockData() instanceof Directional dir
                ? dir.getFacing() : null;
        Map<UUID, Player> viewers = nearby.select(base, snap.textLoc(), frontFacing);
        if (viewers.isEmpty()) {
            tracked.destroyAll();
            return;
        }
        tracked.begin(nearby, viewers, snap.billboard());
        tracked.text(viewers, 0, snap.text(), snap.textLoc(), TEXT_SCALE);
        tracked.item(viewers, 1, snap.item(), snap.itemLoc(), DISC_SCALE);
        tracked.finish(viewers);
    }
}
