package org.geysermc.geyser.skin;

import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.geysermc.geyser.entity.type.player.MannequinEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.PlayerListUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class NpcSkinTest {
    @Test
    void temporaryEntryIsRemovedButListedPlayerRemains() {
        var session = mock(GeyserSession.class);
        var npc = mock(MannequinEntity.class);
        var id = new UUID(1, 2);
        when(npc.getUuid()).thenReturn(id);
        var entry = new PlayerListPacket.Entry(id);
        PlayerListUtils.sendSkinUsingPlayerList(session, entry, npc, false);
        PlayerListUtils.sendSkinUsingPlayerList(session, entry, npc, true);
        var packets = ArgumentCaptor.forClass(PlayerListPacket.class);
        verify(session, times(3)).sendUpstreamPacket(packets.capture());
        var sent = packets.getAllValues();
        assertEquals(PlayerListPacket.Action.ADD, sent.get(0).getAction());
        assertEquals(PlayerListPacket.Action.REMOVE, sent.get(1).getAction());
        assertEquals(id, sent.get(1).getEntries().get(0).getUuid());
        assertEquals(PlayerListPacket.Action.ADD, sent.get(2).getAction());
    }
}
