package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ScaffoldWalkTest {
    @Test
    void noDeckBlockIsOverSixStepsFromATowerAndBothEndsAreClimbable() {
        for (int length = 1; length <= 1024; length++) {
            var walk = new ScaffoldWalk(length, 5);
            var row = walk.towers();
            assertEquals(0, row.offset(0));
            assertEquals(length - 1, row.offset(row.posts() - 1));
            for (int index = 1; index < row.posts(); index++) {
                long start = row.offset(index - 1), end = row.offset(index);
                assertTrue(end > start);
                for (long i = start; i <= end; i++) assertTrue(Math.min(i - start, end - i) <= 6);
            }
            assertTrue(row.posts() < 3 || (row.posts() - 2) * 13 < length - 1);
            assertEquals(row.posts() * 5 + length - row.posts(), walk.blocks());
            assertEquals(length, new ScaffoldWalk(length, 1).blocks());
        }
    }

    @Test
    void tallWalkwaysAcrossTheFullCoordinateRangeUseLongCounts() {
        long length = 1L << 32;
        var walk = new ScaffoldWalk(length, 64);
        var row = walk.towers();
        assertEquals(length - 1, row.offset(row.posts() - 1));
        assertEquals(length + 63L * row.posts(), walk.blocks());
        assertTrue(walk.blocks() > Integer.MAX_VALUE);
    }
}
