package com.fossilsaddon.registry;

import com.fossilsaddon.FossilsAddon;
import com.github.teamfossilsarcheology.fossil.item.ModTabs;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class FossilTabs {
    @SubscribeEvent
    public static void addItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == ModTabs.FA_BLOCK_TAB.get()) {
            ItemLike feeder = com.github.teamfossilsarcheology.fossil.block.ModBlocks.FEEDER.get();
            addAfter(event, feeder, ModItems.LIVE_PREY_FEEDER.get());
            addAfter(event, ModItems.LIVE_PREY_FEEDER.get(), ModItems.HEATED_PLATFORM.get());
        } else if (event.getTab() == ModTabs.FA_MOB_ITEM_TAB.get()) {
            addAfter(event, com.github.teamfossilsarcheology.fossil.item.ModItems.MAMMOTH_FUR.get(), ModItems.TITANOBOA_SHED_SKIN.get());
            addAfter(event, com.github.teamfossilsarcheology.fossil.item.ModItems.MAGIC_CONCH.get(), ModItems.CHARMER_FLUTE.get());
        }
    }

    private static void addAfter(BuildCreativeModeTabContentsEvent event, ItemLike neighbor, ItemLike added) {
        ItemStack before = new ItemStack(neighbor), stack = new ItemStack(added);
        if (event.getEntries().contains(before)) event.getEntries().putAfter(before, stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        else event.accept(stack);
    }
}
