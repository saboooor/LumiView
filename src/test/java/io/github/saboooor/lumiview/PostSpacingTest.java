package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PostSpacingTest {
    @Test
    void everyPostRoundsToTheClosestBlockAndAdjacentGapsDifferByAtMostOne() {
        for (int posts = 2; posts <= 64; posts++) {
            for (int length = posts; length <= 256; length++) check(length, posts);
            check(60_000_000L, posts);
            check(1L << 32, posts);
        }
    }

    private static void check(long length, int posts) {
        var row = new PostSpacing(length, posts);
        assertEquals(0, row.offset(0));
        assertEquals(length - 1, row.offset(posts - 1));
        long small = (length - 1) / (posts - 1);
        for (int i = 1; i < posts; i++) {
            long position = row.offset(i);
            long gap = position - row.offset(i - 1);
            assertTrue(gap == small || gap == small + 1);
            assertTrue(gap > 0);
            assertEquals(Math.round(i * (length - 1) / (posts - 1.0)), position);
        }
    }
}
