package com.gathin.tvhome;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Move, drop, cancel, persist/restore, and an app removed. */
public class ReorderModelTest {

    private static final List<String> START = Arrays.asList("a", "b", "c", "d", "e", "f", "g");

    @Test
    public void moveShiftsOneSlotInTheRowAndBetweenRows() {
        ReorderModel m = new ReorderModel(START, 5);
        assertTrue(m.pickUp(2));
        assertEquals("c", m.carried());
        assertEquals(1, m.nudge(ReorderModel.LEFT));
        assertEquals(Arrays.asList("a", "c", "b", "d", "e", "f", "g"), m.keys());
        assertEquals(6, m.nudge(ReorderModel.DOWN));
        assertEquals(Arrays.asList("a", "b", "d", "e", "f", "g", "c"), m.keys());
    }

    @Test
    public void dropKeepsTheNewOrder() {
        ReorderModel m = new ReorderModel(START, 5);
        m.pickUp(0);
        m.nudge(ReorderModel.RIGHT);
        m.drop();
        assertFalse(m.carrying());
        assertNull(m.carried());
        assertEquals(Arrays.asList("b", "a", "c", "d", "e", "f", "g"), m.keys());
    }

    @Test
    public void cancelRestoresTheOrderFromPickUp() {
        ReorderModel m = new ReorderModel(START, 5);
        m.pickUp(4);
        m.nudge(ReorderModel.LEFT);
        m.nudge(ReorderModel.DOWN);
        assertTrue(m.cancel());
        assertFalse(m.carrying());
        assertEquals(START, m.keys());
        assertFalse(m.cancel());
    }

    @Test
    public void persistAndRestoreRoundTrip() {
        List<String> keys = Arrays.asList("c/.C", "a/.A", "b/.B");
        Order saved = new Order("dock", keys, 2);
        Order back = Order.decode(Order.encode(saved));
        assertEquals(keys, back.keys);
        assertEquals(2, back.docked);
        assertEquals(keys, ReorderModel.restore(back.keys, keys));
    }

    @Test
    public void aRemovedAppDropsOutAndANewInstallAppends() {
        List<String> saved = Arrays.asList("a", "gone", "b", "c");
        List<String> installed = Arrays.asList("c", "b", "a", "new");
        assertEquals(Arrays.asList("a", "b", "c", "new"), ReorderModel.restore(saved, installed));
    }

    @Test
    public void upFromTheFirstRowDoesNotMove() {
        ReorderModel m = new ReorderModel(START, 5);
        m.pickUp(1);
        assertEquals(1, m.nudge(ReorderModel.UP));
        assertEquals(START, m.keys());
    }
}
