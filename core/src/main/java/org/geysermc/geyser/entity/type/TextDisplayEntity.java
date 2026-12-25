/*
 * Copyright (c) 2024 GeyserMC. http://geysermc.org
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

import lombok.Getter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.geysermc.geyser.entity.EntityDefinition;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

// Note: 1.19.4 requires that the billboard is set to something in order to show, on Java Edition
@Getter
public class TextDisplayEntity extends DisplayBaseEntity {

    /**
     * The height offset per line of text in a text display entity when rendered
     * as an armor stand nametag on Bedrock Edition.
     * <p>
     * This value was empirically adjusted to match Java Edition's multi-line text
     * centering behavior. Note that this differs from the 0.1414f multiplier used
     * in {@link org.geysermc.geyser.util.EntityUtils} for mount offset calculations.
     */
    private static final float LINE_HEIGHT_OFFSET = 0.12f;

    private int lineCount;

    public TextDisplayEntity(GeyserSession session, int entityId, long geyserId, UUID uuid, EntityDefinition<?> definition, Vector3f position, Vector3f motion, float yaw, float pitch, float headYaw) {
        super(session, entityId, geyserId, uuid, definition, position, motion, yaw, pitch, headYaw);
    }

    @Override
    public void spawnEntity() {
        Vector3f javaPosition = position;
        position = toBedrockPosition(javaPosition);
        super.spawnEntity();
        position = javaPosition;
    }

    @Override
    public void moveRelativeRaw(double relX, double relY, double relZ, float yaw, float pitch, float headYaw, boolean isOnGround) {
        moveAbsoluteRaw(position.add(relX, relY, relZ), yaw, pitch, headYaw, isOnGround, false);
    }

    @Override
    public void moveAbsoluteRaw(Vector3f position, float yaw, float pitch, float headYaw, boolean isOnGround, boolean teleported) {
        super.moveAbsoluteRaw(toBedrockPosition(position), yaw, pitch, headYaw, isOnGround, teleported);
        this.position = position;
    }

    /**
     * Applies the armor stand, line count and translation offsets to a Java position.
     * <p>
     * {@link #position} always holds the Java position, so that these offsets are never applied more than once.
     * The line offset differs from the 0.1414f multiplier used in {@link org.geysermc.geyser.util.EntityUtils}
     * for text displays mounted on players, as this handles the base positioning rather than mount offset calculations.
     */
    private Vector3f toBedrockPosition(Vector3f javaPosition) {
        Vector3f bedrockPosition = javaPosition.up(definition.offset() + LINE_HEIGHT_OFFSET * lineCount);
        Vector3f translation = getTranslation();
        return translation == null ? bedrockPosition : bedrockPosition.add(translation);
    }

    @Override
    protected void initializeMetadata() {
        super.initializeMetadata();
        // Remove armor stand body / hitbox
        this.dirtyMetadata.put(EntityDataTypes.HITBOX, NbtMap.EMPTY);
        this.dirtyMetadata.put(EntityDataTypes.SCALE, 0f);
        this.dirtyMetadata.put(EntityDataTypes.NAMETAG_ALWAYS_SHOW, (byte) 1);
    }

    public void setText(EntityMetadata<Component, ?> entityMetadata) {
        this.dirtyMetadata.put(EntityDataTypes.NAME, MessageTranslator.convertMessage(entityMetadata.getValue(), session.locale()));
        
        int previousLineCount = lineCount;
        calculateLineCount(entityMetadata.getValue());

        // If the line count changed, update the position to account for the new offset
        if (previousLineCount != lineCount) {
            moveAbsoluteRaw(position, yaw, pitch, headYaw, onGround, false);
        }
    }

    private void calculateLineCount(@Nullable Component text) {
        if (text == null) {
            lineCount = 0;
            return;
        }
        lineCount = PlainTextComponentSerializer.plainText().serialize(text).split("\n").length;
    }
}
