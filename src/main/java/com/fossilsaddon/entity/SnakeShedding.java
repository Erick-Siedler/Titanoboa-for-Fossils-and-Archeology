package com.fossilsaddon.entity;

import com.fossilsaddon.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;

/** Shed at each growth stage and periodically in adulthood. */
class SnakeShedding {
    /** Ticks between sheds of an adult: 5 in-game days. */
    private static final int INTERVAL = 5 * 24000;
    private static final int MAX_NEAR = 4;
    private static final String[] STAGES = {"baby", "teen", "adult"};

    private final Titanoboa snake;
    private int stage = -1, timer;
    /** Look of the skin about to come off; empty = none. */
    private String look = "";

    SnakeShedding(Titanoboa snake) {
        this.snake = snake;
    }

    void tick() {
        int now = snake.isBaby() ? 0 : snake.isTeen() ? 1 : 2;
        if (stage < 0) {
            timer = INTERVAL / 2 + snake.getRandom().nextInt(INTERVAL / 2); // so they do not all shed together
        } else if (now > stage) {
            look = snake.getColor().prefix + STAGES[stage]; // the skin that comes off is from the previous stage
            timer = INTERVAL;
        }
        stage = now;
        if (now == 2 && look.isEmpty() && --timer <= 0) {
            look = snake.getTextureVariant();
            timer = INTERVAL;
        }
        if (!look.isEmpty() && snake.tickCount % 10 == 0 && canShed()) shed();
    }

    /** Movement separates the body from the stationary skin. */
    private boolean canShed() {
        return snake.onGround() && !snake.isInWater() && !snake.isWeak() && !snake.isSleeping() && !snake.isCoiling() && snake.spine.isReady()
                && snake.getLastStep() > 0.02 * snake.getScale()
                && snake.level().getEntitiesOfClass(ShedSkin.class, snake.getBoundingBox().inflate(24)).size() < MAX_NEAR;
    }

    private void shed() {
        ShedSkin skin = ModEntities.SHED_SKIN.get().create(snake.level());
        if (skin == null) return;
        skin.copy(snake, look);
        if (!snake.level().addFreshEntity(skin)) return;
        look = "";
        snake.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 1, 0.6f);
    }

    void save(CompoundTag tag) {
        tag.putInt("ShedStage", stage);
        tag.putInt("ShedTimer", timer);
        tag.putString("ShedLook", look);
    }

    void load(CompoundTag tag) {
        stage = tag.contains("ShedStage") ? tag.getInt("ShedStage") : -1;
        timer = tag.getInt("ShedTimer");
        look = tag.getString("ShedLook");
    }
}
