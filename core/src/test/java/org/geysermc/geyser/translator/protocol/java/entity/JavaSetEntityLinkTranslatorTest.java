package org.geysermc.geyser.translator.protocol.java.entity;

import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.living.MobEntity;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityLinkPacket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class JavaSetEntityLinkTranslatorTest {
    private final GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
    private final EntityCache cache = new EntityCache(session);
    private final JavaSetEntityLinkTranslator translator = new JavaSetEntityLinkTranslator();

    @BeforeEach
    void setup() {
        when(session.getEntityCache()).thenReturn(cache);
    }

    private MobEntity spawn(int id) {
        MobEntity mob = mock(MobEntity.class);
        when(mob.getEntityId()).thenReturn(id);
        when(mob.getGeyserId()).thenReturn(100L + id);
        when(mob.geyserId()).thenReturn(100L + id);
        doCallRealMethod().when(mob).setLeashHolder(nullable(Entity.class));
        cache.spawnEntity(mob);
        return mob;
    }

    private void link(int id, int holder) {
        translator.translate(session, new ClientboundSetEntityLinkPacket(id, holder));
    }

    @Test
    void holderSpawnedAfterLink() {
        MobEntity mob = spawn(2);
        link(2, 3);
        verify(mob, never()).setLeashHolderBedrockId(anyLong());
        spawn(3);
        verify(mob).setLeashHolderBedrockId(103L);
    }

    @Test
    void unleashBeforeHolderSpawns() {
        MobEntity mob = spawn(2);
        link(2, 3);
        link(2, 0);
        spawn(3);
        verify(mob, never()).setLeashHolderBedrockId(103L);
    }

    @Test
    void twoMobsWaitForOneHolder() {
        MobEntity first = spawn(2);
        MobEntity second = spawn(4);
        link(2, 3);
        link(4, 3);
        spawn(3);
        verify(first).setLeashHolderBedrockId(103L);
        verify(second).setLeashHolderBedrockId(103L);
    }

    @Test
    void removedMobIdCanBeReused() {
        MobEntity old = spawn(2);
        link(2, 3);
        cache.removeEntity(old);
        MobEntity replacement = spawn(2);
        spawn(3);
        verify(replacement, never()).setLeashHolderBedrockId(103L);
    }

    @Test
    void existingHolderSupersedesPendingOne() {
        MobEntity mob = spawn(2);
        spawn(4);
        link(2, 3);
        link(2, 4);
        spawn(3);
        verify(mob).setLeashHolderBedrockId(104L);
        verify(mob, never()).setLeashHolderBedrockId(103L);
    }
}
