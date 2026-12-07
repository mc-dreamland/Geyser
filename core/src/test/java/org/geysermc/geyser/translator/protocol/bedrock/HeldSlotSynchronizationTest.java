/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.translator.protocol.bedrock;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.MobEquipmentPacket;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BookEditCache;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HeldSlotSynchronizationTest {
    @Test
    void normalTransactionDoesNotChangeHeldSlot() {
        GeyserSession session = mock(GeyserSession.class);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(session.getPlayerInventory()).thenReturn(inventory);
        when(session.getBookEditCache()).thenReturn(mock(BookEditCache.class));
        when(inventory.getHeldItemSlot()).thenReturn(0);

        InventoryTransactionPacket packet = new InventoryTransactionPacket();
        packet.setTransactionType(InventoryTransactionType.NORMAL);
        packet.setHotbarSlot(2);

        new BedrockInventoryTransactionTranslator().translate(session, packet);

        verify(session, never()).switchHeldSlot(anyInt());
    }

    @Test
    void releaseSynchronizesSelectedSlot() {
        GeyserSession session = mock(GeyserSession.class);
        when(session.getBookEditCache()).thenReturn(mock(BookEditCache.class));
        InventoryTransactionPacket packet = new InventoryTransactionPacket();
        packet.setTransactionType(InventoryTransactionType.ITEM_RELEASE);
        packet.setActionType(1);
        packet.setHotbarSlot(2);
        new BedrockInventoryTransactionTranslator().translate(session, packet);
        verify(session).switchHeldSlot(2);
    }

    @Test
    void equipmentPacketDelegatesInventorySlotSwitch() {
        GeyserSession session = mock(GeyserSession.class);
        MobEquipmentPacket packet = new MobEquipmentPacket();
        packet.setContainerId(ContainerId.INVENTORY);
        packet.setHotbarSlot(3);

        new BedrockMobEquipmentTranslator().translate(session, packet);

        verify(session).switchHeldSlot(3);
    }
}
