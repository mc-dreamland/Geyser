package org.geysermc.geyser.translator.protocol.java.inventory;

import org.junit.jupiter.api.Test;

import static org.geysermc.geyser.translator.protocol.java.inventory.JavaSetPlayerInventoryTranslator.toMenuSlot;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JavaSetPlayerInventoryTranslatorTest {

    @Test
    void ignoresDirectBodyAndSaddleSlots() {
        assertEquals(-1, toMenuSlot(41));
        assertEquals(-1, toMenuSlot(42));
        assertEquals(-1, toMenuSlot(-1));
        assertEquals(-1, toMenuSlot(45));
    }

    @Test
    void preservesHotbarUpdatesThatMapToTheSameNumbers() {
        for (int slot = 0; slot <= 8; slot++) {
            assertEquals(36 + slot, toMenuSlot(slot));
        }
    }

    @Test
    void mainInventoryIsUnchanged() {
        for (int slot = 9; slot <= 35; slot++) {
            assertEquals(slot, toMenuSlot(slot));
        }
    }

    @Test
    void mapsArmorAndOffhandOutsideHotbar() {
        assertEquals(8, toMenuSlot(36));
        assertEquals(7, toMenuSlot(37));
        assertEquals(6, toMenuSlot(38));
        assertEquals(5, toMenuSlot(39));
        assertEquals(45, toMenuSlot(40));
    }
}
