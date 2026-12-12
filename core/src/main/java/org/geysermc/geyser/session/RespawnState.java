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

import org.cloudburstmc.protocol.bedrock.packet.MovePlayerPacket;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;

/** Tracks the Bedrock respawn handshake independently of position and chunk initialization. */
public final class RespawnState {
    private Phase phase = Phase.IDLE;
    // A new Java respawn can supply a position while Bedrock is still acknowledging the previous one.
    private boolean awaitingClient;

    public void reset() {
        phase = Phase.IDLE;
        awaitingClient = false;
    }

    public void onDeath() {
        phase = Phase.WAITING_FOR_JAVA;
        awaitingClient = false;
    }

    public void onJavaRespawn() {
        phase = Phase.WAITING_FOR_POSITION;
    }

    public void sendSpawnPosition(GeyserSession session) {
        if (awaitingClient) {
            phase = Phase.POSITION_PENDING;
        } else {
            sendSpawnPositionNow(session);
        }
    }

    public boolean isPositionPending() {
        return phase == Phase.POSITION_PENDING;
    }

    public void sendPendingPosition(GeyserSession session) {
        if (isPositionPending()) {
            sendSpawnPositionNow(session);
        }
    }

    public boolean isWaitingForJavaRespawn() {
        return phase == Phase.WAITING_FOR_JAVA;
    }

    public void onHealthRestored(GeyserSession session) {
        if (isWaitingForJavaRespawn()) {
            sendServerReady(session);
        }
    }

    private void sendServerReady(GeyserSession session) {
        phase = Phase.IDLE;
        awaitingClient = true;
        session.sendRespawnReady();
    }

    private void sendSpawnPositionNow(GeyserSession session) {
        SessionPlayerEntity entity = session.getPlayerEntity();
        sendServerReady(session);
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

    public ClientReadyAction onClientReady() {
        return switch (phase) {
            case WAITING_FOR_JAVA -> ClientReadyAction.REQUEST_JAVA_RESPAWN;
            case IDLE -> awaitingClient ? ClientReadyAction.RESEND_SERVER_READY : ClientReadyAction.IGNORE;
            case WAITING_FOR_POSITION -> {
                // The retry supersedes the in-flight reply. Send when the latest position arrives.
                awaitingClient = false;
                yield ClientReadyAction.IGNORE;
            }
            case POSITION_PENDING -> ClientReadyAction.SEND_PENDING_POSITION;
        };
    }

    public boolean complete() {
        boolean completed = awaitingClient;
        awaitingClient = false;
        return completed;
    }

    private enum Phase {
        IDLE, WAITING_FOR_JAVA, WAITING_FOR_POSITION, POSITION_PENDING
    }

    public enum ClientReadyAction {
        REQUEST_JAVA_RESPAWN, RESEND_SERVER_READY, SEND_PENDING_POSITION, IGNORE
    }
}
