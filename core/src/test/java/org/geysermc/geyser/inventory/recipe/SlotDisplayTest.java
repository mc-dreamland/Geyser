package org.geysermc.geyser.inventory.recipe;

import net.kyori.adventure.key.Key;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.registry.JavaRegistries;
import org.geysermc.geyser.session.cache.tags.Tag;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.CompositeSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.TagSlotDisplay;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class SlotDisplayTest {
    @Test
    void nestedCompositeUsesFirstItemInSessionTag() {
        GeyserMockContext.mockContext(this::checkComposite);
    }

    private void checkComposite() {
        var session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        var key = Key.key("planks");
        var tag = new TagSlotDisplay(key);
        var display = new CompositeSlotDisplay(List.of(new CompositeSlotDisplay(List.of(tag)), new ItemSlotDisplay(3)));
        when(session.getTagCache().getRaw(new Tag<>(JavaRegistries.ITEM, key))).thenReturn(new int[]{7, 9}, new int[0]);
        assertEquals(7, GeyserItemStack.from(session, display).getJavaId());
        assertTrue(GeyserItemStack.from(session, display).isEmpty());
        assertTrue(GeyserItemStack.from(null, tag).isEmpty());
        assertTrue(GeyserItemStack.from(session, new CompositeSlotDisplay(List.of())).isEmpty());
    }
}
