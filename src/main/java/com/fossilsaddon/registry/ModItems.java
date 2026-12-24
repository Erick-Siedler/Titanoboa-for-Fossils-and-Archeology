package com.fossilsaddon.registry;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.item.CharmerFluteItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** F&A registers species items through PrehistoricEntityInfoMixin. */
public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, FossilsAddon.FOSSIL);

    public static final RegistryObject<BlockItem> HEATED_PLATFORM = ITEMS.register("heated_platform",
            () -> new BlockItem(ModBlocks.HEATED_PLATFORM.get(), new Item.Properties()));

    public static final RegistryObject<BlockItem> LIVE_PREY_FEEDER = ITEMS.register("live_prey_feeder",
            () -> new BlockItem(ModBlocks.LIVE_PREY_FEEDER.get(), new Item.Properties()));

    public static final RegistryObject<Item> TITANOBOA_SHED_SKIN = ITEMS.register("titanoboa_shed_skin",
            () -> new Item(new Item.Properties()));

    public static final RegistryObject<CharmerFluteItem> CHARMER_FLUTE = ITEMS.register("charmer_flute",
            () -> new CharmerFluteItem(new Item.Properties().durability(150)));
}
