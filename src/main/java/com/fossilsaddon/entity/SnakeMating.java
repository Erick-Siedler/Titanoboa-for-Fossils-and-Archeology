package com.fossilsaddon.entity;

import com.github.teamfossilsarcheology.fossil.entity.ai.DinoMatingGoal;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.Prehistoric;

/** Allow contact anywhere along the body to prevent both snakes circling while trying to meet head to head. */
class SnakeMating extends DinoMatingGoal {
    private static final int PATIENCE = 800;

    private final Titanoboa male;
    private final double speed;
    private int time;

    SnakeMating(Titanoboa male, double speed) {
        super(male, speed);
        this.male = male;
        this.speed = speed;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        super.start();
        time = 0;
    }

    @Override
    public boolean canContinueToUse() {
        if (time > PATIENCE) {
            male.setMatingCooldown(1200); // could not get there: tries again later
            return false;
        }
        return male.getTarget() == null && super.canContinueToUse();
    }

    @Override
    public void tick() {
        Prehistoric partner = getPartner();
        if (!(partner instanceof Titanoboa female)) return;
        male.getLookControl().setLookAt(female, 10, male.getMaxHeadXRot());
        if (time++ % 10 == 0) male.getNavigation().moveTo(female, speed);
        if (male.distanceToSqr(female) < 64) female.getNavigation().stop(); // wait for the male
        if (!female.isTouching(male.getBoundingBox().inflate(0.3 + 0.4 * male.getScale()))) return;
        female.procreate(male);
        male.procreate(female);
        male.setMatingCooldown(male.getRandom().nextInt(6000) + 6000);
        female.setMatingCooldown(male.getRandom().nextInt(12000) + 24000);
        male.getNavigation().stop();
    }
}
