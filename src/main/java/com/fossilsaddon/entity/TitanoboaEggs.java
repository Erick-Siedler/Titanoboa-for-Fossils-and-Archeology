package com.fossilsaddon.entity;

import com.fossilsaddon.FossilsAddon;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.DinosaurEgg;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Preserve inherited color probabilities across egg pickup and placement. Unmarked eggs use wild spawn rates. */
@Mod.EventBusSubscriber(modid = FossilsAddon.MOD_ID)
public final class TitanoboaEggs {
    private static final String ALBINO = "TitanoboaAlbinoChance", MELANISTIC = "TitanoboaMelanisticChance";
    private static final float ONE_PARENT = 0.25f, BOTH_PARENTS = 1;

    private record Chances(float albino, float melanistic) {
        static final Chances NONE = new Chances(0, 0);

        static Chances of(Titanoboa female, Titanoboa male) {
            return new Chances(chance(female, male, SnakeColor.ALBINO), chance(female, male, SnakeColor.MELANISTIC));
        }

        private static float chance(Titanoboa female, Titanoboa male, SnakeColor color) {
            boolean hers = female.getColor() == color, his = male.getColor() == color;
            return hers && his ? BOTH_PARENTS : hers || his ? ONE_PARENT : 0;
        }

        static Chances read(CompoundTag tag) {
            return tag == null ? NONE : new Chances(tag.getFloat(ALBINO), tag.getFloat(MELANISTIC));
        }

        void write(CompoundTag tag) {
            if (albino > 0) tag.putFloat(ALBINO, albino);
            if (melanistic > 0) tag.putFloat(MELANISTIC, melanistic);
        }

        boolean isEmpty() {
            return albino <= 0 && melanistic <= 0;
        }
    }

    private static Titanoboa mother;
    private static Chances laid = Chances.NONE;
    /** F&A does not pass the source stack to the placed egg. */
    private static Player placer;
    private static Chances placed = Chances.NONE;
    private static long placedAt;

    private TitanoboaEggs() {
    }

    static void lay(Titanoboa female, Titanoboa male, Runnable laying) {
        mother = female;
        laid = Chances.of(female, male);
        try {
            laying.run();
        } finally {
            mother = null;
        }
    }

    private static boolean isEggItem(ItemStack stack) {
        return !stack.isEmpty() && stack.is(Titanoboa.INFO.eggItem);
    }

    private static void mark(ItemStack stack, Chances chances) {
        if (!chances.isEmpty()) chances.write(stack.getOrCreateTag()); // without this, common eggs keep stacking
    }

    private static boolean isTitanoboaEgg(Entity entity) {
        return entity instanceof DinosaurEgg egg && egg.getPrehistoricEntityInfo() == Titanoboa.INFO;
    }

    private static Chances chancesAt(Level level, Vec3 point) {
        for (DinosaurEgg egg : level.getEntitiesOfClass(DinosaurEgg.class, new AABB(point, point).inflate(1), TitanoboaEggs::isTitanoboaEgg)) {
            if (egg.position().distanceToSqr(point) < 1e-4) return Chances.read(egg.getPersistentData());
        }
        return Chances.NONE;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        Level level = event.getLevel();
        if (level.isClientSide || event.loadedFromDisk()) return;
        if (isTitanoboaEgg(entity)) {
            Chances chances = Chances.NONE;
            if (mother != null) {
                chances = laid;
                entity.setPos(mother.layingSpot());
            } else if (placer != null && placedAt == level.getGameTime() && placer.level() == level && placer.distanceToSqr(entity) < 100) {
                chances = placed;
                placer = null;
            }
            chances.write(entity.getPersistentData());
        } else if (entity instanceof ItemEntity item && isEggItem(item.getItem()) && Chances.read(item.getItem().getTag()).isEmpty()) {
            // Laid straight as an item (F&A option), or an egg that was hit: F&A drops the item half a block to the side
            mark(item.getItem(), mother != null ? laid : chancesAt(level, item.position().subtract(0.5, 1, 0.5)));
        } else if (entity instanceof Titanoboa snake && snake.isBaby()) {
            Chances chances = chancesAt(level, snake.position()); // the egg only disappears after the hatchling shows up
            if (!chances.isEmpty()) snake.setColor(SnakeColor.roll(snake.getRandom(), chances.albino, chances.melanistic));
        }
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        remember(event);
    }

    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        remember(event);
    }

    private static void remember(PlayerInteractEvent event) {
        if (event.getLevel().isClientSide) return;
        placed = isEggItem(event.getItemStack()) ? Chances.read(event.getItemStack().getTag()) : Chances.NONE;
        placer = placed.isEmpty() ? null : event.getEntity();
        placedAt = event.getLevel().getGameTime();
    }

    /** Restore inherited traits when F&A returns a plain egg. */
    @SubscribeEvent
    public static void onPickUp(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer) || !isTitanoboaEgg(event.getTarget()) || !event.getTarget().isAlive()) return;
        Chances chances = Chances.read(event.getTarget().getPersistentData());
        if (chances.isEmpty() || !player.getInventory().getSelected().isEmpty() || player.getAbilities().instabuild) return;
        ItemStack stack = new ItemStack(Titanoboa.INFO.eggItem);
        mark(stack, chances);
        if (!player.getInventory().add(stack)) return;
        event.getTarget().discard();
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!isEggItem(event.getItemStack())) return;
        Chances chances = Chances.read(event.getItemStack().getTag());
        describe(event, "albino", chances.albino);
        describe(event, "melanistic", chances.melanistic);
    }

    private static void describe(ItemTooltipEvent event, String color, float chance) {
        if (chance > 0) event.getToolTip().add(Component.translatable("tooltip.fossil." + color + "_chance", Math.round(chance * 100)).withStyle(ChatFormatting.GRAY));
    }
}
