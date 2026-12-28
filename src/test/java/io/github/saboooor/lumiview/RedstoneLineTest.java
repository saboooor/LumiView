package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RedstoneLineTest {
    @Test
    void everyTurnAvoidsRepeatersAndUsesTheShortestPossibleDelay() {
        for (int length = 3; length <= 144; length++) {
            for (int turn = 2; turn < length; turn++) {
                var line = new RedstoneLine(length, turn);
                assertEquals(minimum(length, turn), line.repeaters(), "length " + length + ", turn " + turn);
                int signal = 15, placed = 0;
                boolean relay = false;
                for (int block = 2; block <= length; block++) {
                    if (placed < line.repeaters() && line.position(placed + 1) == block) {
                        assertTrue(block < length && block != turn);
                        relay = true;
                        placed++;
                    } else {
                        signal = relay ? 15 : signal - 1;
                        assertTrue(signal > 0);
                        relay = false;
                    }
                }
                assertEquals(placed, line.repeaters());
                assertEquals(signal, line.output());
            }
        }
    }

    // Try every legal preceding repeater independently of the planner's spacing formula.
    private static int minimum(int length, int turn) {
        int[] cost = new int[length];
        java.util.Arrays.fill(cost, length);
        cost[0] = 0;
        for (int slot = 2; slot < length; slot++) {
            if (slot == turn) continue;
            for (int previous = Math.max(0, slot - 16); previous < slot; previous++) {
                cost[slot] = Math.min(cost[slot], cost[previous] + 1);
            }
        }
        int best = length;
        for (int last = Math.max(0, length - 15); last < length; last++) best = Math.min(best, cost[last]);
        return best;
    }

    @Test
    void simulatesEveryPlannedBlockAndChecksThatRemovingOneRepeaterWouldBeImpossible() {
        for (int length = 1; length <= 512; length++) {
            var line = new RedstoneLine(length);
            long placed = 0;
            int signal = 15;
            boolean previousRepeater = false;
            for (int block = 2; block <= length; block++) {
                if (placed < line.repeaters() && block == line.position(placed + 1)) {
                    assertNotEquals(length, block);
                    placed++;
                    previousRepeater = true;
                } else {
                    signal = previousRepeater ? 15 : signal - 1;
                    assertTrue(signal > 0);
                    previousRepeater = false;
                }
            }
            assertEquals(line.repeaters(), placed);
            assertEquals(line.output(), signal);
            // One fewer repeater would leave at least one dust run longer than 15.
            if (placed > 0) assertTrue(length - (placed - 1) > placed * 15);
        }
    }
}
