package io.github.saboooor.lumiview;

import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;

/** Client-side item previews and stack counts anchored flat against furnace front faces. */
final class FurnaceLabels extends BlockLabels {
    static final double RANGE = 12;
    static final float ITEM_SCALE = .20f;
    static final float COUNT_SCALE = .20f;
    static final float PROGRESS_SCALE = .18f;
    private static final ProgressBar PROGRESS = new ProgressBar(NamedTextColor.GOLD);
    private static final Component[] COUNTS = IntStream.rangeClosed(0, 64)
            .mapToObj(FurnaceLabels::formatCount).toArray(Component[]::new);
    static final double FRONT_ITEM_OFFSET = .52;
    static final double FRONT_TEXT_OFFSET = .54;
    static final double INPUT_SIDE_OFFSET = -.22;
    static final double OUTPUT_SIDE_OFFSET = .20;
    static final double FUEL_SIDE_OFFSET = 0.0;
    static final double COUNT_SIDE_OFFSET = .11;
    static final float COUNT_Y_OFFSET = -.04f;
    private static final Component NO_FUEL = Component.text("No fuel", NamedTextColor.RED);
    private static final Component FULL_OUTPUT = Component.text("Full →", NamedTextColor.GOLD);

    // Two displays per inventory slot (item and count), then the status line.
    private static final int STATUS = 6;

    record Layout(float topY, float bottomY) {}

    FurnaceLabels() { this(PacketHolograms.INSTANCE); }

    FurnaceLabels(PacketHolograms.Sender sender) { super(sender, RANGE, STATUS + 1); }

    static Layout layout(Material type) {
        return switch (type) {
            case BLAST_FURNACE -> new Layout(.60f, .22f);
            case SMOKER -> new Layout(.56f, .22f);
            default -> new Layout(.66f, .19f);
        };
    }

    static float yawFor(BlockFace facing) {
        return switch (facing) {
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }

    static Component countText(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        int amount = stack.getAmount();
        if (amount <= 1) return null;
        return amount < COUNTS.length ? COUNTS[amount] : formatCount(amount);
    }

    private static Component formatCount(int amount) {
        return Component.text("×" + amount, NamedTextColor.WHITE);
    }

    static Component progressBar(Furnace furnace) {
        int cook = furnace.getCookTime();
        return cook <= 0 ? null : PROGRESS.at(cook, furnace.getCookTimeTotal());
    }

    private static ItemStack present(ItemStack stack) {
        return stack != null && !stack.isEmpty() ? stack : null;
    }

    static Component status(Furnace furnace, FurnaceInventory inventory, ItemStack input, ItemStack output, ItemStack fuel) {
        Component progress = progressBar(furnace);
        if (progress != null || input == null) return progress;
        if (output != null) {
            int limit = Math.min(output.getMaxStackSize(), inventory.getMaxStackSize());
            if (limit > 0 && output.getAmount() >= limit) return FULL_OUTPUT;
        }
        // The last fuel item can still be burning after its slot empties.
        return fuel == null && furnace.getBurnTime() == 0 ? NO_FUEL : null;
    }

    @Override
    boolean refreshBlock(BlockViewers nearby, BlockHolograms tracked, BlockState state) {
        if (!(state instanceof Furnace furnace)
                || !(furnace.getBlockData() instanceof org.bukkit.block.data.type.Furnace data)) return false;
        update(nearby, tracked, furnace, data.getFacing());
        return true;
    }

    private void update(BlockViewers nearby, BlockHolograms tracked, Furnace furnace, BlockFace facing) {
        Location base = tracked.blockLocation;
        Layout layout = layout(furnace.getType());
        float yaw = yawFor(facing);
        int rightX = facing.getModZ();
        int rightZ = -facing.getModX();
        double frontX = base.getX() + .5 + facing.getModX() * FRONT_TEXT_OFFSET;
        double frontZ = base.getZ() + .5 + facing.getModZ() * FRONT_TEXT_OFFSET;

        Location center = new Location(base.getWorld(), frontX, base.getY() + layout.topY(), frontZ, yaw, 0f);
        Map<UUID, Player> viewers = nearby.select(base, center, facing);
        if (viewers.isEmpty()) {
            tracked.destroyAll();
            return;
        }
        if (!LumiViewPlugin.safeToPreview(furnace)) {
            tracked.destroyAll();
            return;
        }
        FurnaceInventory inv = furnace.getInventory();
        ItemStack inputItem = present(inv.getSmelting());
        ItemStack outputItem = present(inv.getResult());
        ItemStack fuelItem = present(inv.getFuel());
        if (inputItem == null && outputItem == null && fuelItem == null) {
            tracked.destroyAll();
            return;
        }

        tracked.begin(nearby, viewers, Display.Billboard.FIXED);
        syncSlot(viewers, tracked, 0, inputItem, base, facing, rightX, rightZ, INPUT_SIDE_OFFSET, layout.topY(), yaw);
        syncSlot(viewers, tracked, 1, outputItem, base, facing, rightX, rightZ, OUTPUT_SIDE_OFFSET, layout.topY(), yaw);
        syncSlot(viewers, tracked, 2, fuelItem, base, facing, rightX, rightZ, FUEL_SIDE_OFFSET, layout.bottomY(), yaw);
        tracked.text(viewers, STATUS, status(furnace, inv, inputItem, outputItem, fuelItem), center, PROGRESS_SCALE);
        tracked.finish(viewers);
    }

    private static Location faceLocation(Location base, BlockFace facing, int rightX, int rightZ,
            double frontOffset, double sideOffset, float yOffset, float yaw) {
        return new Location(base.getWorld(),
                base.getX() + .5 + facing.getModX() * frontOffset + rightX * sideOffset,
                base.getY() + yOffset,
                base.getZ() + .5 + facing.getModZ() * frontOffset + rightZ * sideOffset,
                yaw, 0f);
    }

    private static void syncSlot(Map<UUID, Player> viewers, BlockHolograms tracked, int slot, ItemStack item,
            Location base, BlockFace facing, int rightX, int rightZ, double sideOffset, float yOffset, float yaw) {
        Location itemLocation = item == null ? null
                : faceLocation(base, facing, rightX, rightZ, FRONT_ITEM_OFFSET, sideOffset, yOffset, yaw);
        tracked.item(viewers, slot * 2, item, itemLocation, ITEM_SCALE);
        Component count = countText(item);
        Location countLocation = count == null ? null
                : faceLocation(base, facing, rightX, rightZ, FRONT_TEXT_OFFSET, sideOffset + COUNT_SIDE_OFFSET,
                        yOffset + COUNT_Y_OFFSET, yaw);
        tracked.text(viewers, slot * 2 + 1, count, countLocation, COUNT_SCALE);
    }
}
