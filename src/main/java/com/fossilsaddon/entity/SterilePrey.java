package com.fossilsaddon.entity;

import com.fossilsaddon.FossilsAddon;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.IForgeShearable;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.entity.living.BabyEntitySpawnEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Feeder animals cannot breed or yield loot, XP, wool or milk. Wool is held back by SterileShearingMixin. */
@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID)
public final class SterilePrey {
    private static final String TAG = "FossilsAddonSterile";
    /** Ticks the prey takes to grow when coming out of the door. */
    public static final int GROW_TIME = 22;
    /** Client only: the prey's id and when it came out. */
    public static final Map<Integer, Long> GROWING = new ConcurrentHashMap<>();

    private SterilePrey() {
    }

    public static void mark(Mob prey) {
        prey.getPersistentData().putBoolean(TAG, true);
        prey.setPersistenceRequired(); // fish and squid would despawn on their own
        if (prey instanceof Chicken chicken) chicken.eggTime = Integer.MAX_VALUE; // its egg would become a fertile chicken
    }

    public static boolean isPrey(Entity entity) {
        return entity.getPersistentData().getBoolean(TAG);
    }

    @SubscribeEvent
    public static void onFeed(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getTarget() instanceof Mob animal) || !isPrey(animal)) return;
        // in a bucket it would lose the sterile mark and come back as a regular animal
        boolean scoop = animal instanceof Bucketable && event.getItemStack().is(Items.WATER_BUCKET);
        boolean harvest = isHarvest(animal, event.getItemStack());
        if (!scoop && !harvest && !(animal instanceof Animal breeder && breeder.isFood(event.getItemStack()))) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        level.sendParticles(ParticleTypes.SMOKE, animal.getX(), animal.getY() + animal.getBbHeight(), animal.getZ(), 6, 0.2, 0.1, 0.2, 0);
        event.getEntity().displayClientMessage(Component.translatable(scoop ? "message.fossil.prey_bucket" : harvest ? "message.fossil.prey_barren" : "message.fossil.sterile_prey"), true);
        // the client does not know this is prey and has already shown the filled bucket
        if (event.getEntity() instanceof ServerPlayer player) player.containerMenu.sendAllDataToRemote();
    }

    private static boolean isHarvest(Mob animal, ItemStack tool) {
        return animal instanceof IForgeShearable && tool.is(Tags.Items.SHEARS)
                || (animal instanceof Cow || animal instanceof Goat) && tool.is(Items.BUCKET)
                || animal instanceof MushroomCow && tool.is(Items.BOWL);
    }

    @SubscribeEvent
    public static void onBaby(BabyEntitySpawnEvent event) {
        if (isPrey(event.getParentA()) || isPrey(event.getParentB())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (isPrey(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (isPrey(event.getEntity())) event.setCanceled(true);
    }
}
