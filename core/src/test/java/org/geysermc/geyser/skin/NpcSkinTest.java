package org.geysermc.geyser.skin;

import org.cloudburstmc.protocol.bedrock.codec.v819.Bedrock_v819;
import org.cloudburstmc.protocol.bedrock.codec.v860.Bedrock_v860;
import org.cloudburstmc.protocol.bedrock.codec.v898.Bedrock_v898;
import org.cloudburstmc.protocol.bedrock.data.skin.ImageData;
import org.cloudburstmc.protocol.bedrock.data.skin.SerializedSkin;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ConfirmSkinPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.skin.Cape;
import org.geysermc.geyser.api.skin.Skin;
import org.geysermc.geyser.api.skin.SkinData;
import org.geysermc.geyser.api.skin.SkinGeometry;
import org.geysermc.geyser.entity.type.player.PlayerEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.auth.AuthData;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.geyser.util.PlayerListUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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
            call.getArgument(0, Runnable.class).run();
            return null;
        }).when(session).ensureInEventLoop(any());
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
        when(npc.uuid()).thenReturn(id);
        session.getEntityCache().addPlayerEntity(npc);
        apply(session, entry("a"));
        when(npc.isListed()).thenReturn(true);
        scheduled.get(0).run();
        assertEquals(List.of("ADD", "CONFIRM"), sentTypes());
    }

    @ParameterizedTest
    @ValueSource(ints = {V819, V860, V898})
    void loginConfirmsLocalSkinAndOnlyRemovesNpc(int protocol) {
        var session = session(protocol);
        var self = session.getPlayerEntity();
        var javaId = new UUID(0, 123);
        var bedrockId = new UUID(3, 4);
        when(self.getUuid()).thenReturn(javaId);
        when(self.uuid()).thenReturn(javaId);
        when(self.getUsername()).thenReturn("Local");
        when(session.getAuthData()).thenReturn(new AuthData("Local", bedrockId, "123"));
        when(session.getClientData().getGameVersion()).thenReturn("1.21.130");

        var npc = mock(PlayerEntity.class);
        when(npc.getUuid()).thenReturn(id);
        when(npc.getUsername()).thenReturn("NPC");
        when(npc.isValid()).thenReturn(true);

        var pixels = new byte[64 * 64 * 4];
        pixels[0] = 42;
        var cape = new Cape("", "no-cape", new byte[0]);
        var geyser = mock(GeyserImpl.class);
        var bootstrap = mock(GeyserBootstrap.class);
        when(geyser.getBootstrap()).thenReturn(bootstrap);
        when(bootstrap.getResourceOrThrow(anyString())).thenAnswer(call ->
            NpcSkinTest.class.getClassLoader().getResourceAsStream(call.getArgument(0)));
        when(geyser.connectionByUuid(javaId)).thenReturn(session);

        try (var impl = mockStatic(GeyserImpl.class)) {
            impl.when(GeyserImpl::getInstance).thenReturn(geyser);
            SkinManager.sendSkinPacket(session, self, new SkinData(new Skin("local", pixels), cape, SkinGeometry.WIDE));
            SkinManager.sendSkinPacket(session, npc, new SkinData(new Skin("npc", new byte[pixels.length]), cape, SkinGeometry.WIDE));
            for (int i = 0; i < scheduled.size(); i++) {
                scheduled.get(i).run();
            }
        }

        assertEquals(List.of("ADD", "CONFIRM", "ADD", "CONFIRM", "REMOVE"), sentTypes());
        assertEquals(bedrockId, ((PlayerListPacket) sent.get(0)).getEntries().get(0).getUuid());
        var confirmed = ((ConfirmSkinPacket) sent.get(1)).getEntries().get(0);
        assertEquals(bedrockId, confirmed.getUuid());
        assertArrayEquals(pixels, confirmed.getSkin().getSkinData().getImage());
        assertEquals(id, ((ConfirmSkinPacket) sent.get(3)).getEntries().get(0).getUuid());
        assertEquals(id, ((PlayerListPacket) sent.get(4)).getEntries().get(0).getUuid());
    }

    @Test
    void skullEntryIsRemovedImmediately() {
        var skull = mock(org.geysermc.geyser.entity.type.player.SkullPlayerEntity.class);
        when(skull.uuid()).thenReturn(id);
        PlayerListUtils.sendSkinUsingPlayerList(session(V898), entry("skull"), skull, false);
        assertEquals(List.of("ADD", "REMOVE"), sentTypes());
        assertEquals(id, ((PlayerListPacket) sent.get(1)).getEntries().get(0).getUuid());
    }
}
