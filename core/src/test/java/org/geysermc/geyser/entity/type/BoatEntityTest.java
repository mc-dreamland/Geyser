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

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.geysermc.geyser.entity.EntityDefinition;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.properties.GeyserEntityProperties;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.level.physics.BoundingBox;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.MathUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class BoatEntityTest {
    private static final float BOAT_OFFSET = 0.375f;

    @Test
    void firstRelativeMovementInterpolatesJavaTargetAndRotation() {
        TestContext context = context();
        TestBoatEntity boat = context.boat(0.0f);

        boat.updatePositionAndRotation(1.0, 0.0, 0.0, 0.0f, 0.0f, true);
        tickInterpolation(boat);

        Assertions.assertEquals(1.0f, boat.getPosition().getX(), 1.0E-6f);
        Assertions.assertEquals(0f, boat.getPosition().getY(), 1.0E-6f);
        Assertions.assertEquals(BOAT_OFFSET, boat.bedrockPosition().getY(), 1.0E-6f);
        Assertions.assertEquals(90.0f, boat.getYaw(), 1.0E-6f);
        Assertions.assertEquals(90.0f, boat.getHeadYaw(), 1.0E-6f);
        Assertions.assertTrue(boat.isOnGround());
        Assertions.assertEquals(3, context.queuedPackets.size());
        assertBoundingBoxBottom(boat, 1.0, 0.0, 0.0);
    }

    @Test
    void rotationInterpolationTakesShortestPath() {
        TestContext context = context();
        TestBoatEntity boat = context.boat(170.0f);

        boat.updatePositionAndRotation(1.0, 0.0, 0.0, -170.0f, 0.0f, false);
        boat.tick();
        Assertions.assertTrue(boat.getYaw() > 260.0f);
        boat.tick();
        boat.tick();

        Assertions.assertEquals(0.0f, MathUtils.wrapDegrees(boat.getYaw() + 80.0f), 1.0E-6f);
        Assertions.assertEquals(boat.getYaw(), boat.getHeadYaw(), 1.0E-6f);
    }

    @Test
    void nestedVehicleResumesAtMountPosition() {
        TestContext context = context();
        TestBoatEntity boat = context.boat(0.0f);
        boat.setTestPassengers(context.player);
        Entity mount = mock(Entity.class);
        when(mount.getPosition()).thenReturn(Vector3f.from(30, 64, -10));
        boat.setVehicle(mount);
        Assertions.assertFalse(boat.shouldSimulateMovement());
        boat.stopRiding(mount);
        Assertions.assertTrue(boat.shouldSimulateMovement());
        Assertions.assertEquals(30, boat.getPosition().getX());
        assertBoundingBoxBottom(boat, 30, 64, -10);
    }

    @Test
    void locallySimulatedBoatIgnoresServerRelativeMovement() {
        TestContext context = context();
        TestBoatEntity boat = context.boat(0.0f);
        boat.setTestPassengers(context.player);

        boat.updatePositionAndRotation(1.0, 0.0, 0.0, 0.0f, 0.0f, true);
        boat.tick();

        Assertions.assertEquals(0.0f, boat.getPosition().getX(), 0.0f);
        Assertions.assertEquals(0f, boat.getPosition().getY(), 0.0f);
        Assertions.assertEquals(BOAT_OFFSET, boat.bedrockPosition().getY(), 0.0f);
        Assertions.assertTrue(context.queuedPackets.isEmpty());
        assertBoundingBoxBottom(boat, 0.0, 0.0, 0.0);
    }

    @Test
    void clientPredictedBoatMovesImmediatelyWithoutDoubleMovingBoundingBox() {
        TestContext context = context();
        when(context.session.isInClientPredictedVehicle()).thenReturn(true);
        TestBoatEntity boat = context.boat(0.0f);

        boat.updatePositionAndRotation(1.0, 0.0, 0.0, 0.0f, 0.0f, true);
        boat.tick();

        Assertions.assertEquals(1.0f, boat.getPosition().getX(), 0.0f);
        Assertions.assertTrue(context.queuedPackets.isEmpty());
        assertBoundingBoxBottom(boat, 1.0, 0.0, 0.0);
    }

    @Test
    void immediateFallbackPreservesPendingServerTarget() {
        TestContext context = context();
        TestBoatEntity boat = context.boat(0.0f);

        boat.updatePositionAndRotation(1.0, 0.0, 0.0, 0.0f, 0.0f, false);
        context.playerPosition.set(Vector3f.from(100.0f, 0.0f, 0.0f));
        boat.updatePositionAndRotation(5.0, 0.0, 0.0, 0.0f, 0.0f, false);
        boat.tick();

        Assertions.assertEquals(6.0f, boat.getPosition().getX(), 0.0f);
        assertBoundingBoxBottom(boat, 6.0, 0.0, 0.0);
    }

    private static TestContext context() {
        GeyserSession session = mock(GeyserSession.class);
        SessionPlayerEntity player = mock(SessionPlayerEntity.class);
        AtomicReference<Vector3f> playerPosition = new AtomicReference<>(Vector3f.ZERO);
        List<BedrockPacket> queuedPackets = new ArrayList<>();
        when(session.getPlayerEntity()).thenReturn(player);
        when(player.position()).thenAnswer(ignored -> playerPosition.get());
        when(session.getQueuedImmediatelyPackets()).thenReturn(queuedPackets);
        return new TestContext(session, player, playerPosition, queuedPackets);
    }

    private static EntityDefinition<?> definition() {
        EntityDefinition<?> definition = mock(EntityDefinition.class);
        GeyserEntityProperties properties = mock(GeyserEntityProperties.class);
        when(definition.offset()).thenReturn(BOAT_OFFSET);
        when(definition.width()).thenReturn(1.6f);
        when(definition.height()).thenReturn(0.6f);
        when(definition.registeredProperties()).thenReturn(properties);
        when(properties.isEmpty()).thenReturn(true);
        return definition;
    }

    private static void tickInterpolation(TestBoatEntity boat) {
        boat.tick();
        boat.tick();
        boat.tick();
    }

    private static void assertBoundingBoxBottom(TestBoatEntity boat, double x, double y, double z) {
        BoundingBox box = boat.getVehicleComponent().getBoundingBox();
        Assertions.assertEquals(x, box.getBottomCenter().getX(), 1.0E-6);
        Assertions.assertEquals(y, box.getBottomCenter().getY(), 1.0E-6);
        Assertions.assertEquals(z, box.getBottomCenter().getZ(), 1.0E-6);
    }

    private record TestContext(GeyserSession session, SessionPlayerEntity player,
                               AtomicReference<Vector3f> playerPosition, List<BedrockPacket> queuedPackets) {
        private TestBoatEntity boat(float yaw) {
            return new TestBoatEntity(session, definition(), yaw);
        }
    }

    private static final class TestBoatEntity extends BoatEntity {
        private TestBoatEntity(GeyserSession session, EntityDefinition<?> definition, float yaw) {
            super(new EntitySpawnContext(session, definition, 1, 2L).yaw(yaw).headYaw(yaw), BoatVariant.OAK);
        }

        private void setTestPassengers(SessionPlayerEntity player) {
            this.passengers = List.of(player);
        }

        @Override
        protected String standardDisplayName() {
            return "Boat";
        }
    }
}
