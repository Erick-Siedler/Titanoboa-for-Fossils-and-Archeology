package com.fossilsaddon.client;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.entity.SterilePrey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The one-second growth effect is client-side only. */
@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID, value = Dist.CLIENT)
public class PreyGrowth {
    @SubscribeEvent
    public static void before(RenderLivingEvent.Pre<?, ?> event) {
        float size = size(event.getEntity(), event.getPartialTick());
        if (size != 1) event.getPoseStack().scale(size, size, size);
    }

    @SubscribeEvent
    public static void after(RenderLivingEvent.Post<?, ?> event) {
        float size = size(event.getEntity(), event.getPartialTick());
        if (size != 1) event.getPoseStack().scale(1 / size, 1 / size, 1 / size);
    }

    private static float size(LivingEntity entity, float partial) {
        if (SterilePrey.GROWING.isEmpty()) return 1;
        Long born = SterilePrey.GROWING.get(entity.getId());
        if (born == null) return 1;
        float time = (entity.level().getGameTime() - born + partial) / SterilePrey.GROW_TIME;
        if (time > 2 || time < -2) {
            SterilePrey.GROWING.remove(entity.getId());
            return 1;
        }
        time = Mth.clamp(time, 0, 1);
        return Mth.lerp(time * time * (3 - 2 * time), 0.25f, 1);
    }
}
