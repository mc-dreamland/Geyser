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

package org.geysermc.geyser.api.event.bedrock;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.geysermc.api.util.InputMode;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.connection.ConnectionEvent;

/**
 * Called after a Bedrock player reports a different input mode. The initial mode
 * supplied at login does not fire this event.
 */
public final class ClientInputModeChangeEvent extends ConnectionEvent {
    private final InputMode previousInputMode;
    private final InputMode inputMode;

    public ClientInputModeChangeEvent(@NonNull GeyserConnection connection, @NonNull InputMode previousInputMode, @NonNull InputMode inputMode) {
        super(connection);
        this.previousInputMode = previousInputMode;
        this.inputMode = inputMode;
    }

    /**
     * @return the input mode before the change
     */
    @NonNull
    public InputMode previousInputMode() {
        return previousInputMode;
    }

    /**
     * @return the newly reported input mode
     */
    @NonNull
    public InputMode inputMode() {
        return inputMode;
    }
}
