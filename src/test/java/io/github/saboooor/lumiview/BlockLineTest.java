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
                    var moved = new long[3];
                    double last = 0;
                    for (int i = 0; i < forward.length; i++) {
                        assertArrayEquals(moved, BlockLine.crossings(lengths, i, true));
                        int axis = BlockLine.nextAxis(lengths, moved, true);
                        assertTrue(moved[axis] < lengths[axis]);
                        double crossing = (moved[axis] + .5) / lengths[axis];
                        assertTrue(crossing >= last);
                        last = crossing;
                        forward[i] = axis;
                        moved[axis]++;
                    }
                    assertArrayEquals(new long[]{x, y, z}, moved);
                    var reverse = new long[3];
                    for (int i = forward.length - 1; i >= 0; i--) {
                        assertArrayEquals(reverse, BlockLine.crossings(lengths, forward.length - 1 - i, false));
                        int axis = BlockLine.nextAxis(lengths, reverse, false);
                        assertEquals(forward[i], axis);
                        reverse[axis]++;
                    }
                }
            }
        }
    }

    @Test
    void jumpingNearTheFarEndAgreesWithWalkingBackwardsEvenAcrossTheIntegerRange() {
        long full = (long) Integer.MAX_VALUE - Integer.MIN_VALUE;
        for (long[] lengths : new long[][]{{full, full, full}, {full, full - 1, full / 2}, {full, 0, full - 3}}) {
            long steps = lengths[0] + lengths[1] + lengths[2];
            long[] fromEnd = new long[3];
            for (int i = 0; i <= 128; i++) {
                var jumped = BlockLine.crossings(lengths, steps - i, true);
                for (int axis = 0; axis < 3; axis++) {
                    assertEquals(lengths[axis] - fromEnd[axis], jumped[axis]);
                    long delta = lengths[axis];
                    assertEquals(delta + BlockLine.offset(-delta, i, full), BlockLine.offset(delta, full - i, full));
                    assertEquals(-delta + BlockLine.offset(delta, i, full), BlockLine.offset(-delta, full - i, full));
                }
                fromEnd[BlockLine.nextAxis(lengths, fromEnd, false)]++;
            }
        }
    }

    @Test
    void bothCornersMayReferToTheSameBlock() {
        assertEquals(0, BlockLine.offset(0, 0, 0));
    }
}
