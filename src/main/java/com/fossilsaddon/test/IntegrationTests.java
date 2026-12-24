package com.fossilsaddon.test;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.registry.ModItems;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(FossilsAddon.MOD_ID)
@PrefixGameTestTemplate(false)
public class IntegrationTests {
    @GameTest(template = "empty")
    public static void fluteIsCrafted(GameTestHelper helper) {
        NonNullList<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
        grid.set(0, new ItemStack(Items.BAMBOO));
        grid.set(1, new ItemStack(Items.BAMBOO));
        grid.set(2, new ItemStack(Items.BONE));
        grid.set(3, new ItemStack(ModItems.TITANOBOA_SHED_SKIN.get()));
        var table = new TransientCraftingContainer(null, 3, 3, grid);
        var level = helper.getLevel();
        ItemStack result = level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, table, level)
                .map(recipe -> recipe.assemble(table, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(result.is(ModItems.CHARMER_FLUTE.get()), "Unexpected result: " + result);
        helper.succeed();
    }
}
