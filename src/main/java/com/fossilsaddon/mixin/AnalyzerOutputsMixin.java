package com.fossilsaddon.mixin;

import com.github.teamfossilsarcheology.fossil.recipe.MultiOutputAndSlotsRecipe;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Mirror Megalania DNA weights when loading analyzer recipes so datapack changes apply to both species. */
@Mixin(value = MultiOutputAndSlotsRecipe.Serializer.class, remap = false)
public abstract class AnalyzerOutputsMixin {
    private static final String TITANOBOA = "fossil:titanoboa_dna", SAME_ERA = "fossil:megalania_dna";

    @ModifyVariable(method = "weightedItemsFromJson", at = @At("HEAD"), argsOnly = true)
    private static JsonArray fossilsaddon$addTitanoboa(JsonArray outputs) {
        JsonObject model = null;
        for (JsonElement element : outputs) {
            if (!(element instanceof JsonObject output) || !output.has("item")) continue;
            String item = output.get("item").getAsString();
            if (item.equals(TITANOBOA)) return outputs;
            if (item.equals(SAME_ERA)) model = output;
        }
        if (model == null) return outputs;
        JsonObject added = model.deepCopy();
        added.addProperty("item", TITANOBOA);
        JsonArray all = outputs.deepCopy();
        all.add(added);
        return all;
    }
}
