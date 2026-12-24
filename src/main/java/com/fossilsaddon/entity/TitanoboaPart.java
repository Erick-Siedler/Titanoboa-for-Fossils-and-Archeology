package com.fossilsaddon.entity;

import com.fossilsaddon.FossilsAddon;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID)
public class TitanoboaPart extends PartEntity<Titanoboa> {
    private final int bone;
    private double width, height;

    public TitanoboaPart(Titanoboa snake, int bone) {
        super(snake);
        this.bone = bone;
    }

    void follow(SnakeSpine spine, float scale) {
        Vec3 start = spine.boneStart(bone), end = spine.boneStart(bone + 1), middle = start.lerp(end, 0.5);
        width = Math.max(SnakeSpine.WIDTHS[bone], SnakeSpine.BONE_LENGTHS[bone] * 0.8) / 16 * scale;
        height = SnakeSpine.HEIGHTS[bone] / 16 * scale + Math.abs(start.y - end.y) * 0.6;
        setOldPosAndRot();
        setPos(middle.x, Math.min(start.y, end.y) + Math.abs(start.y - end.y) * 0.2, middle.z);
    }

    @Override
    protected AABB makeBoundingBox() {
        double half = width / 2;
        return new AABB(getX() - half, getY(), getZ() - half, getX() + half, getY() + height, getZ() + half);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().hurt(source, amount);
    }

    /** Forward interactions on body parts to the parent entity. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void clickOnBody(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof TitanoboaPart part)) return;
        event.setCanceled(true);
        event.setCancellationResult(event.getEntity().interactOn(part.getParent(), event.getHand()));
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
