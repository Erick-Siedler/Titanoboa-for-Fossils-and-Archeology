package com.fossilsaddon.entity;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.block.HeatedPlatformBlock;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.DinosaurEgg;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.Prehistoric;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID)
public final class HeatEvents {
    private static final TagKey<EntityType<?>> HEAT_LOVERS = TagKey.create(Registries.ENTITY_TYPE, FossilsAddon.id("heat_lovers"));
    /** Half a heart (1 health) every 5 seconds, 1 mood every 10. */
    private static final int HEAL_TIME = 100, MOOD_TIME = 200, SUN_HEAL_TIME = 200;

    private HeatEvents() {
    }

    static boolean isWarm(Entity entity) {
        if (HeatedPlatformBlock.isHot(entity.level(), entity.blockPosition())) return true;
        return entity instanceof Titanoboa snake && snake.isBodyWarm();
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        // The titanoboa already has this goal
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Prehistoric reptile && !(reptile instanceof Titanoboa) && reptile.getType().is(HEAT_LOVERS)) {
            reptile.goalSelector.addGoal(19, new WarmUpGoal(reptile)); // right before following and wandering
        }
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof Prehistoric reptile) WarmUpGoal.rest(reptile);
        if (event.getEntity() instanceof DinosaurEgg egg) {
            if (egg.isInWater() || !isWarm(egg)) return;
            // F&A adds 1 if the egg is warm and takes 1 if it is cold; here both cases end up adding 2
            egg.setHatchingTime(egg.getHatchingTime() + (egg.isGoldenEgg() || !egg.isTooCold() ? 1 : 3));
        } else if (event.getEntity() instanceof Prehistoric reptile && reptile.tickCount % HEAL_TIME == 0 && reptile.isAlive()
                && reptile.getType().is(HEAT_LOVERS) && isWarm(reptile)) {
            if (!reptile.isWeak()) reptile.heal(1); // prevent recovery during taming
            if (reptile.tickCount % MOOD_TIME == 0) reptile.moodSystem.increaseMood(1);
        } else if (event.getEntity() instanceof Titanoboa snake && snake.tickCount % SUN_HEAL_TIME == 0 && snake.isAlive() && !snake.isWeak() && SnakeBask.isInSun(snake)) {
            snake.heal(1); // half of the platform
        }
    }
}
