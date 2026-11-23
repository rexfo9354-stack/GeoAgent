package org.mag.common.sensitive;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MagSnMaskTest {

    @Test
    void keepsHeadAndTail() {
        assertEquals("UA****34", MagSnMask.mask("UAV-001234"));
    }

    @Test
    void hidesShortSerial() {
        assertEquals("****", MagSnMask.mask("UAV1"));
        assertNull(MagSnMask.mask(null));
    }
}
