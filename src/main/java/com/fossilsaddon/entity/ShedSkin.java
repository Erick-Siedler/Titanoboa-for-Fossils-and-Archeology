package com.fossilsaddon.entity;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.network.NetworkHooks;

import java.util.Arrays;

public class ShedSkin extends Entity implements IEntityAdditionalSpawnData {
    private static final int RINGS = SnakeSpine.SLICES + 1;

    /** Packed XYZ triples in blocks relative to the skin origin. */
    private float[] joints = new float[0];
    private float size = 1, headYaw, headTilt;
    private String look = "male";
    private final Part[] parts = new Part[SnakeSpine.BONES];

    private int owner = -1;
    private boolean withered;
    private final float[] flat = new float[RINGS], oldFlat = new float[RINGS];

    public ShedSkin(EntityType<? extends ShedSkin> type, Level level) {
        super(type, level);
        for (int i = 0; i < parts.length; i++) parts[i] = new Part(this);
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    void copy(Titanoboa snake, String look) {
        setPos(snake.position());
        this.look = look;
        size = snake.getScale();
        headYaw = snake.yHeadRot;
        headTilt = snake.spine.headTilt(1);
        owner = snake.getId();
        joints = new float[RINGS * 3];
        for (int i = 0; i < RINGS; i++) {
            Vec3 joint = snake.spine.joint(i, 1).subtract(position());
            joints[i * 3] = (float) joint.x;
            joints[i * 3 + 1] = (float) joint.y;
            joints[i * 3 + 2] = (float) joint.z;
        }
        placeParts();
    }

    public boolean isReady() {
        return joints.length == RINGS * 3;
    }

    public Vec3 joint(int ring) {
        return new Vec3(joints[ring * 3], joints[ring * 3 + 1], joints[ring * 3 + 2]);
    }

    public float getSize() {
        return size;
    }

    public float getHeadYaw() {
        return headYaw;
    }

    public float getHeadTilt() {
        return headTilt;
    }

    public float getFlat(int ring, float partialTick) {
        return Mth.lerp(partialTick, oldFlat[ring], flat[ring]);
    }

    public ResourceLocation getTexture() {
        return FossilsAddon.id("textures/entity/titanoboa_shed/titanoboa_shed_" + look + ".png");
    }

    @Override
    public void tick() {
        baseTick();
        if (level().isClientSide) {
            wither();
        } else if (!isReady() || tickCount % 40 == 0 && isFloating()) {
            if (isReady()) dropAll();
            discard();
        }
    }

    private void wither() {
        System.arraycopy(flat, 0, oldFlat, 0, RINGS);
        if (!isReady() || withered) return;
        boolean inside = level().getEntity(owner) instanceof Titanoboa snake && snake.isAlive() && snake.spine.isReady();
        if (!inside) {
            Arrays.fill(flat, 1);
            withered = true;
            if (tickCount <= 2) Arrays.fill(oldFlat, 1); // old skin, already withered
            return;
        }
        SnakeSpine spine = ((Titanoboa) level().getEntity(owner)).spine;
        double reach = 0.45 * size;
        withered = true;
        for (int i = 0; i < RINGS; i++) {
            if (flat[i] >= 1) continue;
            withered = false;
            Vec3 here = position().add(joint(i));
            boolean covered = false;
            for (int k = 0; k < RINGS && !covered && flat[i] == 0; k++) covered = spine.joint(k, 1).distanceToSqr(here) < reach * reach;
            if (!covered) flat[i] = Math.min(1, flat[i] + 1 / 25f);
        }
    }

    private boolean isFloating() {
        for (Part part : parts) if (!level().noCollision(null, part.getBoundingBox().move(0, -0.6, 0))) return false;
        return !level().containsAnyLiquid(getBoundingBox().inflate(0.5));
    }

    private ItemStack loot() {
        return new ItemStack(ModItems.TITANOBOA_SHED_SKIN.get(), look.endsWith("baby") ? 1 : look.endsWith("teen") ? 2 : 3);
    }

    private void dropAll() {
        spawnAtLocation(loot(), 0.2f);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!level().isClientSide && isAlive()) {
            ItemStack stack = loot();
            level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1, 1);
            discard();
            if (!player.addItem(stack)) player.drop(stack, false);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source) || level().isClientSide || !isAlive()) return false;
        dropAll();
        level().playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.NEUTRAL, 1, 0.8f);
        discard();
        return true;
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    private void placeParts() {
        if (!isReady()) return;
        for (int i = 0; i < parts.length; i++) {
            Vec3 start = joint(SnakeSpine.firstSlice(i)), end = joint(SnakeSpine.firstSlice(i + 1));
            parts[i].width = Math.max(SnakeSpine.WIDTHS[i], SnakeSpine.BONE_LENGTHS[i] * 0.8) / 16 * size;
            parts[i].height = Math.max(SnakeSpine.HEIGHTS[i] * 0.35 / 16 * size, 0.1) + Math.abs(start.y - end.y);
            Vec3 middle = position().add(start.lerp(end, 0.5));
            parts[i].setPos(middle.x, getY() + Math.min(start.y, end.y), middle.z);
            parts[i].setOldPosAndRot();
        }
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

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(14 * size);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double range = 48 + 48 * size;
        return distance < range * range;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        int[] data = tag.getIntArray("Body");
        joints = new float[data.length];
        for (int i = 0; i < data.length; i++) joints[i] = Float.intBitsToFloat(data[i]);
        size = tag.getFloat("Size");
        headYaw = tag.getFloat("HeadYaw");
        headTilt = tag.getFloat("HeadTilt");
        if (tag.contains("Look")) look = tag.getString("Look");
        placeParts();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        int[] data = new int[joints.length];
        for (int i = 0; i < data.length; i++) data[i] = Float.floatToIntBits(joints[i]);
        tag.putIntArray("Body", data);
        tag.putFloat("Size", size);
        tag.putFloat("HeadYaw", headYaw);
        tag.putFloat("HeadTilt", headTilt);
        tag.putString("Look", look);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buffer) {
        buffer.writeVarInt(joints.length);
        for (float value : joints) buffer.writeFloat(value);
        buffer.writeFloat(size).writeFloat(headYaw).writeFloat(headTilt);
        buffer.writeInt(owner);
        buffer.writeUtf(look);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buffer) {
        joints = new float[Mth.clamp(buffer.readVarInt(), 0, RINGS * 3)];
        for (int i = 0; i < joints.length; i++) joints[i] = buffer.readFloat();
        size = buffer.readFloat();
        headYaw = buffer.readFloat();
        headTilt = buffer.readFloat();
        owner = buffer.readInt();
        look = buffer.readUtf();
        placeParts();
    }

    private static class Part extends PartEntity<ShedSkin> {
        private double width, height;

        Part(ShedSkin skin) {
            super(skin);
        }

        @Override
        protected AABB makeBoundingBox() {
            return new AABB(getX() - width / 2, getY(), getZ() - width / 2, getX() + width / 2, getY() + height, getZ() + width / 2);
        }

        @Override
        public InteractionResult interact(Player player, InteractionHand hand) {
            return getParent().interact(player, hand);
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return getParent().hurt(source, amount);
        }

        @Override
        public boolean isPickable() {
            return getParent().isAlive();
        }

        @Override
        public boolean is(Entity entity) {
            return this == entity || getParent() == entity;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        protected void defineSynchedData() {
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
        }
    }
}
