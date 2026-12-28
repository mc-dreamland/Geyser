package org.geysermc.geyser.item.type;

import com.google.common.collect.TreeMultimap;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemVersion;
import org.geysermc.geyser.api.item.custom.v2.CustomItemDefinition;
import org.geysermc.geyser.entity.EntityDefinition;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.ThrownPotionEntity;
import org.geysermc.geyser.inventory.item.Potion;
import org.geysermc.geyser.item.GeyserCustomMappingData;
import org.geysermc.geyser.item.parser.ItemStackParser;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.text.MinecraftLocale;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.entity.Effect;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.MobEffectDetails;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.MobEffectInstance;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.PotionContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PotionItemTest {
    private static final MobEffectInstance SPEED = new MobEffectInstance(Effect.SPEED, new MobEffectDetails(0, 20, false, true, true, null));

    private static DataComponents patch(PotionContents contents) {
        DataComponents patch = new DataComponents(new HashMap<>());
        patch.put(DataComponentTypes.POTION_CONTENTS, contents);
        return patch;
    }

    @ParameterizedTest
    @ValueSource(strings = {"potion", "splash_potion", "lingering_potion"})
    void customBottleHasColorWithoutInheritingTheSurrogateName(String identifier) {
        try (var locale = mockStatic(MinecraftLocale.class)) {
            locale.when(() -> MinecraftLocale.getLocaleString("item.minecraft." + identifier + ".effect.empty", "en_us"))
                    .thenReturn("Uncraftable Potion");
            locale.when(() -> MinecraftLocale.getLocaleStringIfPresent("effect.minecraft.speed", "en_us")).thenReturn("Speed");
            GeyserMockContext.mockContext(() -> {
                GeyserSession session = mock(GeyserSession.class);
                when(session.protocolVersion()).thenReturn(898);
                when(session.locale()).thenReturn("en_us");
                PotionItem item = new PotionItem(identifier, Item.builder().components(new DataComponents(new HashMap<>())));
                ItemDefinition definition = new SimpleItemDefinition(item.javaIdentifier(), 459, ItemVersion.NONE, false, null);
                ItemMapping mapping = ItemMapping.builder().javaItem(item).bedrockDefinition(definition).build();

                DataComponents colored = patch(new PotionContents(-1, 0xFF0000, List.of(), null));
                ItemData bottle = ItemTranslator.translateToBedrock(session, item, mapping, 1, colored).build();
                assertSame(definition, bottle.getDefinition());
                assertEquals(21, bottle.getDamage());
                assertTrue(bottle.getTag().getCompound("display").getString("Name").endsWith("Uncraftable Potion"));

                DataComponents effects = patch(new PotionContents(Potion.WATER.ordinal(), -1, List.of(SPEED), null));
                bottle = ItemTranslator.translateToBedrock(session, item, mapping, 1, effects).build();
                assertEquals(14, bottle.getDamage());
                String name = bottle.getTag().getCompound("display").getString("Name");
                assertTrue(name.contains("Uncraftable Potion\n") && name.endsWith("Speed"), name);
                assertEquals(Potion.WATER.ordinal(), effects.get(DataComponentTypes.POTION_CONTENTS).getPotionId());

                colored.put(DataComponentTypes.ITEM_NAME, Component.text("Elixir"));
                bottle = ItemTranslator.translateToBedrock(session, item, mapping, 1, colored).build();
                assertTrue(bottle.getTag().getCompound("display").getString("Name").endsWith("Elixir"));

                ItemDefinition model = mock(ItemDefinition.class);
                var models = TreeMultimap.<Key, GeyserCustomMappingData>create(Comparator.naturalOrder(),
                        Comparator.comparingInt(GeyserCustomMappingData::integerId));
                Key key = Key.key("test:elixir");
                models.put(key, new GeyserCustomMappingData(mock(CustomItemDefinition.class), model, 7));
                ItemMapping custom = ItemMapping.builder().javaItem(item).bedrockDefinition(definition)
                        .customItemDefinitions(models).build();
                colored.put(DataComponentTypes.ITEM_MODEL, key);
                bottle = ItemTranslator.translateToBedrock(session, item, custom, 1, colored).build();
                assertSame(model, bottle.getDefinition());
                assertEquals(0, bottle.getDamage());
            });
        }
    }

    @Test
    void vanillaAndOlderClientsKeepTheirAuxValues() {
        for (Potion potion : Potion.VALUES) {
            assertSame(potion, Potion.bedrockDisplay(potion.toComponent(), 898));
        }
        assertSame(Potion.WATER, Potion.bedrockDisplay(new PotionContents(-1, -1, List.of(), null), 898));
        PotionContents custom = new PotionContents(-1, 0xFF0000, List.of(SPEED), null);
        assertSame(Potion.HEALING, Potion.bedrockDisplay(custom, 898));
        assertSame(Potion.WATER, Potion.bedrockDisplay(custom, 860));
        assertSame(Potion.WATER, Potion.bedrockDisplay(custom, 819));
        assertSame(Potion.STRONG_SWIFTNESS, Potion.bedrockDisplay(new PotionContents(Potion.STRONG_SWIFTNESS.ordinal(),
                0xFF0000, List.of(SPEED), null), 898));
    }

    @Test
    void blockEntityPotionUsesVisibleEffectsOnly() {
        NbtMap contents = NbtMap.builder().putList("custom_effects", NbtType.COMPOUND, List.of(
                NbtMap.builder().putString("id", "minecraft:instant_health").putByte("show_particles", (byte) 0).build(),
                NbtMap.builder().putString("id", "minecraft:speed").putByte("amplifier", (byte) 1).build())).build();
        DataComponents components = ItemStackParser.parseDataComponentPatch(null,
                NbtMap.builder().putCompound("minecraft:potion_contents", contents).build());
        PotionContents potion = components.get(DataComponentTypes.POTION_CONTENTS);
        assertEquals(2, potion.getCustomEffects().size());
        assertSame(Potion.SWIFTNESS, Potion.bedrockDisplay(potion, 898));
    }

    @Test
    @SuppressWarnings("unchecked")
    void thrownLingeringPotionMatchesBottleAndResetsForWater() {
        GeyserSession session = mock(GeyserSession.class);
        when(session.protocolVersion()).thenReturn(898);
        EntityDefinition<?> definition = mock(EntityDefinition.class, RETURNS_DEEP_STUBS);
        when(definition.entityType()).thenReturn(EntityType.LINGERING_POTION);
        when(definition.registeredProperties().isEmpty()).thenReturn(true);
        ThrownPotionEntity entity = new ThrownPotionEntity(new EntitySpawnContext(session, definition, 1, 2L)) {
            @Override
            protected String standardDisplayName() {
                return "Lingering Potion";
            }
        };
        EntityMetadata<ItemStack, ?> metadata = mock(EntityMetadata.class);
        when(metadata.getValue()).thenReturn(new ItemStack(1, 1, patch(new PotionContents(-1, -1, List.of(SPEED), null))),
                new ItemStack(1, 1, patch(Potion.WATER.toComponent())));
        entity.setItem(metadata);
        assertEquals((short) 14, entity.getDirtyMetadata().get(EntityDataTypes.AUX_VALUE_DATA));
        assertTrue(entity.getFlag(EntityFlag.LINGERING));
        assertTrue(entity.getFlag(EntityFlag.ENCHANTED));
        entity.setItem(metadata);
        assertEquals((short) 0, entity.getDirtyMetadata().get(EntityDataTypes.AUX_VALUE_DATA));
        assertFalse(entity.getFlag(EntityFlag.ENCHANTED));
    }
}
