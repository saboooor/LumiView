package io.github.saboooor.lumiview;

import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrewingStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.ItemStack;

/** Client-side item previews and brewing progress holograms for brewing stands. */
final class BrewingStandLabels extends BlockLabels {
    static final double RANGE = 12;
    private static final int ITEM_SLOTS = 5;
    static final float BOTTLE_SCALE = .22f;
    static final float INGREDIENT_SCALE = .24f;
    static final float FUEL_SCALE = .18f;
    private static final Component NO_FUEL = Component.text("Add blaze powder", NamedTextColor.GOLD);
    static final float PROGRESS_SCALE = .22f;
    private static final ProgressBar PROGRESS = new ProgressBar(NamedTextColor.AQUA);

    BrewingStandLabels() { this(PacketHolograms.INSTANCE); }

    BrewingStandLabels(PacketHolograms.Sender sender) { super(sender, RANGE, ITEM_SLOTS + 1); }

    static Component progressBar(BrewingStand stand) {
        int remaining = stand.getBrewingTime();
        int total = stand.getRecipeBrewTime();
        return remaining <= 0 ? null : PROGRESS.at(total - remaining, total);
    }

    static Location slotLocation(Location base, int slot) {
        return switch (slot) {
            case 0 -> base.clone().add(.5 - .22, .42, .5 + .12);
            case 1 -> base.clone().add(.5, .42, .5 - .24);
            case 2 -> base.clone().add(.5 + .22, .42, .5 + .12);
            case 3 -> base.clone().add(.5, .96, .5);
            default -> base.clone().add(.5 + .26, .72, .5);
        };
    }

    private static float slotScale(int slot) {
        return switch (slot) {
            case 3 -> INGREDIENT_SCALE;
            case 4 -> FUEL_SCALE;
            default -> BOTTLE_SCALE;
        };
    }

    @Override
    boolean refreshBlock(BlockViewers nearby, BlockHolograms tracked, BlockState state) {
        if (!(state instanceof BrewingStand stand)) return false;
        update(nearby, tracked, stand);
        return true;
    }

    private void update(BlockViewers nearby, BlockHolograms tracked, BrewingStand stand) {
        Location base = tracked.blockLocation;
        Map<UUID, Player> viewers = nearby.select(base, base.clone().add(.5, .6, .5), null);
        if (viewers.isEmpty()) {
            tracked.destroyAll();
            return;
        }
        if (!LumiViewPlugin.safeToPreview(stand)) {
            tracked.destroyAll();
            return;
        }
        BrewerInventory inv = stand.getInventory();
        ItemStack[] desiredItems = new ItemStack[ITEM_SLOTS];
        boolean any = false;
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && !item.isEmpty()) {
                desiredItems[i] = item;
                any = true;
            }
        }
        Component desiredProgress = progressBar(stand);
        // Fuel is consumed into a reserve. An empty powder slot alone does not mean the stand is out.
        if (desiredProgress == null && desiredItems[3] != null && desiredItems[4] == null
                && (desiredItems[0] != null || desiredItems[1] != null || desiredItems[2] != null)
                && stand.getFuelLevel() <= 0 && stand.getBrewingTime() <= 0) {
            desiredProgress = NO_FUEL;
        }
        if (!any && desiredProgress == null) {
            tracked.destroyAll();
            return;
        }

        tracked.begin(nearby, viewers, Display.Billboard.CENTER);
        for (int i = 0; i < ITEM_SLOTS; i++) {
            Location location = desiredItems[i] == null ? null : slotLocation(base, i);
            tracked.item(viewers, i, desiredItems[i], location, slotScale(i));
        }
        Location progressLocation = desiredProgress == null ? null : base.clone().add(.5, 1.18, .5);
        tracked.text(viewers, ITEM_SLOTS, desiredProgress, progressLocation, PROGRESS_SCALE);
        tracked.finish(viewers);
    }
}
