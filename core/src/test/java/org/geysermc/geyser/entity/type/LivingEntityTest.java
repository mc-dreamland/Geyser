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

package org.geysermc.geyser.entity.type;

import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.geysermc.geyser.entity.EntityDefinition;
import org.geysermc.geyser.entity.properties.GeyserEntityProperties;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.entity.vehicle.ClientVehicle;
import org.geysermc.geyser.entity.vehicle.VehicleComponent;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class LivingEntityTest {
    @Test
    void relativeMovementAccumulatesFromLatestServerTarget() {
        GeyserSession session = mock(GeyserSession.class);
        SessionPlayerEntity sessionPlayer = mock(SessionPlayerEntity.class);
        List<BedrockPacket> queuedPackets = new ArrayList<>();
        when(session.getPlayerEntity()).thenReturn(sessionPlayer);
        when(sessionPlayer.position()).thenReturn(Vector3f.ZERO);
        when(session.getQueuedImmediatelyPackets()).thenReturn(queuedPackets);

        LivingEntity entity = createEntity(session);
        entity.moveRelative(0.0, -0.6, 0.0, 0.0f, 0.0f, 0.0f, false);
        entity.tick();
        entity.moveRelative(1.0, 0.0, 0.0, 0.0f, 0.0f, 0.0f, true);
        entity.tick();
        entity.tick();
        entity.tick();

        Assertions.assertEquals(1.0f, entity.getPosition().getX(), 1.0E-6f);
        Assertions.assertEquals(-0.6f, entity.getPosition().getY(), 1.0E-6f);
        Assertions.assertEquals(0.0f, entity.getPosition().getZ(), 1.0E-6f);
    }

    @Test
    void locallyPredictedVehiclesDoNotLerp() {
        GeyserSession session = mock(GeyserSession.class);
        TestVehicleEntity vehicle = new TestVehicleEntity(session, definition());

        vehicle.simulateMovement = true;
        Assertions.assertFalse(vehicle.shouldLerp());

        vehicle.simulateMovement = false;
        when(session.isInClientPredictedVehicle()).thenReturn(true);
        Assertions.assertFalse(vehicle.shouldLerp());

        when(session.isInClientPredictedVehicle()).thenReturn(false);
        Assertions.assertTrue(vehicle.shouldLerp());
    }

    @Test
    void clientPredictedVehicleSynchronizesBoundingBoxOnce() {
        GeyserSession session = mock(GeyserSession.class);
        when(session.isInClientPredictedVehicle()).thenReturn(true);
        TestVehicleEntity vehicle = new TestVehicleEntity(session, definition());

        vehicle.moveRelative(1.0, 0.0, 0.0, 0.0f, 0.0f, 0.0f, true);
        Assertions.assertEquals(1.0f, vehicle.getPosition().getX(), 0.0f);
        Assertions.assertEquals(1.0, vehicle.getVehicleComponent().getBoundingBox().getBottomCenter().getX(), 0.0);

        vehicle.moveAbsolute(Vector3f.from(2.0f, 3.0f, 4.0f), 0.0f, 0.0f, true, false);
        Assertions.assertEquals(Vector3f.from(2.0f, 3.0f, 4.0f), vehicle.getPosition());
        Assertions.assertEquals(2.0, vehicle.getVehicleComponent().getBoundingBox().getBottomCenter().getX(), 0.0);
        Assertions.assertEquals(3.0, vehicle.getVehicleComponent().getBoundingBox().getBottomCenter().getY(), 0.0);
        Assertions.assertEquals(4.0, vehicle.getVehicleComponent().getBoundingBox().getBottomCenter().getZ(), 0.0);
    }

    private static LivingEntity createEntity(GeyserSession session) {
        EntityDefinition<?> definition = definition();
        return new TestLivingEntity(session, definition);
    }

    private static EntityDefinition<?> definition() {
        EntityDefinition<?> definition = mock(EntityDefinition.class);
        GeyserEntityProperties properties = mock(GeyserEntityProperties.class);
        when(definition.registeredProperties()).thenReturn(properties);
        when(properties.isEmpty()).thenReturn(true);
        return definition;
    }

    private static final class TestLivingEntity extends LivingEntity {
        private TestLivingEntity(GeyserSession session, EntityDefinition<?> definition) {
            super(session, 1, 2L, null, definition, Vector3f.ZERO, Vector3f.ZERO,
                    0.0f, 0.0f, 0.0f);
        }

        @Override
        protected String standardDisplayName() {
            return "Entity";
        }
    }

    private static final class TestVehicleEntity extends LivingEntity implements ClientVehicle {
        private boolean simulateMovement;
        private final VehicleComponent<TestVehicleEntity> vehicleComponent;

        private TestVehicleEntity(GeyserSession session, EntityDefinition<?> definition) {
            super(session, 1, 2L, null, definition, Vector3f.ZERO, Vector3f.ZERO,
                    0.0f, 0.0f, 0.0f);
            this.vehicleComponent = new VehicleComponent<>(this, 0.0f);
        }

        @Override
        public VehicleComponent<?> getVehicleComponent() {
            return vehicleComponent;
        }

        @Override
        public Vector3f getRiddenInput(Vector2f input) {
            return Vector3f.ZERO;
        }

        @Override
        public float getVehicleSpeed() {
            return 0.0f;
        }

        @Override
        public boolean canSimulateMovement() {
            return simulateMovement;
        }

        @Override
        protected String standardDisplayName() {
            return "Vehicle";
        }
    }

}
