package com.fossilsaddon.registry;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.block.HeatedPlatformBlock;
import com.fossilsaddon.block.LivePreyFeederBlock;
import com.fossilsaddon.block.LivePreyFeederEntity;
import com.google.common.collect.ImmutableSet;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, FossilsAddon.FOSSIL);
    public static final DeferredRegister<PoiType> POINTS = DeferredRegister.create(ForgeRegistries.POI_TYPES, FossilsAddon.FOSSIL);

    public static final RegistryObject<HeatedPlatformBlock> HEATED_PLATFORM = BLOCKS.register("heated_platform",
            () -> new HeatedPlatformBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(2, 6).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(HeatedPlatformBlock.LIT) ? 9 : 0)));

    public static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, FossilsAddon.FOSSIL);

    public static final RegistryObject<LivePreyFeederBlock> LIVE_PREY_FEEDER = BLOCKS.register("live_prey_feeder",
            () -> new LivePreyFeederBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(3, 6).sound(SoundType.STONE).requiresCorrectToolForDrops()
                    .noOcclusion().lightLevel(state -> (state.getValue(LivePreyFeederBlock.FUEL) > 0 ? 4 : 0) + (state.getValue(LivePreyFeederBlock.OPEN) ? 5 : 0))));

    public static final RegistryObject<BlockEntityType<LivePreyFeederEntity>> LIVE_PREY_FEEDER_ENTITY = ENTITIES.register("live_prey_feeder",
            () -> BlockEntityType.Builder.of(LivePreyFeederEntity::new, LIVE_PREY_FEEDER.get()).build(null));

    public static final RegistryObject<PoiType> HEAT = POINTS.register("heat", () -> new PoiType(ImmutableSet.copyOf(
            HEATED_PLATFORM.get().getStateDefinition().getPossibleStates().stream().filter(state -> state.getValue(HeatedPlatformBlock.LIT)).toList()), 0, 1));
}
