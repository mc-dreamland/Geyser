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

package org.geysermc.geyser.item.hashing;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComponentHasherTest {
    private static final MinecraftHashEncoder ENCODER = new MinecraftHashEncoder(null);

    @Test
    void hashesNestedStyledItemName() {
        // Vanilla hash for a nested text component, from DataComponentHashers.testHashing.
        var itemName = Component.text("component with more stuff")
                .append(Component.translatable("a.translate.string", "fallback!")
                        .color(TextColor.color(0x446688)).decorate(TextDecoration.BOLD));

        assertEquals(-1591253390, ComponentHasher.COMPONENT.hash(itemName, ENCODER).asInt());
    }

    @Test
    void hashesClickActionsInItemLoreUsingTheirPayloadFields() {
        assertLoreClickHash(ClickEvent.openUrl("https://example.com"), action("open_url").putString("url", "https://example.com"));
        assertLoreClickHash(ClickEvent.openFile("file.txt"), action("open_file").putString("path", "file.txt"));
        assertLoreClickHash(ClickEvent.runCommand("/help"), action("run_command").putString("command", "/help"));
        assertLoreClickHash(ClickEvent.suggestCommand("/help"), action("suggest_command").putString("command", "/help"));
        assertLoreClickHash(ClickEvent.changePage(2), action("change_page").putInt("page", 2));
        assertLoreClickHash(ClickEvent.copyToClipboard("example"), action("copy_to_clipboard").putString("value", "example"));
        assertLoreClickHash(ClickEvent.custom(Key.key("geysermc:test"), BinaryTagHolder.binaryTagHolder("{value:1}")), action("custom"));
    }

    private static NbtMapBuilder action(String name) {
        return NbtMap.builder().putString("action", name);
    }

    private static void assertLoreClickHash(ClickEvent event, NbtMapBuilder action) {
        var expectedLine = NbtMap.builder().putString("text", "Click me").putString("color", "red")
                .putCompound("click_event", action.build()).build();
        var lore = List.<Component>of(Component.text("Click me", NamedTextColor.RED).clickEvent(event));

        assertEquals(ENCODER.nbtList(new NbtList<>(NbtType.COMPOUND, expectedLine)),
                ComponentHasher.COMPONENT.list().hash(lore, ENCODER), event.action().toString());
    }
}
