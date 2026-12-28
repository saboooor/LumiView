package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BlockLineTest {
    @Test
    void everyShortSlopeStaysWithinHalfABlockOfTheLineAndReversesExactly() {
        for (int steps = 1; steps <= 64; steps++) {
            for (int delta = -steps; delta <= steps; delta++) {
                long previous = 0;
                for (int i = 0; i <= steps; i++) {
                    long offset = BlockLine.offset(delta, i, steps);
                    assertEquals(Math.round((double) delta * i / steps), offset);
                    assertEquals(delta + BlockLine.offset(-delta, steps - i, steps), offset);
                    assertTrue(Math.abs(previous - offset) <= 1);
                    previous = offset;
                }
                assertEquals(delta, previous);
            }
        }
    }

    @Test
    void bothCornersMayReferToTheSameBlock() {
        assertEquals(0, BlockLine.offset(0, 0, 0));
    }
}
