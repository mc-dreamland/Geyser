package org.geysermc.geyser.inventory.click;

import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.text.GeyserLocale;
import org.geysermc.geyser.inventory.LecternContainer;
import org.geysermc.geyser.translator.inventory.LecternInventoryTranslator;
import org.geysermc.geyser.translator.inventory.StonecutterInventoryTranslator;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.Inventory;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.inventory.InventoryTranslator;
import org.geysermc.geyser.util.InventoryUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class QuickMoveTest {
    @org.junit.jupiter.api.BeforeAll
    static void initializeTranslators() {
        var geyser = mock(GeyserImpl.class, RETURNS_DEEP_STUBS);
        when(geyser.getBootstrap().getResourceOrThrow(anyString()))
                .thenAnswer(call -> QuickMoveTest.class.getClassLoader().getResourceAsStream(call.getArgument(0)));
        try (var impl = mockStatic(GeyserImpl.class); var locale = mockStatic(GeyserLocale.class)) {
            impl.when(GeyserImpl::getInstance).thenReturn(geyser);
            locale.when(() -> GeyserLocale.getLocaleStringLog(anyString())).thenReturn("inventory");
            if (!Registries.BLOCK_ENTITIES.loaded()) {
                Registries.BLOCK_ENTITIES.load();
            }
            new StonecutterInventoryTranslator();
        }
    }

    @Test
    void pageBeforeBookIsRememberedForTheCorrectContainer() {
        var translator = new LecternInventoryTranslator();
        var container = mock(LecternContainer.class);
        translator.updateProperty(mock(GeyserSession.class), container, 0, 8);
        verify(container).setCurrentBedrockPage(4);
        verify(container, never()).setBlockEntityTag(any());
    }

    @Test
    void fillsExistingHotbarStackBeforeEmptyInventorySlot() {
        GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        Inventory inventory = mock(Inventory.class);
        InventoryTranslator<?> translator = new StonecutterInventoryTranslator();
        when(inventory.getSize()).thenReturn(38);
        when(inventory.getOffsetForHotbar(0)).thenReturn(29);
        when(inventory.getItem(anyInt())).thenReturn(GeyserItemStack.EMPTY);
        when(session.getPlayerInventory().getCursor()).thenReturn(GeyserItemStack.EMPTY);
        GeyserItemStack source = stack(9);
        GeyserItemStack partial = stack(62);
        when(inventory.getItem(0)).thenReturn(source);
        when(inventory.getItem(30)).thenReturn(partial);
        try (var utils = mockStatic(InventoryUtils.class)) {
            utils.when(() -> InventoryUtils.canStack(partial, source)).thenReturn(true);
            var plan = new ClickPlan(session, translator, inventory);
            plan.add(Click.LEFT_SHIFT, 0);
            assertEquals(64, plan.getItem(30).getAmount());
            assertEquals(7, plan.getItem(2).getAmount());
            assertEquals(0, plan.getItem(0).getAmount());
        }
    }

    private static GeyserItemStack stack(int count) {
        GeyserItemStack item = spy(GeyserItemStack.of(null, 1, count));
        doReturn(64).when(item).getMaxStackSize();
        doReturn(item).when(item).copy();
        return item;
    }
}
