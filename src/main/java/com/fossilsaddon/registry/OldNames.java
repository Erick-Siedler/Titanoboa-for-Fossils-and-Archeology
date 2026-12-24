package com.fossilsaddon.registry;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.entity.Titanoboa;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.MissingMappingsEvent;

/** Remap legacy fossilsaddon IDs to the fossil namespace. */
@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID)
public class OldNames {
    @SubscribeEvent
    public static void onMissing(MissingMappingsEvent event) {
        rename(event, ForgeRegistries.ENTITY_TYPES);
        rename(event, ForgeRegistries.BLOCKS);
        rename(event, ForgeRegistries.BLOCK_ENTITY_TYPES);
        rename(event, ForgeRegistries.ITEMS);
        rename(event, ForgeRegistries.SOUND_EVENTS);
        rename(event, ForgeRegistries.POI_TYPES);
        for (MissingMappingsEvent.Mapping<Item> old : event.getMappings(ForgeRegistries.Keys.ITEMS, FossilsAddon.id("").getNamespace())) {
            // F&A 10 has only two kinds of bone for each creature; it turns the others into plain bones, and so do we
            switch (old.getKey().getPath()) {
                case "bone_vertebrae_titanoboa" -> old.remap(Titanoboa.INFO.uniqueBoneItem);
                case "bone_ribcage_titanoboa", "bone_tail_titanoboa" -> old.remap(Items.BONE);
            }
        }
    }

    private static <T> void rename(MissingMappingsEvent event, IForgeRegistry<T> registry) {
        ResourceKey<? extends Registry<T>> key = registry.getRegistryKey();
        for (MissingMappingsEvent.Mapping<T> old : event.getMappings(key, FossilsAddon.MOD_ID)) {
            String name = old.getKey().getPath();
            ResourceLocation now = name.equals("titanoboa_spawn_egg") ? ForgeRegistries.ITEMS.getKey(Titanoboa.INFO.spawnEggItem) : FossilsAddon.id(name);
            if (registry.containsKey(now)) old.remap(registry.getValue(now));
            else old.ignore(); // the amulet from the very first setup is gone for good
        }
    }
}
