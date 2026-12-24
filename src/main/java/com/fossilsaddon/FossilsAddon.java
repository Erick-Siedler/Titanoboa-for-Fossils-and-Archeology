package com.fossilsaddon;

import com.fossilsaddon.registry.ModBlocks;
import com.fossilsaddon.registry.ModEntities;
import com.fossilsaddon.registry.ModItems;
import com.fossilsaddon.registry.ModSounds;
import com.mojang.logging.LogUtils;
import dev.architectury.platform.forge.EventBuses;
import dev.architectury.registry.registries.RegistrarManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(FossilsAddon.MOD_ID)
public class FossilsAddon {
    public static final String MOD_ID = "fossilsaddon";
    /** Content uses the fossil namespace. Forge loads the addon as fossilsaddon. */
    public static final String FOSSIL = "fossil";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FossilsAddon(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        // Link the F&A spawn egg during registration
        EventBuses.registerModEventBus(MOD_ID, modBus);
        RegistrarManager.get(MOD_ID).get(Registries.ENTITY_TYPE);
        ModSounds.SOUNDS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.ENTITIES.register(modBus);
        ModBlocks.POINTS.register(modBus);
        ModItems.ITEMS.register(modBus);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(FOSSIL, path);
    }
}
