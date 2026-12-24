package com.fossilsaddon.registry;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.entity.ShedSkin;
import com.fossilsaddon.entity.Titanoboa;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, FossilsAddon.FOSSIL);

    public static final RegistryObject<EntityType<Titanoboa>> TITANOBOA = ENTITIES.register("titanoboa",
            () -> EntityType.Builder.of(Titanoboa::new, MobCategory.CREATURE)
                    .sized(1.1f, 0.9f)
                    .clientTrackingRange(10)
                    .build("titanoboa"));

    public static final RegistryObject<EntityType<ShedSkin>> SHED_SKIN = ENTITIES.register("titanoboa_shed_skin",
            () -> EntityType.Builder.<ShedSkin>of(ShedSkin::new, MobCategory.MISC)
                    .sized(0.6f, 0.2f)
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .build("titanoboa_shed_skin"));

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(TITANOBOA.get(), Titanoboa.createAttributes().build());
    }
}
