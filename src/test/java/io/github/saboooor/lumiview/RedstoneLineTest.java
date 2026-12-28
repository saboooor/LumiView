package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RedstoneLineTest {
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
