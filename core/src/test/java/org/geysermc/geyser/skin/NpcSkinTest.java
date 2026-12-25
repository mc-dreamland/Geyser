package org.geysermc.geyser.skin;

import org.cloudburstmc.protocol.bedrock.codec.v819.Bedrock_v819;
import org.cloudburstmc.protocol.bedrock.codec.v860.Bedrock_v860;
import org.cloudburstmc.protocol.bedrock.codec.v898.Bedrock_v898;
import org.cloudburstmc.protocol.bedrock.data.skin.ImageData;
import org.cloudburstmc.protocol.bedrock.data.skin.SerializedSkin;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ConfirmSkinPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.geysermc.geyser.entity.type.player.MannequinEntity;
import org.geysermc.geyser.entity.type.player.PlayerEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.geyser.util.PlayerListUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class NpcSkinTest {
    private final UUID id = new UUID(1, 2);
    private final List<BedrockPacket> sent = new ArrayList<>();
    private final List<Runnable> scheduled = new ArrayList<>();

    private GeyserSession session(int protocol) {
        var session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        var cache = new EntityCache(session);
        when(session.protocolVersion()).thenReturn(protocol);
        when(session.getEntityCache()).thenReturn(cache);
        when(session.isClosed()).thenReturn(false);
        when(session.getUpstream().isClosed()).thenReturn(false);
        doAnswer(call -> sent.add(call.getArgument(0))).when(session).sendUpstreamPacket(any());
        doAnswer(call -> {
            scheduled.add(call.getArgument(0));
            return null;
        }).when(session).scheduleInEventLoop(any(), anyLong(), any());
        return session;
    }

    private PlayerListPacket.Entry entry(String skinId) {
        var entry = new PlayerListPacket.Entry(id);
        entry.setSkin(SerializedSkin.builder().skinId(skinId).skinData(ImageData.of(new byte[64 * 64 * 4])).build());
        return entry;
    }

    private void apply(GeyserSession session, PlayerListPacket.Entry entry) {
        PlayerListUtils.sendPlayerListAddAndConfirmSkinInEventLoop(session, entry);
        PlayerListUtils.scheduleTemporaryEntryRemoval(session, entry);
    }

    private List<String> sentTypes() {
        return sent.stream().map(packet -> packet instanceof PlayerListPacket list ? list.getAction().name()
            : packet instanceof ConfirmSkinPacket ? "CONFIRM" : packet.getClass().getSimpleName()).toList();
    }

    private static final int V819 = 819;
    private static final int V860 = 860;
    private static final int V898 = 898;

    @ParameterizedTest
    @ValueSource(ints = {V819, V860, V898})
    void unlistedSkinIsConfirmedBeforeRemoval(int protocol) {
        assertEquals(List.of(V819, V860, V898), List.of(Bedrock_v819.CODEC.getProtocolVersion(),
            Bedrock_v860.CODEC.getProtocolVersion(), Bedrock_v898.CODEC.getProtocolVersion()));
        var session = session(protocol);
        apply(session, entry("a"));
        assertEquals(List.of("ADD", "CONFIRM"), sentTypes());
        scheduled.get(0).run();
        assertEquals(List.of("ADD", "CONFIRM", "REMOVE"), sentTypes());

        // The same skin must be sent again once the entry was removed
        apply(session, entry("a"));
        assertEquals(List.of("ADD", "CONFIRM", "REMOVE", "ADD", "CONFIRM"), sentTypes());
    }

    @Test
    void outdatedRemovalKeepsNewerEntry() {
        var session = session(V898);
        apply(session, entry("a"));
        apply(session, entry("b"));
        scheduled.get(0).run();
        assertEquals(List.of("ADD", "CONFIRM", "ADD", "CONFIRM"), sentTypes());
        scheduled.get(1).run();
        assertEquals("REMOVE", sentTypes().get(4));
    }

    @Test
    void entryIsKeptWhenPlayerBecomesListed() {
        var session = session(V898);
        var npc = mock(PlayerEntity.class);
        when(npc.getUuid()).thenReturn(id);
        session.getEntityCache().addPlayerEntity(npc);
        apply(session, entry("a"));
        when(npc.isListed()).thenReturn(true);
        scheduled.get(0).run();
        assertEquals(List.of("ADD", "CONFIRM"), sentTypes());
    }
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
