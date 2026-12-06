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
 */

package org.geysermc.geyser.session;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.packet.MovePlayerPacket;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Tracks the Bedrock respawn handshake independently of position and chunk initialization. */
public final class RespawnState {
    private static final long POSITION_SETTLE_MILLIS = 100;

    private Phase phase = Phase.IDLE;
    private @Nullable ScheduledFuture<?> pendingPosition;

    public void reset() {
        cancelPendingPosition();
        phase = Phase.IDLE;
    }

    public void onDeath() {
        cancelPendingPosition();
        phase = Phase.WAITING_FOR_JAVA;
    }

    public void onJavaRespawn() {
        cancelPendingPosition();
        phase = Phase.WAITING_FOR_POSITION;
    }

    public void sendSpawnPosition(GeyserSession session) {
        if (phase != Phase.WAITING_FOR_POSITION) {
            sendSpawnPositionNow(session);
            return;
        }

        // Keep just the latest position during the coalescing window.
        cancelPendingPosition();
        pendingPosition = session.scheduleInEventLoop(() -> {
            pendingPosition = null;
            sendSpawnPositionNow(session);
        }, POSITION_SETTLE_MILLIS, TimeUnit.MILLISECONDS);
    }

    public boolean isPositionPending() {
        return pendingPosition != null;
    }

    private void cancelPendingPosition() {
        if (pendingPosition != null) {
            pendingPosition.cancel(false);
            pendingPosition = null;
        }
    }

    private void sendSpawnPositionNow(GeyserSession session) {
        SessionPlayerEntity entity = session.getPlayerEntity();
        session.sendRespawnReady();
        entity.updateBedrockMetadata();

        MovePlayerPacket movePlayerPacket = new MovePlayerPacket();
        movePlayerPacket.setRuntimeEntityId(entity.getGeyserId());
        movePlayerPacket.setPosition(entity.getBedrockPosition());
        movePlayerPacket.setRotation(entity.getBedrockRotation());
        movePlayerPacket.setMode(MovePlayerPacket.Mode.RESPAWN);
        session.sendUpstreamPacket(movePlayerPacket);

        // Fixes incorrect rotation upon login
        // Yes, even that's not respected by Bedrock. Try it out in singleplayer!
        // Log out and back in - and you're looking elsewhere :)
        entity.updateOwnRotation(entity.getYaw(), entity.getPitch(), entity.getHeadYaw());
    }

    public void onServerReady() {
        phase = Phase.WAITING_FOR_CLIENT;
    }

    public ClientReadyAction onClientReady() {
        return switch (phase) {
            case WAITING_FOR_JAVA -> ClientReadyAction.REQUEST_JAVA_RESPAWN;
            case WAITING_FOR_CLIENT -> ClientReadyAction.RESEND_SERVER_READY;
            case IDLE, WAITING_FOR_POSITION -> ClientReadyAction.IGNORE;
        };
    }

    public boolean complete() {
        if (phase != Phase.WAITING_FOR_CLIENT) {
            return false;
        }
        reset();
        return true;
    }

    private enum Phase {
        IDLE, WAITING_FOR_JAVA, WAITING_FOR_POSITION, WAITING_FOR_CLIENT
    }

    public enum ClientReadyAction {
        REQUEST_JAVA_RESPAWN, RESEND_SERVER_READY, IGNORE
    }
}
