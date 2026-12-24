package com.fossilsaddon.mixin;

import com.fossilsaddon.FossilsAddon;
import com.github.teamfossilsarcheology.fossil.entity.ModEntities;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricEntityInfo;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricMobType;
import com.github.teamfossilsarcheology.fossil.util.TimePeriod;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;
import java.util.List;

/** Register before F&A builds its species-specific items and machine inputs. */
@Mixin(value = PrehistoricEntityInfo.class, remap = false)
public abstract class PrehistoricEntityInfoMixin {
    private static final String TITANOBOA = "TITANOBOA";

    @Shadow
    @Final
    @Mutable
    private static PrehistoricEntityInfo[] $VALUES;

    @Invoker("<init>")
    private static PrehistoricEntityInfo fossilsaddon$create(String name, int ordinal, RegistrySupplier<? extends EntityType<? extends Mob>> entity,
                                                             PrehistoricMobType type, TimePeriod period, int eggColor, int eggSpots) {
        throw new AssertionError();
    }

    @Inject(method = "<clinit>", at = @At(value = "FIELD", opcode = Opcodes.PUTSTATIC, shift = At.Shift.AFTER,
            target = "Lcom/github/teamfossilsarcheology/fossil/entity/prehistoric/base/PrehistoricEntityInfo;$VALUES:[Lcom/github/teamfossilsarcheology/fossil/entity/prehistoric/base/PrehistoricEntityInfo;"))
    private static void fossilsaddon$addTitanoboa(CallbackInfo info) {
        // The creature is not registered yet at this point: F&A looks it up by name when it needs it
        @SuppressWarnings("unchecked")
        RegistrySupplier<EntityType<? extends Mob>> entity = (RegistrySupplier<EntityType<? extends Mob>>) (RegistrySupplier<?>)
                ModEntities.ENTITIES.getRegistrar().delegate(FossilsAddon.id("titanoboa"));
        PrehistoricEntityInfo[] all = Arrays.copyOf($VALUES, $VALUES.length + 1);
        all[$VALUES.length] = fossilsaddon$create(TITANOBOA, $VALUES.length, entity, PrehistoricMobType.DINOSAUR, TimePeriod.CENOZOIC, 0x26411A, 0xE2F98F);
        $VALUES = all;
    }
}
