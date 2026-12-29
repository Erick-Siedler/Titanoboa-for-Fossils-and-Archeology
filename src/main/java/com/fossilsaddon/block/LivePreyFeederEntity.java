package com.fossilsaddon.block;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.entity.SterilePrey;
import com.fossilsaddon.entity.Titanoboa;
import com.fossilsaddon.registry.ModBlocks;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.Prehistoric;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricEntityInfoAI;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricSwimming;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.VanillaEntityInfo;
import com.github.teamfossilsarcheology.fossil.food.FoodMappings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class LivePreyFeederEntity extends BlockEntity {
    /** Animals whose DNA works; the list is in data/fossil/tags/entity_types/live_prey.json. */
    private static final TagKey<EntityType<?>> LIVE_PREY = TagKey.create(Registries.ENTITY_TYPE, FossilsAddon.id("live_prey"));
    /** The ones that work when the feeder is underwater: live_prey_aquatic.json. */
    private static final TagKey<EntityType<?>> AQUATIC_PREY = TagKey.create(Registries.ENTITY_TYPE, FossilsAddon.id("live_prey_aquatic"));
    public static final int PREYS_PER_DNA = 3, MAX_PREYS = 15;
    private static final int RANGE = 16, MAX_LOOSE = 6;
    private static final int RELEASE = 8, CLOSE = 34;

    @Nullable
    private EntityType<?> kind;
    private int preys, timer = -1, wait = 20;
    @Nullable
    private UUID lastPrey;
    /** Last prey released, so the client can show it growing. */
    private int bornId = -1;
    private long bornAt;
    private float open, oldOpen;
    private final LazyOptional<IItemHandler> funnel = LazyOptional.of(Funnel::new);

    public LivePreyFeederEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.LIVE_PREY_FEEDER_ENTITY.get(), pos, state);
    }

    @Nullable
    static EntityType<?> preyOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (VanillaEntityInfo info : VanillaEntityInfo.values()) {
            if (info.dnaItem != null && stack.is(info.dnaItem)) return info.entityType().is(LIVE_PREY) || info.entityType().is(AQUATIC_PREY) ? info.entityType() : null;
        }
        return null;
    }

    private boolean isUnderwater() {
        return getBlockState().getValue(LivePreyFeederBlock.WATERLOGGED);
    }

    private boolean fitsPlace(EntityType<?> type) {
        return type.is(isUnderwater() ? AQUATIC_PREY : LIVE_PREY);
    }

    Component refuse(ItemStack stack) {
        EntityType<?> type = preyOf(stack);
        String reason = type == null ? "wrong_dna" : fitsPlace(type) ? "full" : isUnderwater() ? "only_aquatic" : "only_land";
        return Component.translatable("message.fossil.live_prey_feeder." + reason);
    }

    boolean canTake(ItemStack stack) {
        EntityType<?> type = preyOf(stack);
        return type != null && fitsPlace(type) && preys + PREYS_PER_DNA <= MAX_PREYS && (preys == 0 || type == kind);
    }

    void take(ItemStack stack) {
        kind = preyOf(stack);
        preys += PREYS_PER_DNA;
        updateTank();
    }

    /** Only whole DNA comes back: one that has already released prey is spent. */
    ItemStack unusedDna() {
        for (VanillaEntityInfo info : VanillaEntityInfo.values()) {
            if (info.dnaItem != null && info.entityType() == kind) return new ItemStack(info.dnaItem, preys / PREYS_PER_DNA);
        }
        return ItemStack.EMPTY;
    }

    Component describe() {
        return preys == 0 || kind == null ? Component.translatable("message.fossil.live_prey_feeder.empty")
                : Component.translatable("message.fossil.live_prey_feeder.amount", kind.getDescription(), preys, MAX_PREYS);
    }

    private void updateTank() {
        setChanged();
        change(getBlockState().setValue(LivePreyFeederBlock.FUEL, Mth.ceil(preys * 5f / MAX_PREYS)));
    }

    private void change(BlockState state) {
        if (level != null && state != getBlockState()) level.setBlock(worldPosition, state, Block.UPDATE_ALL);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, LivePreyFeederEntity feeder) {
        feeder.tick((ServerLevel) level);
    }

    private void tick(ServerLevel level) {
        if (timer >= 0) {
            timer++;
            if (timer == RELEASE) release(level);
            if (timer >= CLOSE) {
                timer = -1;
                wait = 40;
                openDoor(false);
            }
            return;
        }
        if (--wait > 0) return;
        wait = 20;
        if (getBlockState().getValue(LivePreyFeederBlock.OPEN)) openDoor(false); // the world was closed with the door open
        if (preys <= 0 || kind == null || !fitsPlace(kind) || level.hasNeighborSignal(worldPosition) || hasLoosePrey(level)) return;
        if (!(kind.create(level) instanceof Mob sample)) return;
        placeAtDoor(sample);
        if (!isFrontFree(level, sample) || !isSomeoneHungry(level, sample)) return;
        timer = 0;
        openDoor(true);
    }

    private void openDoor(boolean open) {
        change(getBlockState().setValue(LivePreyFeederBlock.OPEN, open));
        if (level != null) level.playSound(null, worldPosition, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 1.2f);
    }

    /** Wait until the last animal dies or leaves range. */
    private boolean hasLoosePrey(ServerLevel level) {
        Entity last = lastPrey == null ? null : level.getEntity(lastPrey);
        AABB around = new AABB(worldPosition).inflate(RANGE * 1.5);
        if (last != null && last.isAlive() && around.contains(last.position())) return true;
        return level.getEntitiesOfClass(Mob.class, around, SterilePrey::isPrey).size() >= MAX_LOOSE;
    }

    private boolean isSomeoneHungry(ServerLevel level, Mob sample) {
        return !level.getEntitiesOfClass(Prehistoric.class, new AABB(worldPosition).inflate(RANGE), hunter -> {
            if (!hunter.isAlive() || !hunter.isHungry() || hunter.isBaby() || hunter.isImmobile() || hunter.getTarget() != null) return false;
            if (FoodMappings.getMobFoodPoints(sample, hunter.data().diet()) <= 0) return false;
            if (hunter instanceof Titanoboa snake) return snake.needsToHunt();
            if (!canReach(hunter)) return false;
            return hunter.aiAttackType() != PrehistoricEntityInfoAI.Attacking.NONE && hunter.aiResponseType() != PrehistoricEntityInfoAI.Response.SCARED
                    && hunter.getBoundingBox().getSize() * hunter.getTargetScale() >= sample.getBoundingBox().getSize();
        }).isEmpty();
    }

    private boolean isFrontFree(ServerLevel level, Mob prey) {
        return level.noCollision(prey) && (!isUnderwater() || level.getFluidState(prey.blockPosition()).is(FluidTags.WATER));
    }

    /** Titanoboa can trigger both aquatic and land feeders. */
    private boolean canReach(Prehistoric hunter) {
        if (isUnderwater()) return hunter.isInWater() || hunter instanceof PrehistoricSwimming;
        return !(hunter instanceof PrehistoricSwimming swimmer) || swimmer.isAmphibious();
    }

    private void placeAtDoor(Mob prey) {
        Direction front = getBlockState().getValue(LivePreyFeederBlock.FACING);
        Vec3 spot = Vec3.atBottomCenterOf(worldPosition).add(front.getStepX() * (0.52 + prey.getBbWidth() / 2), 0.02, front.getStepZ() * (0.52 + prey.getBbWidth() / 2));
        prey.moveTo(spot.x, spot.y, spot.z, front.toYRot(), 0);
        prey.yBodyRot = prey.yHeadRot = front.toYRot();
    }

    private void release(ServerLevel level) {
        if (kind == null || preys <= 0 || !(kind.create(level) instanceof Mob prey)) return;
        placeAtDoor(prey);
        if (!isFrontFree(level, prey)) return; // someone is standing in front: no DNA is spent
        prey.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPosition), MobSpawnType.SPAWNER, null, null);
        placeAtDoor(prey);
        SterilePrey.mark(prey);
        Direction front = getBlockState().getValue(LivePreyFeederBlock.FACING);
        prey.setDeltaMovement(front.getStepX() * 0.18, isUnderwater() ? 0.05 : 0.3, front.getStepZ() * 0.18);
        if (!level.addFreshEntity(prey)) return;
        lastPrey = prey.getUUID();
        bornId = prey.getId();
        bornAt = level.getGameTime();
        preys--;
        if (preys == 0) kind = null;
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, prey.getX(), prey.getY() + prey.getBbHeight() / 2, prey.getZ(), 10, 0.3, 0.3, 0.3, 0);
        if (isUnderwater()) level.sendParticles(ParticleTypes.BUBBLE, prey.getX(), prey.getY() + prey.getBbHeight() / 2, prey.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
        level.playSound(null, worldPosition, SoundEvents.CHICKEN_EGG, SoundSource.BLOCKS, 0.8f, 0.8f);
        updateTank();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    static void clientTick(Level level, BlockPos pos, BlockState state, LivePreyFeederEntity feeder) {
        feeder.oldOpen = feeder.open;
        feeder.open = Mth.clamp(feeder.open + (state.getValue(LivePreyFeederBlock.OPEN) ? 1 / 7f : -1 / 10f), 0, 1);
    }

    /** 0 = closed, 1 = open. */
    public float getOpen(float partialTick) {
        float t = Mth.lerp(partialTick, oldOpen, open);
        return t * t * (3 - 2 * t);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Preys", preys);
        if (kind != null) tag.putString("Prey", EntityType.getKey(kind).toString());
        if (lastPrey != null) tag.putUUID("LastPrey", lastPrey);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        preys = Mth.clamp(tag.getInt("Preys"), 0, MAX_PREYS);
        kind = EntityType.byString(tag.getString("Prey")).orElse(null);
        lastPrey = tag.hasUUID("LastPrey") ? tag.getUUID("LastPrey") : null;
        if (tag.contains("BornId")) SterilePrey.GROWING.put(tag.getInt("BornId"), tag.getLong("BornAt"));
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this, feeder -> {
            CompoundTag tag = getUpdateTag();
            if (level != null && bornId >= 0 && level.getGameTime() - bornAt < SterilePrey.GROW_TIME) {
                tag.putInt("BornId", bornId);
                tag.putLong("BornAt", bornAt);
            }
            return tag;
        });
    }

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> capability, @Nullable Direction side) {
        return capability == ForgeCapabilities.ITEM_HANDLER ? funnel.cast() : super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        funnel.invalidate();
    }

    /** Input only: DNA becomes fuel right away. */
    private class Funnel implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (!canTake(stack)) return stack;
            if (!simulate) take(stack);
            ItemStack rest = stack.copy();
            rest.shrink(1);
            return rest;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return canTake(stack);
        }
    }
}
