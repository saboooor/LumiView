package io.github.saboooor.lumiview;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlanOrientationTest {
    @ParameterizedTest
    @CsvSource({"right,-5,7", "rotate,-5,7", "left,5,-7", "half,-7,-5", "x,-7,5", "mirror,-7,5", "z,7,-5"})
    void turnsAroundTheAnchorWithoutChangingHeightsOrInputs(String action, int x, int z) {
        var origin = new Location(null, -8, -50, 19);
        var point = new Location(null, -1, 318, 24);
        var turn = PlanOrientation.from(action);
        assertEquals(new Location(null, -8 + x, 318, 19 + z), turn.apply(origin, point));
        assertEquals(new Location(null, -8, -50, 19), origin);
        assertEquals(new Location(null, -1, 318, 24), point);
    }

    @Test
    void fourQuarterTurnsAndDoubleReflectionsAreExactEvenAcrossTheWorld() {
        var origin = new Location(null, 29_999_983, -64, -29_999_984);
        var end = new Location(null, -29_999_984, 80, 29_999_983);
        for (var turn : PlanOrientation.values()) {
            var twice = turn.apply(origin, turn.apply(origin, end));
            if (turn == PlanOrientation.LEFT || turn == PlanOrientation.RIGHT) {
                assertEquals(PlanOrientation.HALF.apply(origin, end), twice);
                assertEquals(end, turn.apply(origin, turn.apply(origin, twice)));
            } else {
                assertEquals(end, twice);
            }
        }
    }
}
