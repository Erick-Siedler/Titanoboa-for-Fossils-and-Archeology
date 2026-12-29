package com.fossilsaddon.entity;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.block.HeatedPlatformBlock;
import com.fossilsaddon.registry.ModSounds;
import com.github.teamfossilsarcheology.fossil.entity.ai.DinoFollowOwnerGoal;
import com.github.teamfossilsarcheology.fossil.entity.ai.DinoHurtByTargetGoal;
import com.github.teamfossilsarcheology.fossil.entity.ai.DinoOwnerHurtByTargetGoal;
import com.github.teamfossilsarcheology.fossil.entity.ai.DinoOwnerHurtTargetGoal;
import com.github.teamfossilsarcheology.fossil.entity.ai.DinoPanicGoal;
import com.github.teamfossilsarcheology.fossil.entity.ai.DinoStayGoal;
import com.github.teamfossilsarcheology.fossil.entity.animation.AnimationInfo;
import com.github.teamfossilsarcheology.fossil.entity.animation.ServerAnimationInfo;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.Prehistoric;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricEntityInfo;
import com.github.teamfossilsarcheology.fossil.util.Gender;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.system.SleepSystem;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.DinosaurEgg;
import org.jetbrains.annotations.NotNull;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricEntityInfoAI;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;

/** Base stats and diet come from data/fossil/entity_info/titanoboa.json. */
public class Titanoboa extends Prehistoric {
    public static final PrehistoricEntityInfo INFO = PrehistoricEntityInfo.valueOf("TITANOBOA");

    /** Days until teen and adult; the same as in titanoboa.json (a test checks it). */
    public static final int TEEN_DAYS = 5, ADULT_DAYS = 10;
    public static final float FEMALE_SCALE = 1.15f;
    private static final int MAX_AIR = 5 * 60 * 20;

    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(Titanoboa.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> COILING = SynchedEntityData.defineId(Titanoboa.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DANCING = SynchedEntityData.defineId(Titanoboa.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.titanoboa.idle");

    public final SnakeSpine spine = new SnakeSpine();
    private final TitanoboaPart[] parts = new TitanoboaPart[SnakeSpine.BONES];
    private double lastStep;

    private static final byte BITE = 100, CHEW = 101, CHEW_AT_FEEDER = 102;
    private int biteStart = -1000, chewStart = -1000, feederStart = -1000;
    final SnakeEating eating = new SnakeEating(this);
    private final SnakeShedding shedding = new SnakeShedding(this);
    final SnakeCharm charm = new SnakeCharm(this);
    boolean atFeeder;
    /** Initialized by the superclass constructor. A field initializer would overwrite it. */
    private BodyRotationControl bodyControl;
    boolean warming;
    boolean travelling;
    /** Allow a two-block climb when exiting water. */
    boolean stepFromWater;
    private static final int BODY_MEAT = 4;
    private static final int HAUL_TIME = 6;
    private static final double HAUL_SPEED = 0.12;
    private int haul;
    /** Fall of the weakened state, from 0 (upright) to 1 (fallen). Client only. */
    private float fall, oldFall;
    /** Head raised at the feeder and sleep, from 0 to 1. Client only. */
    private float raised, oldRaised, asleep, oldAsleep;

    private float dance, oldDance, groove, oldGroove;
    private int danceTime;

    public Titanoboa(EntityType<? extends Titanoboa> type, Level level) {
        super(type, level);
        setPathfindingMalus(BlockPathTypes.WATER, 0);
        moveControl = new SnakeMovement.Move(this);
        for (int i = 0; i < parts.length; i++) parts[i] = new TitanoboaPart(this, i);
        // Server and client must reserve the same consecutive part IDs
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Prehistoric.createAttributes().add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override
    public PrehistoricEntityInfo info() {
        return INFO;
    }

    @Override
    protected void registerGoals() {
        matingGoal = new SnakeMating(this, 1);
        double hurry = attributes().sprintMod();
        goalSelector.addGoal(0, new SnakeMovement.Breathe(this));
        goalSelector.addGoal(1, new SnakeCharm.Listen(this, hurry));
        goalSelector.addGoal(1, new SnakeSleep.Coil(this)); // coiling takes priority over STAY
        goalSelector.addGoal(1, new SnakeSleep.Rest(this));
        goalSelector.addGoal(2, new DinoStayGoal(this));
        goalSelector.addGoal(3, new DinoPanicGoal(this, hurry));
        goalSelector.addGoal(4, new SnakeHunting.Bite(this, hurry));
        goalSelector.addGoal(5, new SnakeEating.Drops(this));
        goalSelector.addGoal(6, new SnakeEating.Feeder(this));
        goalSelector.addGoal(7, new DinoFollowOwnerGoal(this, hurry, 8, 4, false));
        goalSelector.addGoal(7, new SnakeShade(this));
        goalSelector.addGoal(8, matingGoal);
        goalSelector.addGoal(8, new WarmUpGoal(this));
        goalSelector.addGoal(8, new SnakeBedtime(this));
        goalSelector.addGoal(8, new SnakeBask(this));
        goalSelector.addGoal(8, new SnakePlay(this, hurry - 0.15));
        goalSelector.addGoal(9, new SnakeMovement.Wander(this));
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(11, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new DinoOwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new DinoOwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new DinoHurtByTargetGoal(this));
        targetSelector.addGoal(4, new SnakeHunting.HuntFood(this));
        targetSelector.addGoal(5, new SnakeHunting.HuntAnything(this));
    }

    boolean isDancing() {
        return entityData.get(DANCING);
    }

    void setDancing(boolean dancing) {
        entityData.set(DANCING, dancing);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && charm != null && charm.spares(target)) return;
        super.setTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() != null) charm.breakSpell();
        return super.hurt(source, amount);
    }

    public float getDance(float partialTick) {
        return Mth.lerp(partialTick, oldDance, dance);
    }

    public float getGroove(float partialTick) {
        return Mth.lerp(partialTick, oldGroove, groove);
    }

    public float getDanceTime(float partialTick) {
        return (danceTime + partialTick) / 20;
    }

    /** Include the body in F&A's prey size check. The main hitbox covers only the head. */
    @Override
    public float getTargetScale() {
        return 6;
    }

    @Override
    public ServerAnimationInfo startAttack() {
        level().broadcastEntityEvent(this, BITE);
        return super.startAttack();
    }

    @Override
    public AnimationInfo nextEatingAnimation() {
        if (!level().isClientSide) level().broadcastEntityEvent(this, atFeeder ? CHEW_AT_FEEDER : CHEW);
        return super.nextEatingAnimation();
    }

    /** Ignore the 75% hunger threshold until the current meal ends. */
    @Override
    public boolean isHungry() {
        return super.isHungry() || eating != null && eating.isFilling();
    }

    public boolean needsToHunt() {
        return super.isHungry() && !eating.hasFoodNear();
    }

    private void crumbs() {
        int time = tickCount - chewStart;
        if (time != 11 && time != 21) return;
        Vec3 mouth = new Vec3(0, 0, 0.45 * getScale()).yRot(-yHeadRot * Mth.DEG_TO_RAD).add(getX(), getY() + 0.25 * getScale() + raised, getZ());
        for (int i = 0; i < 8; i++) {
            level().addParticle(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.BEEF)), mouth.x, mouth.y, mouth.z,
                    (random.nextDouble() - 0.5) * 0.15, 0.1, (random.nextDouble() - 0.5) * 0.15);
        }
        level().playLocalSound(mouth.x, mouth.y, mouth.z, SoundEvents.GENERIC_EAT, getSoundSource(), 0.7f, 0.7f + 0.2f * random.nextFloat(), false);
    }

    /** Account for body width when F&A calculates meat drops from the head hitbox. */
    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean byPlayer) {
        super.dropCustomDeathLoot(source, looting, byPlayer);
        int extra = Math.round(BODY_MEAT * getGrowth());
        if (extra > 0) spawnAtLocation(new ItemStack(isOnFire() ? INFO.cookedFoodItem : INFO.foodItem, extra));
    }

    @Override
    public void procreate(Prehistoric other) {
        if (isFemale() && other instanceof Titanoboa male) TitanoboaEggs.lay(this, male, () -> super.procreate(other));
        else super.procreate(other);
    }

    Vec3 layingSpot() {
        Vec3 spot = spine.isReady() ? spine.boneStart(7) : position();
        AABB egg = new AABB(spot.x - 0.25, spot.y + 0.05, spot.z - 0.25, spot.x + 0.25, spot.y + 0.55, spot.z + 0.25);
        return level().noCollision(null, egg) && !level().containsAnyLiquid(egg) ? spot.add(0, 0.05, 0) : position();
    }

    boolean isTouching(AABB box) {
        if (box.intersects(getBoundingBox())) return true;
        for (TitanoboaPart part : parts) if (box.intersects(part.getBoundingBox())) return true;
        return false;
    }

    boolean isBodyWarm() {
        for (TitanoboaPart part : parts) {
            AABB box = part.getBoundingBox();
            if (HeatedPlatformBlock.isHot(level(), BlockPos.containing(box.getCenter().x, box.minY + 0.05, box.getCenter().z))) return true;
        }
        return false;
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return !(other instanceof DinosaurEgg) && super.canCollideWith(other);
    }

    @Override
    protected @NotNull SleepSystem createSleepSystem() {
        return new SnakeSleep(this);
    }

    @Override
    public PrehistoricEntityInfoAI.Activity aiActivityType() {
        return isAlbino() ? PrehistoricEntityInfoAI.Activity.NOCTURNAL : super.aiActivityType();
    }

    SnakeSleep sleep() {
        return (SnakeSleep) sleepSystem;
    }

    boolean isCoiling() {
        return entityData.get(COILING);
    }

    @Override
    protected Pose getTargetPose() {
        return Pose.STANDING;
    }

    @Override
    public boolean eatItem(ItemStack stack) {
        boolean ate = super.eatItem(stack);
        if (ate && !level().isClientSide) level().broadcastEntityEvent(this, CHEW);
        return ate;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == BITE) biteStart = tickCount;
        else if (id == CHEW) chewStart = tickCount;
        else if (id == CHEW_AT_FEEDER) chewStart = feederStart = tickCount;
        else super.handleEntityEvent(id);
    }

    public float getBiteTime(float partialTick) {
        return (tickCount - biteStart + partialTick) / 20;
    }

    public float getChewTime(float partialTick) {
        return (tickCount - chewStart + partialTick) / 20;
    }

    public float getFall(float partialTick) {
        return Mth.lerp(partialTick, oldFall, fall);
    }

    public float getRaised(float partialTick) {
        return Mth.lerp(partialTick, oldRaised, raised);
    }

    public float getAsleep(float partialTick) {
        return Mth.lerp(partialTick, oldAsleep, asleep);
    }

    @Override
    public void lookAt(Entity target, float maxYaw, float maxPitch) {
        getLookControl().setLookAt(target, maxYaw, maxPitch);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.TITANOBOA_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.TITANOBOA_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.TITANOBOA_DEATH.get();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(COLOR, 0);
        entityData.define(COILING, false);
        entityData.define(DANCING, false);
    }

    public boolean isFemale() {
        return getGender() == Gender.FEMALE;
    }

    @Override
    public void setGender(Gender gender) {
        super.setGender(gender);
        refreshDimensions();
    }

    public boolean isAlbino() {
        return getColor() == SnakeColor.ALBINO;
    }

    public boolean isMelanistic() {
        return getColor() == SnakeColor.MELANISTIC;
    }

    public SnakeColor getColor() {
        return SnakeColor.byIndex(entityData.get(COLOR));
    }

    public void setColor(SnakeColor color) {
        entityData.set(COLOR, color.ordinal());
    }

    /** 0 = newborn, 1 = adult. */
    public float getGrowth() {
        return Mth.clamp(getAge() / (float) data().adultAgeInTicks(), 0, 1);
    }

    @Override
    public void updateAbilities() {
        super.updateAbilities();
        if (getHealth() > getMaxHealth()) setHealth(getMaxHealth());
    }

    public String getTextureVariant() {
        String look = isBaby() ? "baby" : isTeen() ? "teen" : isFemale() ? "female" : "male";
        return getColor().prefix + look;
    }

    public ResourceLocation getTexture() {
        return FossilsAddon.id("textures/entity/titanoboa/titanoboa_" + getTextureVariant() + (isWeak() || isSleeping() ? "_sleeping" : "") + ".png");
    }

    @Override
    public void refreshTexturePath() {
        if (!level().isClientSide) return;
        textureLocation = getTexture();
        refreshDimensions();
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        setColor(SnakeColor.roll(random, SnakeColor.ALBINO.chance, SnakeColor.MELANISTIC.chance));
        return super.finalizeSpawn(level, difficulty, reason, data, tag);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        getColor().save(tag);
        tag.putIntArray("Body", spine.save(this));
        shedding.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("YBodyRot", Tag.TAG_FLOAT)) { // F&A reads these angles without the decimals
            yBodyRot = tag.getFloat("YBodyRot");
            yHeadRot = tag.getFloat("YHeadRot");
        }
        if (tag.contains("AgeTicks")) readOldSave(tag);
        setColor(SnakeColor.load(tag));
        spine.load(tag.getIntArray("Body"), this);
        shedding.load(tag);
    }

    /** Migrate saves from before F&A integration. */
    private void readOldSave(CompoundTag tag) {
        float saved = tag.contains("Health") ? tag.getFloat("Health") : getMaxHealth();
        setAgeInTicks(tag.getInt("AgeTicks"));
        setHealth(saved); // the game itself caps it at the maximum for the age
        if (tag.contains("Female")) setGender(tag.getBoolean("Female") ? Gender.FEMALE : Gender.MALE);
        yBodyRot = yHeadRot = getYRot();
    }

    @Override
    public float getGenderedScale() {
        return isFemale() ? FEMALE_SCALE : 1;
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return size.height * 0.6f;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // The body is much bigger than the hitbox: otherwise it vanishes when the head leaves the screen
        return getBoundingBox().inflate(14 * getScale());
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double range = 48 + 96 * getScale();
        return distance < range * range;
    }

    @Override
    public void tick() {
        super.tick();
        lastStep = Math.sqrt((getX() - xo) * (getX() - xo) + (getZ() - zo) * (getZ() - zo));
        if (level().isClientSide) {
            oldFall = fall;
            fall = Mth.clamp(fall + (isWeak() ? 1 / 15f : -1 / 24f), 0, 1); // falls like F&A's creatures and gets up more slowly
            oldRaised = raised;
            raised = Mth.clamp(raised + (tickCount - feederStart < 36 ? 1 / 12f : -1 / 20f), 0, 1);
            oldAsleep = asleep;
            asleep = Mth.clamp(asleep + (isSleeping() ? 1 / 30f : -1 / 15f), 0, 1);
            oldDance = dance;
            // Rise over 3 s, lower over 3.5 s or faster when moving
            dance = Mth.clamp(dance + (isDancing() ? 1 / 64f : lastStep > 0.03 * getScale() ? -1 / 25f : -1 / 70f), 0, 1);
            oldGroove = groove;
            groove = Mth.clamp(groove + (isDancing() && dance > 0.5f ? 1 / 60f : isDancing() ? 0 : -1 / 50f), 0, 1);
            danceTime = dance > 0 ? danceTime + 1 : 0;
            crumbs();
        }
        spine.tick(this);
        for (TitanoboaPart part : parts) part.follow(spine, getScale());
    }

    @Override
    public int getMaxFallDistance() {
        return getCurrentOrder() == OrderType.FOLLOW ? 3 : 2;
    }

    double getLastStep() {
        return lastStep;
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    /** Search once around the whole body: Forge walks through every body part in the world on each search. */
    @Override
    protected void pushEntities() {
        if (!isAlive()) return;
        AABB body = getBoundingBox();
        for (TitanoboaPart part : parts) body = body.minmax(part.getBoundingBox());
        for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, body, other -> !(other instanceof Titanoboa || other instanceof DinosaurEgg)
                && other.isPushable() && !other.noPhysics && !other.isPassenger()
                && (level().isClientSide ? other instanceof Player player && player.isLocalPlayer() : !(other instanceof Player)))) {
            pushFrom(getBoundingBox(), other);
            for (TitanoboaPart part : parts) pushFrom(part.getBoundingBox(), other);
        }
    }

    private void pushFrom(AABB box, LivingEntity other) {
        if (box.intersects(other.getBoundingBox())) {
            double dx = other.getX() - box.getCenter().x, dz = other.getZ() - box.getCenter().z;
            double distance = Math.max(Math.sqrt(dx * dx + dz * dz), 0.01);
            double strength = 0.08 * getScale();
            other.push(dx / distance * strength, 0, dz / distance * strength);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        if (!spine.isReady()) spine.tick(this); // the client receives the body already in the right place
        return super.getAddEntityPacket();
    }

    @Override
    public void saveAdditionalSpawnData(FriendlyByteBuf buffer) {
        super.saveAdditionalSpawnData(buffer);
        writeBody(buffer);
    }

    @Override
    public void loadAdditionalSpawnData(FriendlyByteBuf buffer) {
        super.loadAdditionalSpawnData(buffer);
        readBody(buffer);
    }

    public void writeBody(FriendlyByteBuf buffer) {
        int[] body = spine.save(this);
        buffer.writeVarInt(body.length);
        for (int value : body) buffer.writeInt(value);
    }

    public void readBody(FriendlyByteBuf buffer) {
        int[] body = new int[Mth.clamp(buffer.readVarInt(), 0, 4096)];
        for (int i = 0; i < body.length; i++) body[i] = buffer.readInt();
        spine.load(body, this);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        if (isInWater() && isHeadAtSurface()) setAirSupply(getMaxAirSupply());
        // Resting underwater would prevent surfacing on STAY
        boolean needsAir = SnakeMovement.Breathe.needsAir(this);
        if (needsAir) sitSystem.setSitting(false);
        // SnakeSleep handles idle rest on land
        sitSystem.setDisabled(needsAir || charm.isListening() || sleep().isCoiling() || getCurrentOrder() == OrderType.WANDER && !isInWater());
        entityData.set(COILING, sleep().isWinding());
        eating.tick();
        shedding.tick();
    }

    /**
     * Climbs one block without jumping, even from mud, which is lower than a full block. The pathfinder plans steps of
     * the same height. F&A changes this value to 0.6 every tick.
     */
    @Override
    public float maxUpStep() {
        return stepFromWater ? 2 : 1.125f;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return bodyControl = new SnakeMovement.Body(this);
    }

    /** Keep moving until the coil is complete, even when sitting or asleep. */
    @Override
    protected float tickHeadTurn(float yaw, float step) {
        bodyControl.clientTick();
        return step;
    }

    @Override
    public int getMaxHeadYRot() {
        return 45;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new SnakeMovement.Navigation(this, level);
    }

    boolean isHaulingOut() {
        return haul > 0;
    }

    @Override
    public void travel(Vec3 input) {
        if (isControlledByLocalInstance() && (isInWater() || isHaulingOut())) {
            moveRelative(getSpeed(), isImmobile() ? Vec3.ZERO : input);
            boolean below = !isImmobile() && moveControl instanceof SnakeMovement.Move control && control.isBelowShore();
            // Clear the bank before resuming normal movement
            if (isHaulingOut()) setDeltaMovement(getDeltaMovement().x, below ? HAUL_SPEED : 0, getDeltaMovement().z);
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9));
            if (below && horizontalCollision) haul = HAUL_TIME;
            else if (haul > 0) haul--;
        } else {
            super.travel(input);
        }
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    /** The vanilla eye offset exceeds the height of a hatchling at the surface. */
    private boolean isHeadAtSurface() {
        double top = getEyeY() + 0.12;
        BlockPos nose = BlockPos.containing(getX(), top, getZ());
        FluidState fluid = level().getFluidState(nose);
        return fluid.isEmpty() ? level().getBlockState(nose).getCollisionShape(level(), nose).isEmpty()
                : nose.getY() + fluid.getHeight(level(), nose) < top;
    }

    @Override
    public int getMaxAirSupply() {
        return MAX_AIR;
    }

    @Override
    protected int increaseAirSupply(int air) {
        return getMaxAirSupply();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // snakes have no footsteps
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 5, state -> state.setAndContinue(IDLE)));
    }
}
