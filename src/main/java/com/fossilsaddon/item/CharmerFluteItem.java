package com.fossilsaddon.item;

import com.fossilsaddon.client.FluteSound;
import com.fossilsaddon.entity.SnakeCharm;
import com.fossilsaddon.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class CharmerFluteItem extends Item {
    private static final int LONGEST = 72000, HEAR_EVERY = 10, NOTE = 10;
    /** How many ticks of music cost 1 durability. */
    private static final int WEAR = 40;

    public CharmerFluteItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return LONGEST;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.TOOT_HORN;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        int time = LONGEST - left;
        if (level.isClientSide) {
            FluteSound.play(user);
            if (time % NOTE == 0) showNote(level, user, time / NOTE);
        } else if (user instanceof Player player) {
            if (time % HEAR_EVERY == 0) SnakeCharm.play(player);
            if (time % WEAR == WEAR - 1) stack.hurtAndBreak(1, player, broken -> broken.broadcastBreakEvent(broken.getUsedItemHand()));
        }
    }

    private static void showNote(Level level, LivingEntity user, int index) {
        Vec3 end = user.getEyePosition().add(user.getLookAngle().scale(0.8));
        level.addParticle(ParticleTypes.NOTE, end.x, end.y, end.z, index % 24 / 24.0, 0, 0);
    }

    @Override
    public boolean isValidRepairItem(ItemStack flute, ItemStack material) {
        return material.is(ModItems.TITANOBOA_SHED_SKIN.get()) || super.isValidRepairItem(flute, material);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.fossil.charmer_flute").withStyle(ChatFormatting.GRAY));
    }
}
