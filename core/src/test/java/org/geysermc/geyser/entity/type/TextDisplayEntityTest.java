 /*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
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

import net.kyori.adventure.text.Component;
import org.cloudburstmc.math.vector.Vector3d;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityAbsolutePacket;
import org.geysermc.geyser.entity.EntityDefinition;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.properties.GeyserEntityProperties;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.java.entity.JavaTeleportEntityTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PositionElement;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundTeleportEntityPacket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TextDisplayEntityTest {
    private static final float ENTITY_OFFSET = -0.5f;
    private static final float LINE_OFFSET = 0.12f;
    private static final Vector3f ORIGIN = Vector3f.from(10, 100, 20);

    private GeyserSession session;
    private TextDisplayEntity display;

    @BeforeEach
    void setUp() {
        session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        when(session.locale()).thenReturn("en_us");
        when(session.isSpawned()).thenReturn(false);
        display = new TestTextDisplayEntity(session, definition());
        when(session.getEntityCache().getEntityByJavaId(1)).thenReturn(display);
        display.spawnEntity();
    }

    @Test
    void spawnUsesBedrockOffsetButKeepsJavaPosition() {
        AddEntityPacket packet = assertInstanceOf(AddEntityPacket.class, lastPacket());
        assertPosition(ORIGIN.up(ENTITY_OFFSET), packet.getPosition());
        assertPosition(ORIGIN, display.getPosition());
    }

    @Test
    void changingLineCountDoesNotAccumulateHeight() {
        for (int lines : new int[]{3, 5, 3, 5, 1, 3}) {
            setLines(lines);
            assertBedrockPosition(ORIGIN.up(ENTITY_OFFSET + LINE_OFFSET * lines));
        }
    }

    @Test
    void absoluteTeleportKeepsOffsets() {
        setLines(3);

        teleport(Vector3d.from(12, 105, 22), List.of());
        assertBedrockPosition(Vector3f.from(12, 105 + ENTITY_OFFSET + LINE_OFFSET * 3, 22));

        setLines(5);
        assertBedrockPosition(Vector3f.from(12, 105 + ENTITY_OFFSET + LINE_OFFSET * 5, 22));
    }

    @Test
    void partiallyRelativeTeleportUsesJavaCoordinates() {
        setLines(3);

        // Only X is relative: Y and Z are absolute Java coordinates
        teleport(Vector3d.from(2, 105, 22), List.of(PositionElement.X));
        assertBedrockPosition(Vector3f.from(12, 105 + ENTITY_OFFSET + LINE_OFFSET * 3, 22));
    }

    @Test
    void relativeMovementDoesNotDrift() {
        setLines(3);

        for (int i = 1; i <= 4; i++) {
            display.moveRelative(0.5, 0.25, 0, 0, 0, 0, false);
            assertBedrockPosition(ORIGIN.add(0.5f * i, 0.25f * i + ENTITY_OFFSET + LINE_OFFSET * 3, 0));
        }

        display.updateRotation(90, 0, false);
        display.updateHeadLookRotation(45);
        assertBedrockPosition(ORIGIN.add(2, 1 + ENTITY_OFFSET + LINE_OFFSET * 3, 0));
    }

    @Test
    void translationIsReplacedAndSurvivesMovement() {
        setLines(3);

        setTranslation(Vector3f.ZERO);
        assertBedrockPosition(ORIGIN.up(ENTITY_OFFSET + LINE_OFFSET * 3));

        setTranslation(Vector3f.from(1, 2, 3));
        setTranslation(Vector3f.from(1, 2, 3));
        assertBedrockPosition(ORIGIN.add(1, 2 + ENTITY_OFFSET + LINE_OFFSET * 3, 3));

        teleport(Vector3d.from(0, 50, 0), List.of());
        assertBedrockPosition(Vector3f.from(1, 52 + ENTITY_OFFSET + LINE_OFFSET * 3, 3));
    }

    private void setLines(int lines) {
        display.setText(metadata(Component.text("line" + "\nline".repeat(lines - 1))));
    }

    private void setTranslation(Vector3f translation) {
        display.setTranslation(metadata(translation));
    }

    private void teleport(Vector3d position, List<PositionElement> relatives) {
        ClientboundTeleportEntityPacket packet = mock(ClientboundTeleportEntityPacket.class);
        when(packet.getId()).thenReturn(1);
        when(packet.getPosition()).thenReturn(position);
        when(packet.getRelatives()).thenReturn(relatives);
        when(packet.getDeltaMovement()).thenReturn(Vector3d.ZERO);
        new JavaTeleportEntityTranslator().translate(session, packet);
    }

    private void assertBedrockPosition(Vector3f expected) {
        assertPosition(expected, assertInstanceOf(MoveEntityAbsolutePacket.class, lastPacket()).getPosition());
    }

    private BedrockPacket lastPacket() {
        ArgumentCaptor<BedrockPacket> captor = ArgumentCaptor.forClass(BedrockPacket.class);
        verify(session, atLeastOnce()).sendUpstreamPacket(captor.capture());
        return captor.getValue();
    }

    private static void assertPosition(Vector3f expected, Vector3f actual) {
        assertEquals(expected.getX(), actual.getX(), 1.0E-4f, "x");
        assertEquals(expected.getY(), actual.getY(), 1.0E-4f, "y");
        assertEquals(expected.getZ(), actual.getZ(), 1.0E-4f, "z");
    }

    @SuppressWarnings("unchecked")
    private static <T> EntityMetadata<T, ?> metadata(T value) {
        EntityMetadata<T, ?> metadata = mock(EntityMetadata.class);
        when(metadata.getValue()).thenReturn(value);
        return metadata;
    }

    private static EntityDefinition<?> definition() {
        EntityDefinition<?> definition = mock(EntityDefinition.class);
        GeyserEntityProperties properties = mock(GeyserEntityProperties.class);
        when(definition.offset()).thenReturn(ENTITY_OFFSET);
        when(definition.registeredProperties()).thenReturn(properties);
        when(properties.isEmpty()).thenReturn(true);
        return definition;
    }

    private static final class TestTextDisplayEntity extends TextDisplayEntity {
        private TestTextDisplayEntity(GeyserSession session, EntityDefinition<?> definition) {
            super(new EntitySpawnContext(session, definition, 1, 2L).position(ORIGIN));
        }

        @Override
        protected String standardDisplayName() {
            return "Text Display";
        }
    }
}
