package com.fossilsaddon.client;

import com.fossilsaddon.item.CharmerFluteItem;
import com.fossilsaddon.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.world.entity.LivingEntity;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

public class FluteSound extends AbstractTickableSoundInstance {
    private static final float FADE_IN = 1 / 3f, FADE_OUT = 1 / 12f;
    /** The sound holds its user, so a strong reference here would keep both in memory. */
    private static final Map<LivingEntity, WeakReference<FluteSound>> PLAYING = new WeakHashMap<>();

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
        WeakReference<FluteSound> last = PLAYING.get(user);
        FluteSound current = last == null ? null : last.get();
        if (current != null && !current.ending && !current.isStopped()) return;
        FluteSound sound = new FluteSound(user);
        PLAYING.put(user, new WeakReference<>(sound));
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
        }
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
