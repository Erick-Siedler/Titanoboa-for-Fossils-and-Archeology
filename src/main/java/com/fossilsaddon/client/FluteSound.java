package com.fossilsaddon.client;

import com.fossilsaddon.item.CharmerFluteItem;
import com.fossilsaddon.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;

public class FluteSound extends AbstractTickableSoundInstance {
    private static final float FADE_IN = 1 / 3f, FADE_OUT = 1 / 12f;
    private static final Map<LivingEntity, FluteSound> PLAYING = new WeakHashMap<>();

    private final LivingEntity user;
    private boolean ending;

    private FluteSound(LivingEntity user) {
        super(ModSounds.CHARMER_FLUTE.get(), user.getSoundSource(), user.getRandom());
        this.user = user;
        looping = true;
        delay = 0;
        volume = 0.01f;
        follow();
    }

    public static void play(LivingEntity user) {
        FluteSound current = PLAYING.get(user);
        if (current != null && !current.ending && !current.isStopped()) return;
        FluteSound sound = new FluteSound(user);
        PLAYING.put(user, sound);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    private void follow() {
        x = user.getX();
        y = user.getEyeY();
        z = user.getZ();
    }

    @Override
    public void tick() {
        follow();
        ending |= user.isRemoved() || !user.isAlive() || !user.isUsingItem() || !(user.getUseItem().getItem() instanceof CharmerFluteItem);
        volume = ending ? volume - FADE_OUT : Math.min(1, volume + FADE_IN);
        if (volume <= 0) {
            volume = 0;
            stop();
            PLAYING.remove(user, this);
        }
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
