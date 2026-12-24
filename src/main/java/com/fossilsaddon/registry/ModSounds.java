package com.fossilsaddon.registry;

import com.fossilsaddon.FossilsAddon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, FossilsAddon.FOSSIL);

    public static final RegistryObject<SoundEvent> TITANOBOA_AMBIENT = register("titanoboa_ambient");
    public static final RegistryObject<SoundEvent> TITANOBOA_HURT = register("titanoboa_hurt");
    public static final RegistryObject<SoundEvent> TITANOBOA_DEATH = register("titanoboa_death");
    public static final RegistryObject<SoundEvent> CHARMER_FLUTE = register("charmer_flute");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(FossilsAddon.id(name)));
    }
}
