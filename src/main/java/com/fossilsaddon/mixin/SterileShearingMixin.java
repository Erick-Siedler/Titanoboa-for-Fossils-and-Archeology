package com.fossilsaddon.mixin;

import com.fossilsaddon.entity.SterilePrey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Sheep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dispensers shear without any event. Both development and runtime method names are listed. */
@Mixin(value = {Sheep.class, MushroomCow.class}, remap = false)
public abstract class SterileShearingMixin {
    @Inject(method = {"readyForShearing", "m_6220_"}, at = @At("HEAD"), cancellable = true)
    private void fossilsaddon$keepWool(CallbackInfoReturnable<Boolean> info) {
        if (SterilePrey.isPrey((Entity) (Object) this)) info.setReturnValue(false);
    }
}
