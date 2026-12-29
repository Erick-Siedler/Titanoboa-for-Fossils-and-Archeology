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
    /** Ticks without a sign of life from the sound before it starts again. */
    private static final int RETRY = 10;
    /** The sound holds its user, so a strong reference here would keep both in memory. */
    private static final Map<LivingEntity, WeakReference<FluteSound>> PLAYING = new WeakHashMap<>();

    private final LivingEntity user;
    private boolean ending;
    private int lastTick;

    private FluteSound(LivingEntity user) {
        super(ModSounds.CHARMER_FLUTE.get(), user.getSoundSource(), user.getRandom());
        this.user = user;
        lastTick = user.tickCount;
        looping = true;
        delay = 0;
        volume = 0.01f;
        follow();
    }

    /**
     * Called on every tick of use. The game may never start the sound (volume at zero, no free channel) or drop it
     * without a warning (sound reload), and in both cases it stops ticking.
     */
    public static void play(LivingEntity user) {
        WeakReference<FluteSound> last = PLAYING.get(user);
        FluteSound current = last == null ? null : last.get();
        if (current != null && !current.ending && user.tickCount - current.lastTick < RETRY) return;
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
        lastTick = user.tickCount;
        follow();
        if (Minecraft.getInstance().options.getSoundSourceVolume(source) <= 0) {
            stop(); // the game has already released the channel: play() starts another one when the volume is back
            return;
        }
        ending |= user.isRemoved() || !user.isAlive() || !user.isUsingItem() || !(user.getUseItem().getItem() instanceof CharmerFluteItem);
        volume = ending ? volume - FADE_OUT : Math.min(1, volume + FADE_IN);
        if (volume <= 0) {
            volume = 0;
            stop();
        }
    }
}
