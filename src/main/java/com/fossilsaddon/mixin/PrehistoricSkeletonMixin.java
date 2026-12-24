package com.fossilsaddon.mixin;

import com.github.teamfossilsarcheology.fossil.entity.PrehistoricSkeleton;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricEntityInfo;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The head hitbox would place the skeleton inside the coil. Both development and runtime method names are
 * needed.
 */
@Mixin(value = PrehistoricSkeleton.class, remap = false)
public abstract class PrehistoricSkeletonMixin {
    private static final EntityDimensions COILED = EntityDimensions.scalable(3.2f, 1.3f);

    @Shadow
    public abstract PrehistoricEntityInfo info();

    @Shadow
    public abstract float getScale();

    @Inject(method = {"getDimensions", "m_6972_"}, at = @At("RETURN"), cancellable = true)
    private void fossilsaddon$coiledSize(CallbackInfoReturnable<EntityDimensions> result) {
        if (info().name().equals("TITANOBOA")) result.setReturnValue(COILED.scale(getScale()));
    }

    @Inject(method = {"makeBoundingBox", "m_142242_"}, at = @At("RETURN"), cancellable = true)
    private void fossilsaddon$coiledBox(CallbackInfoReturnable<AABB> result) {
        if (info().name().equals("TITANOBOA")) result.setReturnValue(COILED.scale(getScale()).makeBoundingBox(((PrehistoricSkeleton) (Object) this).position()));
    }
}
