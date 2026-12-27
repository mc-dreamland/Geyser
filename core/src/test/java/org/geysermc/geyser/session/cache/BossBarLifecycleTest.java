package org.geysermc.geyser.session.cache;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BossEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerActionPacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.bedrock.entity.player.BedrockPlayerActionTranslator;
import org.geysermc.geyser.translator.protocol.java.entity.player.JavaPlayerPositionTranslator;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.geyser.util.ChunkUtils;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BossBarLifecycleTest {
    private static final UUID ID = new UUID(1, 2);
    private static final Vector3f SPAWN = Vector3f.from(12, 65, 24);
    private final GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
    private final EntityCache cache = new EntityCache(session);
    private final List<BedrockPacket> packets = new ArrayList<>();
    private final Queue<Runnable> responses = new ArrayDeque<>();
    private MockedStatic<MessageTranslator> messages;
    private boolean spawned;
    private Vector3f position = Vector3f.from(0, Short.MAX_VALUE, 0);

    @BeforeEach
    void setup() {
        messages = mockStatic(MessageTranslator.class);
        messages.when(() -> MessageTranslator.convertMessage(any(Component.class), eq("en_us")))
            .thenAnswer(call -> call.<TextComponent>getArgument(0).content());
        when(session.locale()).thenReturn("en_us");
        when(session.getEntityCache()).thenReturn(cache);
        doAnswer(call -> {
            responses.add(call.getArgument(0));
            return null;
        }).when(session).scheduleInEventLoop(any(Runnable.class), longThat(ms -> ms > 0), eq(java.util.concurrent.TimeUnit.MILLISECONDS));
        when(session.getCollisionManager().adjustPositionForBedrock(any())).thenAnswer(call -> call.getArgument(0));
        doCallRealMethod().when(session).setUnconfirmedTeleport(any());
        doCallRealMethod().when(session).confirmTeleport(any());
        when(session.isLoggedIn()).thenReturn(true);
        when(session.getUpstream().isInitialized()).thenReturn(true);
        when(session.isSpawned()).thenAnswer(call -> spawned);
        doAnswer(call -> { spawned = call.getArgument(0); return null; }).when(session).setSpawned(anyBoolean());
        SessionPlayerEntity player = mock(SessionPlayerEntity.class);
        when(session.getPlayerEntity()).thenReturn(player);
        when(player.getPosition()).thenAnswer(call -> position);
        when(player.position()).thenAnswer(call -> position);
        doAnswer(call -> { position = call.getArgument(0); return null; }).when(player).setPosition(any(Vector3f.class));
        doAnswer(call -> {
            BedrockPacket packet = call.getArgument(0);
            if (packet instanceof AddEntityPacket || packet instanceof BossEventPacket || packet instanceof RemoveEntityPacket) {
                packets.add(packet);
            }
            return null;
        }).when(session).sendUpstreamPacket(any());
    }

    @AfterEach
    void close() {
        messages.close();
    }

    private void add(long entityId) {
        cache.addBossBar(ID, new BossBar(session, entityId, Component.text("lobby"), 1f, 2, 1, 0));
    }

    private void spawn() {
        var packet = mock(ClientboundPlayerPositionPacket.class);
        when(packet.getPosition()).thenReturn(SPAWN.toDouble());
        when(packet.getDeltaMovement()).thenReturn(Vector3f.ZERO.toDouble());
        try (var ignored = mockStatic(ChunkUtils.class)) {
            new JavaPlayerPositionTranslator().translate(session, packet);
        }
    }

    private void confirmDimension() {
        var action = new PlayerActionPacket();
        action.setAction(PlayerActionType.DIMENSION_CHANGE_SUCCESS);
        new BedrockPlayerActionTranslator().translate(session, action);
    }

    private BossEventPacket assertCreated(long id) {
        assertEquals(2, packets.size());
        var actor = assertInstanceOf(AddEntityPacket.class, packets.get(0));
        assertEquals(id, actor.getUniqueEntityId());
        assertEquals(SPAWN.down(10), actor.getPosition());
        var create = assertInstanceOf(BossEventPacket.class, packets.get(1));
        assertEquals(BossEventPacket.Action.CREATE, create.getAction());
        assertEquals(id, create.getBossUniqueEntityId());
        return create;
    }

    @Test
    void firstJoinThenRejoinWithSameUuidAndLatestState() {
        when(session.getUpstream().isInitialized()).thenReturn(false);
        add(10);
        spawn();
        assertTrue(packets.isEmpty());
        when(session.getUpstream().isInitialized()).thenReturn(true);
        cache.updateBossBars();
        assertCreated(10);
        packets.clear();
        cache.removeAllBossBars();
        assertEquals(BossEventPacket.Action.REMOVE, ((BossEventPacket) packets.get(0)).getAction());
        assertEquals(10, ((RemoveEntityPacket) packets.get(1)).getUniqueEntityId());
        packets.clear();
        cache.beginBossBarDimensionChange();
        spawned = false;
        add(11);
        cache.getBossBar(ID).updateTitle(Component.text("arena"));
        cache.getBossBar(ID).updateColor(7);
        cache.getBossBar(ID).updateHealth(0.25f);
        spawn();
        assertTrue(packets.isEmpty());
        confirmDimension();
        confirmDimension();
        assertTrue(packets.isEmpty());
        session.confirmTeleport(SPAWN);
        assertTrue(packets.isEmpty());
        cache.getBossBar(ID).updateHealth(0.75f);
        cache.updateBossBars();
        assertTrue(packets.isEmpty());
        responses.remove().run();
        var bar = assertCreated(11);
        assertEquals("arena", bar.getTitle());
        assertEquals(7, bar.getColor());
        assertEquals(0.75f, bar.getHealthPercentage());
    }

    @Test
    void retainedBarIsRecreatedWhenDimensionAckComesFirst() {
        spawn();
        add(20);
        cache.beginBossBarDimensionChange();
        spawned = false;
        packets.clear();
        confirmDimension();
        assertTrue(packets.isEmpty());
        spawn();
        session.confirmTeleport(SPAWN);
        responses.remove().run();
        assertCreated(20);
    }

    @Test
    void quickSwitchNeedsNoDimensionAckAndStillAcceptsUpdates() {
        when(session.isQuickSwitchDimension()).thenReturn(true);
        cache.beginBossBarDimensionChange();
        add(30);
        assertTrue(packets.isEmpty());
        spawn();
        session.confirmTeleport(SPAWN);
        responses.remove().run();
        assertCreated(30);
        packets.clear();
        cache.getBossBar(ID).updateHealth(0.5f);
        assertEquals(BossEventPacket.Action.UPDATE_PERCENTAGE, ((BossEventPacket) packets.get(0)).getAction());
        cache.removeBossBar(ID);
        assertEquals(30, ((RemoveEntityPacket) packets.get(2)).getUniqueEntityId());
    }

    @Test
    void samePositionTeleportClearsConfirmationButDoesNotBlockLateBossBar() {
        cache.beginBossBarDimensionChange();
        spawn();
        assertEquals(1, responses.size());
        add(35);
        spawn();
        verify(session).setUnconfirmedTeleport(null);
        cache.updateBossBars();
        assertTrue(packets.isEmpty());
        assertEquals(1, responses.size());
        responses.remove().run();
        assertCreated(35);
    }

    @Test
    void barAfterDelayAppearsImmediatelyWithoutTeleportConfirmation() {
        cache.beginBossBarDimensionChange();
        spawn();
        responses.remove().run();
        assertTrue(packets.isEmpty());
        add(45);
        assertCreated(45);
    }

    @Test
    void previousSwitchTimerCannotReleaseNewActors() {
        cache.beginBossBarDimensionChange();
        add(36);
        spawn();
        session.confirmTeleport(SPAWN);
        cache.beginBossBarDimensionChange();
        assertTrue(packets.isEmpty());
        packets.clear();
        spawned = false;
        spawn();
        session.confirmTeleport(SPAWN);
        responses.remove().run();
        assertTrue(packets.isEmpty());
        responses.remove().run();
        assertCreated(36);
    }

    @Test
    void oneTimerForTwoBarsAndRemovedActorStaysGone() {
        cache.beginBossBarDimensionChange();
        add(37);
        cache.addBossBar(new UUID(2, 3), new BossBar(session, 38, Component.text("second"), 1f, 2, 1, 0));
        spawn();
        session.confirmTeleport(SPAWN);
        assertEquals(1, responses.size());
        cache.removeBossBar(ID);
        assertTrue(packets.isEmpty());
        responses.remove().run();
        assertCreated(38);
    }

    @Test
    void removedOrSupersededPendingBarsNeverAppear() {
        cache.beginBossBarDimensionChange();
        add(40);
        cache.removeBossBar(ID);
        add(41);
        cache.removeAllBossBars();
        spawn();
        confirmDimension();
        assertTrue(packets.isEmpty());
    }

    private BossEventPacket event(int index, BossEventPacket.Action action) {
        var packet = assertInstanceOf(BossEventPacket.class, packets.get(index));
        assertEquals(action, packet.getAction());
        return packet;
    }

    @Test
    void limitsTitleAfterPercentEscapingOnCreateAndUpdate() {
        var geyser = mock(GeyserImpl.class, RETURNS_DEEP_STUBS);
        try (var impl = mockStatic(GeyserImpl.class)) {
            impl.when(GeyserImpl::getInstance).thenReturn(geyser);
            spawn();
            cache.addBossBar(ID, new BossBar(session, 12, Component.text("a".repeat(257)), 1f, 2, 1, 0));
            assertEquals("a".repeat(253) + "...", event(1, BossEventPacket.Action.CREATE).getTitle());
            cache.getBossBar(ID).updateTitle(Component.text("a".repeat(252) + "%"));
            assertEquals("a".repeat(252) + "%%%%", event(2, BossEventPacket.Action.UPDATE_NAME).getTitle());
            cache.getBossBar(ID).updateTitle(Component.text("a".repeat(253) + "%"));
            assertEquals("a".repeat(253) + "...", event(3, BossEventPacket.Action.UPDATE_NAME).getTitle());
        }
    }
}
