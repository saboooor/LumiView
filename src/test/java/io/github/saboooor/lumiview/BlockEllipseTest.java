package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayDeque;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class BlockEllipseTest {
    private record Cell(int x, int y) {}

    @Test
    void domeColumnsMatchTheHalfEllipsoidForEveryFootprint() {
        for (int width = 3; width <= 31; width++) {
            for (int depth = 3; depth <= 31; depth++) {
                var dome = new BlockDome(new BlockEllipse(width, depth));
                int[] columns = dome.columns();
                double radius = Math.min(width, depth) / 2.0;
                for (int x = -1; x <= width; x++) {
                    for (int z = -1; z <= depth; z++) {
                        double rx = (2.0 * x + 1 - width) / width;
                        double rz = (2.0 * z + 1 - depth) / depth;
                        int levels = 0;
                        while (Math.hypot(Math.hypot(rx, rz), levels / radius) <= 1 + 1e-12) levels++;
                        assertEquals(levels, columns[(x + 1) * (depth + 2) + z + 1]);
                    }
                }
            }
        }
    }

    @Test
    void everyAllowedShapeHasOneConnectedSymmetricRimReachingAllFourSides() {
        for (int width = 3; width <= 31; width++) {
            for (int height = 3; height <= 31; height++) {
                var shape = new BlockEllipse(width, height);
                var rim = new HashSet<Cell>();
                for (int x = 0; x < width; x++) {
                    for (int y = 0; y < height; y++) {
                        if (shape.inside(x, y) && !shape.interior(x, y)) rim.add(new Cell(x, y));
                    }
                }
                assertTrue(rim.size() <= 86);
                var start = new Cell(0, height / 2);
                assertTrue(rim.contains(start));
                assertTrue(rim.contains(new Cell(width / 2, 0)));
                for (var p : rim) {
                    assertTrue(rim.contains(new Cell(width - 1 - p.x, p.y)));
                    assertTrue(rim.contains(new Cell(p.x, height - 1 - p.y)));
                }

                var visit = new ArrayDeque<Cell>();
                rim.remove(start);
                visit.add(start);
                while (!visit.isEmpty()) {
                    Cell p = visit.remove();
                    for (int u = p.x - 1; u <= p.x + 1; u++) {
                        for (int v = p.y - 1; v <= p.y + 1; v++) {
                            Cell next = new Cell(u, v);
                            if (rim.remove(next)) visit.add(next);
                        }
                    }
                }
                assertTrue(rim.isEmpty(), shape.toString());
            }
        }
    }
}
