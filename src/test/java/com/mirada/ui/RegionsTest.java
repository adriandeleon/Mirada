package com.mirada.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** ACC-06: which region Next Region and Previous Region move the focus to. */
class RegionsTest {

    @Test
    void theFocusCyclesThroughTheRegionsBothWays() {
        assertEquals(1, Regions.next(0, 1, 3));
        assertEquals(0, Regions.next(2, 1, 3), "past the last, the first");
        assertEquals(2, Regions.next(0, -1, 3), "before the first, the last");
    }

    @Test
    void withTheFocusInNoRegionItIsTakenToBeOnTheImage() {
        assertEquals(1, Regions.next(-1, 1, 3), "the image is where the keys act, so next is the panel");
        assertEquals(2, Regions.next(-1, -1, 3));
        assertEquals(0, Regions.next(-1, 1, 1), "the image alone: the image");
        assertEquals(-1, Regions.next(-1, 1, 0));
    }
}
