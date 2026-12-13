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
    private static final long RESPAWN_WINDOW_MILLIS = 300;

    private Phase phase = Phase.IDLE;
    private boolean immediateRespawn;
    private boolean waitForClick;
    private boolean awaitingClient;
    private @Nullable ScheduledFuture<?> window;

    public void reset() {
        closeWindow();
        phase = Phase.IDLE;
        waitForClick = false;
        awaitingClient = false;
    }

    public void setImmediateRespawn(boolean immediateRespawn) {
        this.immediateRespawn = immediateRespawn;
    }

    public void onDeath() {
        if (isWaitingForJavaRespawn()) {
            return; // Death can be reported by both an entity event and a health update.
        }
        reset();
        phase = Phase.WAITING_FOR_JAVA;
        waitForClick = true;
    }

    public void onJavaRespawn() {
        if (phase == Phase.IDLE || phase == Phase.SPAWN_SENT || (phase == Phase.REPLY_SENT && window == null)) {
            // A late acknowledgement can still be handled until another spawn supersedes it.
            reset();
            return;
        }
        phase = Phase.WAITING_FOR_POSITION;
    }

    public void sendSpawnPosition(GeyserSession session) {
        if (isWaitingForJavaRespawn()) {
            // An initial position can arrive for a player who is still dead on the Java server.
            sendSpawnPositionNow(session);
        } else if (phase == Phase.IDLE || phase == Phase.SPAWN_SENT) {
            phase = Phase.SPAWN_SENT;
            sendSpawnPositionNow(session);
        } else if (awaitingClient && window != null) {
            phase = Phase.POSITION_PENDING;
        } else if (waitForClick && !immediateRespawn) {
            phase = Phase.POSITION_PENDING;
            if (window == null) {
                // Java can force respawn even while the Bedrock death screen is enabled.
                window = session.scheduleInEventLoop(() -> {
                    window = null;
                    waitForClick = false;
                    if (isPositionPending()) {
                        sendDeathPosition(session, true);
                    }
                }, RESPAWN_WINDOW_MILLIS, TimeUnit.MILLISECONDS);
            }
        } else {
            sendDeathPosition(session, !awaitingClient);
        }
    }

    public boolean isPositionPending() {
        return phase == Phase.POSITION_PENDING;
    }

    public void sendPendingPosition(GeyserSession session) {
        if (isPositionPending()) {
            sendDeathPosition(session, false);
        }
    }

    public void retryPendingPosition(GeyserSession session) {
        sendDeathPosition(session, !awaitingClient);
    }

    public boolean isWaitingForJavaRespawn() {
        return phase == Phase.WAITING_FOR_JAVA;
    }

    public void onHealthRestored(GeyserSession session) {
        if (isWaitingForJavaRespawn()) {
            markDeathReplySent(session, true);
            session.sendRespawnReady();
        }
    }

    private void closeWindow() {
        if (window != null) {
            window.cancel(false);
            window = null;
        }
    }

    private void markDeathReplySent(GeyserSession session, boolean openWindow) {
        phase = Phase.REPLY_SENT;
        waitForClick = false;
        awaitingClient = true;
        if (openWindow) {
            closeWindow();
            window = session.scheduleInEventLoop(() -> {
                window = null;
                sendPendingPosition(session);
            }, RESPAWN_WINDOW_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    private void sendDeathPosition(GeyserSession session, boolean openWindow) {
        markDeathReplySent(session, openWindow);
        sendSpawnPositionNow(session);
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

    public ClientReadyAction onClientReady() {
        return switch (phase) {
            case WAITING_FOR_JAVA -> {
                waitForClick = false;
                yield ClientReadyAction.REQUEST_JAVA_RESPAWN;
            }
            case IDLE -> ClientReadyAction.IGNORE;
            case SPAWN_SENT, REPLY_SENT -> ClientReadyAction.RESEND_SERVER_READY;
            case WAITING_FOR_POSITION -> {
                waitForClick = false;
                closeWindow();
                yield ClientReadyAction.IGNORE; // Reply when the latest Java position arrives.
            }
            case POSITION_PENDING -> ClientReadyAction.SEND_PENDING_POSITION;
        };
    }

    public boolean complete() {
        if (!awaitingClient && phase != Phase.SPAWN_SENT) {
            return false;
        }
        if (isPositionPending()) {
            closeWindow();
            awaitingClient = false;
        } else {
            reset();
        }
        return true;
    }

    private enum Phase {
        IDLE, SPAWN_SENT, WAITING_FOR_JAVA, WAITING_FOR_POSITION, POSITION_PENDING, REPLY_SENT
    }

    public enum ClientReadyAction {
        REQUEST_JAVA_RESPAWN, RESEND_SERVER_READY, SEND_PENDING_POSITION, IGNORE
    }
}
