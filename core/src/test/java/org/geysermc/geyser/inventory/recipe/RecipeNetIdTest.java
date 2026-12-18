package org.geysermc.geyser.inventory.recipe;

import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.MultiRecipeData;
import org.geysermc.geyser.translator.protocol.java.JavaFinishConfigurationTranslator;
import org.geysermc.geyser.util.InventoryUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecipeNetIdTest {
    @Test
    void sessionRecipesStartAfterCartographyRecipes() {
        int last = InventoryUtils.LAST_RECIPE_NET_ID;
        var recipes = JavaFinishConfigurationTranslator.CARTOGRAPHY_RECIPES;
        assertEquals(recipes.size(), last);
        assertEquals(last, recipes.stream().mapToInt(MultiRecipeData::getNetId).max().orElseThrow());
        assertEquals(last, recipes.stream().mapToInt(MultiRecipeData::getNetId).distinct().count());
    }
}
