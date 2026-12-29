package com.fossilsaddon.test;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.block.HeatedPlatformBlock;
import com.fossilsaddon.entity.SterilePrey;
import com.fossilsaddon.entity.Titanoboa;
import com.fossilsaddon.registry.ModEntities;
import com.fossilsaddon.registry.ModSounds;
import com.github.teamfossilsarcheology.fossil.block.ModBlocks;
import com.github.teamfossilsarcheology.fossil.block.entity.FeederBlockEntity;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.DinosaurEgg;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.OrderType;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.Prehistoric;
import com.github.teamfossilsarcheology.fossil.entity.prehistoric.base.PrehistoricEntityInfo;
import com.github.teamfossilsarcheology.fossil.item.ModItems;
import com.github.teamfossilsarcheology.fossil.util.Gender;
import com.github.teamfossilsarcheology.fossil.recipe.ModRecipes;
import com.github.teamfossilsarcheology.fossil.tags.ModItemTags;
import com.github.teamfossilsarcheology.fossil.util.TimePeriod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

@GameTestHolder(FossilsAddon.MOD_ID)
@PrefixGameTestTemplate(false)
public class FossilsCreatureTests {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void isOnTheFossilsList(GameTestHelper helper) {
        PrehistoricEntityInfo info = Titanoboa.INFO;
        PrehistoricEntityInfo[] all = PrehistoricEntityInfo.values();
        for (int i = 0; i < all.length; i++) helper.assertTrue(all[i].ordinal() == i, all[i] + " out of order in the list");
        helper.assertTrue(Arrays.asList(all).contains(info) && all.length > 60, "Wrong list: " + all.length);
        helper.assertTrue(info.entityType() == ModEntities.TITANOBOA.get(), "The list points to " + info.entityType());
        helper.assertTrue(info.data() != null && info.data().teenAgeDays() == Titanoboa.TEEN_DAYS && info.data().adultAgeDays() == Titanoboa.ADULT_DAYS,
                "Growth stages do not match titanoboa.json");
        Item[] items = {info.skullBoneItem, info.uniqueBoneItem, info.dnaItem, info.eggItem, info.foodItem, info.cookedFoodItem, info.spawnEggItem};
        for (Item item : items) {
            helper.assertTrue(item != null, "Missing Titanoboa item: " + Arrays.toString(items));
            String model = "/assets/fossil/models/item/" + BuiltInRegistries.ITEM.getKey(item).getPath() + ".json";
            helper.assertTrue(FossilsCreatureTests.class.getResource(model) != null, "Missing model " + model);
        }
        for (String image : new String[]{"entity/egg/egg_titanoboa", "item/eggs/egg_item_titanoboa", "item/dna/titanoboa_dna", "item/meat/titanoboa_meat", "item/meat/titanoboa_cooked",
                "item/bone/titanoboa/skull", "item/bone/titanoboa/unique"}) {
            helper.assertTrue(FossilsCreatureTests.class.getResource("/assets/fossil/textures/" + image + ".png") != null, "Missing image " + image);
        }
        helper.assertTrue(((SpawnEggItem) info.spawnEggItem).getType(null) == ModEntities.TITANOBOA.get(), "F&A's spawn egg spawns something else");
        List<PrehistoricEntityInfo> skeletons = PrehistoricEntityInfo.entitiesWithSkeleton(TimePeriod.values());
        helper.assertTrue(skeletons.contains(info) && skeletons.contains(PrehistoricEntityInfo.MEGALANIA), "Skeletons: " + skeletons);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void itemsAreUsable(GameTestHelper helper) {
        PrehistoricEntityInfo info = Titanoboa.INFO;
        Map<Item, TagKey<Item>> filters = Map.of(info.dnaItem, ModItemTags.FILTER_DNA, info.eggItem, ModItemTags.FILTER_EGGS,
                info.spawnEggItem, ModItemTags.FILTER_EGGS, info.foodItem, ModItemTags.FILTER_MEAT, info.cookedFoodItem, ModItemTags.FILTER_MEAT,
                info.skullBoneItem, ModItemTags.FILTER_BONES, info.uniqueBoneItem, ModItemTags.FILTER_BONES);
        filters.forEach((item, tag) -> helper.assertTrue(new ItemStack(item).is(tag), item + " disappears in the filter " + tag.location()));
        helper.assertTrue(new ItemStack(info.dnaItem).is(ModItemTags.DNA_LIMBLESS), "The embryo in the vat would have legs");
        ServerLevel level = helper.getLevel();
        ItemStack cooked = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SimpleContainer(new ItemStack(info.foodItem)), level)
                .map(recipe -> recipe.getResultItem(level.registryAccess())).orElse(ItemStack.EMPTY);
        helper.assertTrue(cooked.is(info.cookedFoodItem), "The cooked meat became " + cooked);
        for (String id : new String[]{"cooked_titanoboa_from_smoking", "cooked_titanoboa_from_campfire_cooking", "culture_vat/titanoboa_dna"}) {
            helper.assertTrue(level.getRecipeManager().byKey(new ResourceLocation("fossil", id)).isPresent(), "Missing recipe " + id);
        }
        ItemStack hatched = level.getRecipeManager().byKey(new ResourceLocation("fossil", "culture_vat/titanoboa_dna")).orElseThrow().getResultItem(level.registryAccess());
        helper.assertTrue(hatched.is(info.eggItem), "The vat made " + hatched);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "fossils")
    public static void canBeFoundInSurvival(GameTestHelper helper) {
        PrehistoricEntityInfo info = Titanoboa.INFO;
        ServerLevel level = helper.getLevel();
        Set<Item> bones = Set.of(info.skullBoneItem, info.uniqueBoneItem);
        BlockState fossil = BuiltInRegistries.BLOCK.get(new ResourceLocation("fossil", "fossil_stone")).defaultBlockState();
        int found = 0, anyBone = 0, blocks = 30_000;
        for (int i = 0; i < blocks; i++) {
            LootParams.Builder loot = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(helper.absolutePos(CENTER)))
                    .withParameter(LootContextParams.TOOL, new ItemStack(Items.DIAMOND_PICKAXE));
            for (ItemStack drop : fossil.getDrops(loot)) {
                if (drop.is(ModItemTags.FILTER_BONES)) anyBone++;
                if (bones.contains(drop.getItem())) found++;
            }
        }
        FossilsAddon.LOGGER.info("Fossils: {} blocks gave {} bones, {} of titanoboa", blocks, anyBone, found);
        helper.assertTrue(found > 0, "No Titanoboa bones dropped from " + blocks + " fossils");
        for (Item bone : bones) helper.assertTrue(Math.abs(chance(level, bone, info.dnaItem) - 0.45) < 0.001, bone + " gives DNA with chance " + chance(level, bone, info.dnaItem));
        for (String source : new String[]{"fossil_tar", "failuresaurus_flesh", "frozen_meat"}) {
            Item item = BuiltInRegistries.ITEM.get(new ResourceLocation("fossil", source));
            double titanoboaChance = chance(level, item, info.dnaItem), megalaniaChance = chance(level, item, PrehistoricEntityInfo.MEGALANIA.dnaItem);
            FossilsAddon.LOGGER.info("Titanoboa DNA in {}: {}", source, titanoboaChance);
            helper.assertTrue(titanoboaChance > 0 && Math.abs(titanoboaChance - megalaniaChance) < 1e-9, source + ": titanoboa " + titanoboaChance + ", megalania " + megalaniaChance);
        }
        for (String source : new String[]{"bone_skull_megalania", "bone_unique_megalania", "meat_megalania", "egg_item_megalania"}) {
            Item item = BuiltInRegistries.ITEM.get(new ResourceLocation("fossil", source));
            helper.assertTrue(chance(level, item, info.dnaItem) == 0, source + " gives Titanoboa DNA");
        }
        helper.succeed();
    }

    private static double chance(ServerLevel level, Item input, Item result) {
        var outputs = ModRecipes.getAnalyzerRecipeForItem(new SimpleContainer(new ItemStack(input)), level).getWeightedOutputs();
        double before = 0, chance = 0;
        for (var output : outputs.entrySet()) {
            if (output.getValue().is(result)) chance += output.getKey() - before;
            before = output.getKey();
        }
        return chance / outputs.lastKey();
    }

    @GameTest(template = "empty", batch = "sounds")
    public static void hasItsOwnSounds(GameTestHelper helper) throws IOException {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setAgeInDays(Titanoboa.ADULT_DAYS);
        List<SoundEvent> heard = new ArrayList<>();
        Consumer<PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getLevel() == helper.getLevel() && event.getSound() != null && event.getPosition().distanceTo(snake.position()) < 3) heard.add(event.getSound().value());
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayLevelSoundEvent.AtPosition.class, listener);
        try {
            snake.playAmbientSound();
            helper.assertTrue(heard.contains(ModSounds.TITANOBOA_AMBIENT.get()), "Did not hiss: " + heard);
            heard.clear();
            snake.hurt(helper.getLevel().damageSources().generic(), 1);
            helper.assertTrue(heard.contains(ModSounds.TITANOBOA_HURT.get()) && !heard.contains(ModSounds.TITANOBOA_DEATH.get()), "Wrong hurt sound: " + heard);
            heard.clear();
            snake.invulnerableTime = 0; // the game plays no sound for hits right after each other
            snake.hurt(helper.getLevel().damageSources().genericKill(), 10_000);
            helper.assertTrue(heard.contains(ModSounds.TITANOBOA_DEATH.get()), "Died without a sound: " + heard);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }

        JsonObject sounds = JsonParser.parseString(new String(resource("sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        Map<RegistryObject<SoundEvent>, Integer> files = Map.of(ModSounds.TITANOBOA_AMBIENT, 3, ModSounds.TITANOBOA_HURT, 2, ModSounds.TITANOBOA_DEATH, 2);
        for (var entry : files.entrySet()) {
            JsonObject sound = sounds.getAsJsonObject(entry.getKey().getId().getPath());
            helper.assertTrue(sound.getAsJsonArray("sounds").size() == entry.getValue(), "Variations of " + entry.getKey().getId());
            for (var file : sound.getAsJsonArray("sounds")) {
                byte[] ogg = resource("sounds/" + new ResourceLocation(file.getAsString()).getPath() + ".ogg");
                // Ogg Vorbis header; byte 39 is the number of channels, and only mono sound gets quieter with distance
                helper.assertTrue(new String(ogg, 0, 4, StandardCharsets.US_ASCII).equals("OggS") && new String(ogg, 29, 6, StandardCharsets.US_ASCII).equals("vorbis") && ogg[39] == 1,
                        file + " is not a mono .ogg");
            }
            helper.assertTrue(new String(resource("lang/en_us.json"), StandardCharsets.UTF_8).contains('"' + sound.get("subtitle").getAsString() + '"'), "Missing subtitle");
        }
        helper.succeed();
    }

    private static byte[] resource(String path) throws IOException {
        try (InputStream in = FossilsCreatureTests.class.getResourceAsStream("/assets/fossil/" + path)) {
            if (in == null) throw new FileNotFoundException(path);
            return in.readAllBytes();
        }
    }

    @GameTest(template = "empty")
    public static void dropsMeat(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setAgeInDays(Titanoboa.ADULT_DAYS);
        List<ItemStack> drops = new ArrayList<>();
        snake.hurt(helper.getLevel().damageSources().genericKill(), 10_000);
        for (ItemEntity drop : helper.getLevel().getEntitiesOfClass(ItemEntity.class, snake.getBoundingBox().inflate(3))) {
            drops.add(drop.getItem());
            drop.discard();
        }
        helper.assertTrue(drops.stream().filter(stack -> stack.is(Titanoboa.INFO.foodItem)).mapToInt(ItemStack::getCount).sum() >= 5, "Dropped " + drops);
        snake.discard();
        Set<Item> bones = new HashSet<>();
        for (int i = 0; i < 40; i++) { // each bone only drops sometimes
            Titanoboa other = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
            other.setAgeInDays(Titanoboa.ADULT_DAYS); // babies drop nothing
            other.hurt(helper.getLevel().damageSources().genericKill(), 10_000);
            for (ItemEntity drop : helper.getLevel().getEntitiesOfClass(ItemEntity.class, other.getBoundingBox().inflate(3))) {
                if (drop.getItem().is(ModItemTags.FILTER_BONES)) bones.add(drop.getItem().getItem());
                drop.discard();
            }
            other.discard();
        }
        helper.assertTrue(bones.size() == 2, "Bones dropped: " + bones);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fossilsEggHatches(GameTestHelper helper) {
        Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
        Entity hatched = DinosaurEgg.hatchEgg(helper.getLevel(), pos.x, pos.y, pos.z, null, Titanoboa.INFO, false);
        helper.assertTrue(hatched instanceof Titanoboa, "Hatched " + hatched);
        Titanoboa snake = (Titanoboa) hatched;
        helper.assertTrue(snake.isBaby() && snake.getAge() == 0 && snake.getMaxHealth() == 8 && snake.getHealth() == 8,
                "Born with age " + snake.getAge() + " and health " + snake.getHealth() + "/" + snake.getMaxHealth());
        snake.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void canBeFed(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setNoAi(true);
        snake.setAgeInTicks(0);
        FeederBlockEntity feeder = new FeederBlockEntity(helper.absolutePos(CENTER), ModBlocks.FEEDER.get().defaultBlockState());
        CompoundTag tag = feeder.saveWithoutMetadata();
        feeder.load(tag);
        helper.assertTrue(feeder.isEmpty(snake.data().diet()), "The feeder should be empty");
        helper.runAfterDelay(5, () -> {
            Player player = helper.makeMockPlayer();
            ItemStack beef = new ItemStack(Items.BEEF, 4);
            player.setItemInHand(InteractionHand.MAIN_HAND, beef);
            snake.setHunger(10);
            player.interactOn(snake.getParts()[6], InteractionHand.MAIN_HAND);
            helper.assertTrue(beef.getCount() == 3 && snake.getHunger() > 10, "Did not eat: left " + beef.getCount() + ", hunger " + snake.getHunger());
            helper.succeed();
        });
    }

    /** Regular animals go through the same steps, to show that the steps work. */
    @GameTest(template = "empty")
    public static void feederPreyGivesNoWoolOrMilk(GameTestHelper helper) {
        for (boolean prey : new boolean[]{false, true}) {
            helper.assertTrue(harvest(helper, EntityType.SHEEP, prey, Items.SHEARS).is(Items.SHEARS), "The shears are gone");
            helper.assertTrue(harvest(helper, EntityType.MOOSHROOM, prey, Items.SHEARS).is(Items.SHEARS), "The shears are gone");
            for (EntityType<? extends Mob> type : List.of(EntityType.COW, EntityType.GOAT, EntityType.MOOSHROOM)) {
                helper.assertTrue(harvest(helper, type, prey, Items.BUCKET).is(prey ? Items.BUCKET : Items.MILK_BUCKET), type + ", prey " + prey + ": wrong bucket");
            }
            helper.assertTrue(harvest(helper, EntityType.MOOSHROOM, prey, Items.BOWL).is(prey ? Items.BOWL : Items.MUSHROOM_STEW), "Mooshroom, prey " + prey + ": wrong bowl");
        }
        helper.succeed();
    }

    /** Returns what is left in the hand. */
    private static ItemStack harvest(GameTestHelper helper, EntityType<? extends Mob> type, boolean prey, Item tool) {
        Mob animal = helper.spawnWithNoFreeWill(type, CENTER);
        animal.setBaby(false);
        if (prey) SterilePrey.mark(animal);
        if (animal instanceof Shearable shearable) helper.assertTrue(shearable.readyForShearing() != prey, type + ", prey " + prey + ": wrong for dispensers");
        Player player = helper.makeMockPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
        player.interactOn(animal, InteractionHand.MAIN_HAND);
        List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, animal.getBoundingBox().inflate(2));
        if (tool == Items.SHEARS) helper.assertTrue(drops.isEmpty() == prey, type + ", prey " + prey + ": dropped " + drops.size());
        drops.forEach(Entity::discard);
        helper.getLevel().getEntitiesOfClass(Mob.class, animal.getBoundingBox().inflate(1)).forEach(Entity::discard); // a shorn mooshroom becomes a cow
        return player.getMainHandItem();
    }

    @GameTest(template = "empty", batch = "orders", timeoutTicks = 1400)
    public static void obeysItsOwner(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(240);
        TitanoboaTests.buildPool(level, origin, true, false);
        Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
        snake.setAgeInTicks(0);
        snake.moveTo(origin.getX() + 12, origin.getY() + 1, origin.getZ() + 20, 90, 0);
        level.addFreshEntity(snake);
        ServerPlayer owner = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "owner"));
        owner.setPos(origin.getX() + 14, origin.getY() + 1, origin.getZ() + 20);
        level.addNewPlayer(owner); // the game only finds the owner if they are in the world
        snake.tame(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SKULL_STICK.get()));
        order(helper, snake, owner, OrderType.STAY);
        Vec3[] stayed = {null};
        double[] walked = {0};
        helper.onEachTick(() -> snake.setNoActionTime(0));
        helper.runAtTickTime(40, () -> stayed[0] = snake.position());
        helper.runAtTickTime(300, () -> {
            helper.assertTrue(snake.position().distanceTo(stayed[0]) < 0.1, "Distance moved on STAY: " + snake.position().distanceTo(stayed[0]));
            order(helper, snake, owner, OrderType.FOLLOW);
            owner.setPos(origin.getX() + 28, origin.getY() + 1, origin.getZ() + 20);
        });
        helper.runAtTickTime(700, () -> {
            helper.assertTrue(snake.distanceTo(owner) < 8.5, "Distance to owner on FOLLOW: " + snake.distanceTo(owner));
            order(helper, snake, owner, OrderType.WANDER);
            stayed[0] = snake.position();
            helper.onEachTick(() -> walked[0] = Math.max(walked[0], snake.position().distanceTo(stayed[0])));
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(walked[0] > 3, "Did not go back to wandering: " + walked[0]);
            snake.discard();
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            TitanoboaTests.buildPool(level, origin, false, false);
        });
    }

    private static void order(GameTestHelper helper, Titanoboa snake, Player owner, OrderType wanted) {
        for (int i = 0; i < 3 && snake.getCurrentOrder() != wanted; i++) snake.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(snake.getCurrentOrder() == wanted, "Wanted " + wanted + ", got " + snake.getCurrentOrder());
    }

    @GameTest(template = "empty", batch = "ordem_na_agua", timeoutTicks = 500)
    public static void restingSnakeStillBreathes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(240);
        TitanoboaTests.buildPool(level, origin, true, true);
        List<Titanoboa> snakes = new ArrayList<>();
        for (int days : new int[]{Titanoboa.ADULT_DAYS, 0}) {
            Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
            snake.setAgeInDays(days);
            snake.setGender(days == 0 ? Gender.MALE : Gender.FEMALE);
            snake.moveTo(origin.getX() + 20, origin.getY() + 1.5, origin.getZ() + 12 + days, 90, 0);
            snake.setCurrentOrder(OrderType.STAY);
            snake.setAirSupply(650);
            snake.setHunger(snake.getMaxHunger()); // starving creatures do not rest
            level.addFreshEntity(snake);
            snakes.add(snake);
        }
        boolean[] rested = {false};
        helper.runAtTickTime(20, () -> rested[0] = snakes.stream().allMatch(snake -> snake.sitSystem.isSitting()));
        helper.succeedWhen(() -> {
            helper.assertTrue(rested[0], "They should have rested before");
            for (Titanoboa snake : snakes) helper.assertTrue(snake.getAirSupply() > 1000 && snake.sitSystem.isSitting(),
                    "Air " + snake.getAirSupply() + ", resting " + snake.sitSystem.isSitting());
            snakes.forEach(Entity::discard);
            TitanoboaTests.buildPool(level, origin, false, true);
        });
    }

    @GameTest(template = "empty")
    public static void brokenFeederReturnsUnusedDna(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        Item dna = BuiltInRegistries.ITEM.get(new ResourceLocation("fossil", "cow_dna"));
        for (int[] each : new int[][]{{15, 5}, {7, 2}, {2, 0}, {0, 0}}) { // prey stored, DNA returned
            helper.setBlock(CENTER, com.fossilsaddon.registry.ModBlocks.LIVE_PREY_FEEDER.get());
            CompoundTag tag = level.getBlockEntity(pos).saveWithoutMetadata();
            tag.putString("Prey", "minecraft:cow");
            tag.putInt("Preys", each[0]);
            level.getBlockEntity(pos).load(tag);
            level.destroyBlock(pos, true);
            int feeders = 0, returned = 0;
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) {
                if (drop.getItem().is(dna)) returned += drop.getItem().getCount();
                else feeders += drop.getItem().getCount();
                drop.discard();
            }
            helper.assertTrue(feeders == 1 && returned == each[1], each[0] + " prey returned " + returned + " DNA and " + feeders + " feeders");
        }
        helper.succeed();
    }

    /** Only 30 seconds in a row near food make her give up on it for a minute. */
    @GameTest(template = "empty", batch = "food_patience")
    public static void separateWaitsForFoodDoNotAddUp(GameTestHelper helper) throws ReflectiveOperationException {
        Titanoboa snake = ModEntities.TITANOBOA.get().create(helper.getLevel());
        snake.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        snake.setHunger(1);
        Field field = Titanoboa.class.getDeclaredField("eating");
        field.setAccessible(true);
        Object eating = field.get(snake);
        Method tick = eating.getClass().getDeclaredMethod("tick"), foodNear = eating.getClass().getDeclaredMethod("hasFoodNear");
        tick.setAccessible(true);
        foodNear.setAccessible(true);
        for (int round = 0; round < 6; round++) {
            ItemEntity beef = helper.spawnItem(Items.BEEF, 1.5f, 1, 1.5f);
            int ticks = round < 5 ? 200 : 700;
            boolean gaveUp = false;
            for (int i = 0; i < ticks; i++) {
                snake.tickCount++;
                tick.invoke(eating);
                gaveUp |= i > 20 && !(boolean) foodNear.invoke(eating);
            }
            beef.discard();
            helper.assertTrue(gaveUp == (round == 5), "Round " + round + ", gave up: " + gaveUp);
            for (int i = 0; i < 100; i++) {
                snake.tickCount++;
                tick.invoke(eating);
            }
        }
        helper.succeed();
    }

    /** Three stay for the whole rest; the platform of the fourth is turned off halfway. */
    @GameTest(template = "empty", batch = "warm_up", timeoutTicks = 5000)
    public static void reptilesRestOnHeat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(240);
        TitanoboaTests.buildPool(level, origin, true, false);
        List<Prehistoric> reptiles = new ArrayList<>();
        BlockPos[] power = new BlockPos[4];
        int[] sat = new int[4], stood = new int[4]; // test ticks; 0: not yet
        for (int i = 0; i < 4; i++) {
            BlockPos corner = origin.offset(i % 2 == 0 ? 3 : 32, 1, i / 2 == 0 ? 3 : 32); // more than 24 blocks apart
            for (int k = 0; k < 25; k++) level.setBlock(corner.offset(k % 5, 0, k / 5), com.fossilsaddon.registry.ModBlocks.HEATED_PLATFORM.get().defaultBlockState(), 3);
            power[i] = corner.offset(2, -1, 2);
            level.setBlock(power[i], Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            Prehistoric reptile = (Prehistoric) PrehistoricEntityInfo.MEGALANIA.entityType().create(level);
            reptile.setAgeInDays(reptile.data().adultAgeDays());
            reptile.setHunger(reptile.getMaxHunger());
            reptile.setPos(corner.getX() + (i % 2 == 0 ? 9.5 : -4.5), corner.getY(), corner.getZ() + 2.5);
            level.addFreshEntity(reptile);
            reptiles.add(reptile);
        }
        int[] time = {0};
        helper.onEachTick(() -> {
            time[0]++;
            level.setDayTime(2000);
            for (int i = 0; i < 4; i++) {
                Prehistoric reptile = reptiles.get(i);
                reptile.setNoActionTime(0);
                boolean resting = reptile.sitSystem.isSitting() && HeatedPlatformBlock.isHot(level, reptile.blockPosition());
                if (sat[i] == 0 && resting) sat[i] = time[0];
                if (sat[i] != 0 && stood[i] == 0 && !reptile.sitSystem.isSitting()) stood[i] = time[0];
                if (i == 3 && sat[i] != 0 && time[0] == sat[i] + 400) level.setBlock(power[i], Blocks.STONE.defaultBlockState(), 3);
            }
        });
        helper.succeedWhen(() -> {
            for (int i = 0; i < 4; i++) helper.assertTrue(stood[i] != 0, "Reptile " + i + " sat at " + sat[i] + " and has not stood up");
            String times = Arrays.toString(sat) + " to " + Arrays.toString(stood);
            for (int i = 0; i < 3; i++) helper.assertTrue(stood[i] - sat[i] >= 1190 && stood[i] - sat[i] <= 2410, "Wrong rest: " + times);
            helper.assertTrue(stood[3] - sat[3] >= 400 && stood[3] - sat[3] <= 410, "Did not notice the cold: " + times);
            FossilsAddon.LOGGER.info("Rest on heat: {}", times);
            reptiles.forEach(Entity::discard);
            TitanoboaTests.buildPool(level, origin, false, false);
        });
    }

    @GameTest(template = "empty")
    public static void oldSavesStillLoad(GameTestHelper helper) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "fossil:titanoboa");
        tag.putInt("AgeTicks", 100_080);
        tag.putBoolean("Female", true);
        tag.putBoolean("Albino", true);
        tag.putFloat("Health", 11);
        Titanoboa snake = (Titanoboa) EntityType.create(tag, helper.getLevel()).orElseThrow();
        helper.assertTrue(snake.getAge() == 100_080 && snake.isFemale() && snake.isAlbino() && snake.getHealth() == 11,
                "Came back with age " + snake.getAge() + ", female " + snake.isFemale() + ", health " + snake.getHealth());
        helper.assertTrue(((Prehistoric) snake).info() == Titanoboa.INFO, "Is no longer an F&A creature");
        helper.succeed();
    }
}
