package io.github.saboooor.lumiview;

import io.github.saboooor.lumiview.PlacedItems.Position;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;

/** Reuse unchanged records while writing a complete replacement placement file. */
final class PlacementWriter {
    private record Entry(PlacedStack stack, byte[] yaml) {}
    private Map<Position, Entry> saved = Map.of();

    // Keep the first live edit after a restart from having to serialize every display.
    void prepare(PlacementIndex placements) {
        saved = snapshot(placements);
    }

    private Map<Position, Entry> snapshot(PlacementIndex placements) {
        // PlacedStacks are immutable snapshots. Every edit replaces the stack at that position.
        var next = LinkedHashMap.<Position, Entry>newLinkedHashMap(saved.size() + 1);
        var data = new YamlConfiguration();
        placements.forEach((position, stack) -> {
            Entry old = saved.get(position);
            next.put(position, old != null && old.stack() == stack ? old : encode(data, position, stack));
        });
        return next;
    }

    void save(Path file, PlacementIndex placements) throws IOException {
        var next = snapshot(placements);
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try (var output = new BufferedOutputStream(Files.newOutputStream(temporary))) {
            int index = 0;
            for (Entry entry : next.values()) {
                // Only the numeric root key depends on iteration order.
                output.write(("'" + index++ + "':\n").getBytes(StandardCharsets.UTF_8));
                output.write(entry.yaml());
            }
        }
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
        saved = next;
    }

    private static Entry encode(YamlConfiguration data, Position position, PlacedStack stack) {
        data.set("world", position.world().toString());
        data.set("x", position.x());
        data.set("y", position.y());
        data.set("z", position.z());
        boolean singleBottle = !stack.rotatable() && stack.items().size() == 1;
        data.set("items", singleBottle ? null : stack.items());
        data.set("rotation", singleBottle ? null : stack.rotation());
        data.set("item", singleBottle ? stack.top() : null);
        return new Entry(stack, data.saveToString().indent(2).getBytes(StandardCharsets.UTF_8));
    }
}
