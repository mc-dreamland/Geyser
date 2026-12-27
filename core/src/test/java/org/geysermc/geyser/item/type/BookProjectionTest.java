package org.geysermc.geyser.item.type;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BookProjectionTest {
    @Test
    void preservesWholeSurrogatePairsAtTheBedrockBoundary() {
        String prefix = "书".repeat(255);
        assertEquals(prefix, WrittenBookItem.boundedPageText(prefix + "\uD840\uDC00"));
        assertEquals(prefix + "页", WrittenBookItem.boundedPageText(prefix + "页尾"));
        String exact = "书".repeat(254) + "\uD840\uDC00";
        assertEquals(exact, WrittenBookItem.boundedPageText(exact));
    }
}
