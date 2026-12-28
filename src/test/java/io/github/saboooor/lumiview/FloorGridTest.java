package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FloorGridTest {
    @ParameterizedTest
    @ValueSource(ints = {10, 14})
    void minimizesTheNumberOfTorchesThenTheDistanceToTheDarkestTile(int light) {
        for (int x = 1; x <= 40; x++) {
            for (int z = 1; z <= 40; z++) {
                var plan = FloorGrid.torches(x, z, light);
                int farthest = furthestTile(x, plan.across(), plan.stepX())
                        + furthestTile(z, plan.along(), plan.stepZ());
                assertEquals(farthest, plan.reach());
                assertTrue(farthest < light);
                // Any competing rectangular grid must cover at least one interval of each of these widths.
                for (int columns = 1; columns <= x; columns++) {
                    for (int rows = 1; rows <= z; rows++) {
                        if (columns * rows > plan.count()) break;
                        int reach = Math.ceilDiv(x, columns) / 2 + Math.ceilDiv(z, rows) / 2;
                        if (reach >= light) continue;
                        assertEquals(columns * rows, plan.count());
                        assertTrue(farthest <= reach);
                    }
                }
            }
        }
    }

    private static int furthestTile(int length, long count, int step) {
        int start = (int) ((length - 1 - (count - 1) * step) / 2);
        assertTrue(start >= 0 && start + (count - 1) * step < length);
        int max = 0;
        for (int tile = 0; tile < length; tile++) {
            int nearest = length;
            for (int i = 0; i < count; i++) nearest = Math.min(nearest, Math.abs(tile - (start + i * step)));
            max = Math.max(max, nearest);
        }
        return max;
    }
}
