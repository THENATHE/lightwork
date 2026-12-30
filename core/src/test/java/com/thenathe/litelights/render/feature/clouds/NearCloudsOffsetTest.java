package com.thenathe.litelights.render.feature.clouds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.thenathe.litelights.render.feature.clouds.NearClouds.Offset;
import com.thenathe.litelights.render.feature.clouds.NearClouds.Place;
import org.junit.jupiter.api.Test;

class NearCloudsOffsetTest {
    @Test
    void skiesOnOneWindLieOverEachOtherWhereverTheCameraGoes() {
        assertEquals(Offset.NONE, Offset.between(at(100.0, 20.0, -50.0), at(100.0, 20.0, -50.0)));
        assertEquals(Offset.NONE, Offset.between(at(9100.0, -3.0, 750.0), at(9100.0, -3.0, 750.0)));
        assertEquals(Offset.NONE, Offset.between(at(100.0, 20.0, -50.0), null));
    }

    @Test
    void theOffsetFollowsTheSkyThatDriftsAway() {
        Offset first = Offset.between(at(100.0, 20.0, -50.0), at(140.0, 20.0, -50.0));
        Offset later = Offset.between(at(100.0, 20.0, -50.0), at(180.0, 20.0, -90.0));
        assertNotEquals(Offset.NONE, first);
        assertNotEquals(first, later, "the window of the sky before has to be filled again");
        assertEquals(2L * first.x(), later.x());
        assertEquals(-first.x(), later.z());
        assertEquals(0, later.step());
    }

    private static Place at(double cloudX, double overFloor, double cloudZ) {
        return new Place(null, cloudX, overFloor, cloudZ);
    }
}
