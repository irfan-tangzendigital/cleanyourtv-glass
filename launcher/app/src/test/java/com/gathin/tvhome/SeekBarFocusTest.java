package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Seek bar D-pad: focused left/right move focus; OK arms scrub; OK/Back leave it. */
public class SeekBarFocusTest {

    @Test
    public void leftRightWhileFocusedMoveFocusAndDoNotSeek() {
        SeekBarFocus bar = new SeekBarFocus();
        assertEquals(SeekBarFocus.MOVE_LEFT, bar.onKey(SeekBarFocus.KEY_LEFT, true));
        assertEquals(SeekBarFocus.MOVE_RIGHT, bar.onKey(SeekBarFocus.KEY_RIGHT, true));
        assertFalse(bar.scrub);
    }

    @Test
    public void okEntersScrubThenLeftRightSeekAndOkOrBackExit() {
        SeekBarFocus bar = new SeekBarFocus();
        assertEquals(SeekBarFocus.ENTER_SCRUB, bar.onKey(SeekBarFocus.KEY_OK, true));
        assertTrue(bar.scrub);
        assertEquals(SeekBarFocus.CONSUME, bar.onKey(SeekBarFocus.KEY_OK, false));
        assertEquals(SeekBarFocus.SEEK_LEFT, bar.onKey(SeekBarFocus.KEY_LEFT, true));
        assertEquals(SeekBarFocus.CONSUME, bar.onKey(SeekBarFocus.KEY_LEFT, false));
        assertEquals(SeekBarFocus.SEEK_RIGHT, bar.onKey(SeekBarFocus.KEY_RIGHT, true));
        assertEquals(SeekBarFocus.SEEK_RIGHT, bar.onKey(SeekBarFocus.KEY_RIGHT, true));
        assertTrue(bar.scrub);
        assertEquals(SeekBarFocus.EXIT_SCRUB, bar.onKey(SeekBarFocus.KEY_OK, true));
        assertFalse(bar.scrub);
        bar.onKey(SeekBarFocus.KEY_OK, true);
        assertTrue(bar.scrub);
        assertEquals(SeekBarFocus.EXIT_SCRUB, bar.onKey(SeekBarFocus.KEY_BACK, true));
        assertFalse(bar.scrub);
        assertEquals(SeekBarFocus.PASS, bar.onKey(SeekBarFocus.KEY_BACK, true));
    }

    @Test
    public void enterAndEscapeMatchOkAndBack() {
        SeekBarFocus bar = new SeekBarFocus();
        assertEquals(SeekBarFocus.ENTER_SCRUB, bar.onKey(SeekBarFocus.KEY_ENTER, true));
        assertEquals(SeekBarFocus.EXIT_SCRUB, bar.onKey(SeekBarFocus.KEY_ESCAPE, true));
        assertFalse(bar.scrub);
        assertEquals(SeekBarFocus.ENTER_SCRUB, bar.onKey(SeekBarFocus.KEY_NUMPAD_ENTER, true));
        assertTrue(bar.scrub);
    }
}
