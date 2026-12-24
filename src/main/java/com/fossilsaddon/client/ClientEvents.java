package com.fossilsaddon.client;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.registry.ModBlocks;
import com.fossilsaddon.registry.ModEntities;
import com.fossilsaddon.registry.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientEvents {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.TITANOBOA.get(), TitanoboaRenderer::new);
        event.registerEntityRenderer(ModEntities.SHED_SKIN.get(), ShedSkinRenderer::new);
        event.registerBlockEntityRenderer(ModBlocks.LIVE_PREY_FEEDER_ENTITY.get(), LivePreyFeederRenderer::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ModItems.CHARMER_FLUTE.get(), FossilsAddon.id("playing"),
                (stack, level, user, seed) -> user != null && user.isUsingItem() && user.getUseItem() == stack ? 1 : 0));
    }
}
