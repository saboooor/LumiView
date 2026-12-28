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
    void aConnectedLineCrossesEveryFaceInOrderAndReversesAllTies() {
        for (int x = 0; x <= 20; x++) {
            for (int y = 0; y <= 20; y++) {
                for (int z = 0; z <= 20; z++) {
                    long[] lengths = {x, y, z};
                    var forward = new int[x + y + z];
                    var moved = new int[3];
                    double last = 0;
                    for (int i = 0; i < forward.length; i++) {
                        int axis = BlockLine.nextAxis(lengths, moved, true);
                        assertTrue(moved[axis] < lengths[axis]);
                        double crossing = (moved[axis] + .5) / lengths[axis];
                        assertTrue(crossing >= last);
                        last = crossing;
                        forward[i] = axis;
                        moved[axis]++;
                    }
                    assertArrayEquals(new int[]{x, y, z}, moved);
                    var reverse = new int[3];
                    for (int i = forward.length - 1; i >= 0; i--) {
                        int axis = BlockLine.nextAxis(lengths, reverse, false);
                        assertEquals(forward[i], axis);
                        reverse[axis]++;
                    }
                }
            }
        }
    }

    @Test
    void bothCornersMayReferToTheSameBlock() {
        assertEquals(0, BlockLine.offset(0, 0, 0));
    }
}
