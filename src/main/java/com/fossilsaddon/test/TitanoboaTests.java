package com.fossilsaddon.test;

import com.fossilsaddon.FossilsAddon;
import com.fossilsaddon.entity.SnakeMovement;
import com.fossilsaddon.entity.SnakeSpine;
import com.fossilsaddon.entity.SnakeColor;
import com.fossilsaddon.entity.Titanoboa;
import com.fossilsaddon.registry.ModEntities;
import com.github.teamfossilsarcheology.fossil.util.Gender;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@GameTestHolder(FossilsAddon.MOD_ID)
@PrefixGameTestTemplate(false)
public class TitanoboaTests {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);
    private static final int TEEN = Titanoboa.TEEN_DAYS * 24000, ADULT = Titanoboa.ADULT_DAYS * 24000;

    private static List<ItemStack> variants() {
        List<ItemStack> eggs = new ArrayList<>();
        for (SnakeColor color : SnakeColor.values()) {
            for (String look : List.of("male", "female", "teen", "baby")) {
                ItemStack stack = new ItemStack(Titanoboa.INFO.spawnEggItem);
                CompoundTag entity = stack.getOrCreateTagElement(EntityType.ENTITY_TAG);
                entity.putInt("Age", look.equals("baby") ? 0 : look.equals("teen") ? TEEN : ADULT);
                if (!look.equals("baby") && !look.equals("teen")) entity.putByte("Gender", (byte) (look.equals("male") ? Gender.MALE : Gender.FEMALE).ordinal());
                color.save(entity);
                stack.getOrCreateTag().putString("Look", color.prefix + look);
                eggs.add(stack);
            }
        }
        return eggs;
    }

    @GameTest(template = "empty")
    public static void eggsSpawnEveryVariant(GameTestHelper helper) {
        Set<String> looks = new HashSet<>();
        for (ItemStack egg : variants()) {
            Titanoboa snake = (Titanoboa) ModEntities.TITANOBOA.get().spawn(helper.getLevel(), egg, null,
                    helper.absolutePos(CENTER), MobSpawnType.SPAWN_EGG, false, false);
            helper.assertTrue(snake != null, "The egg did not spawn the snake");
            String look = snake.getTextureVariant();
            helper.assertTrue(look.equals(egg.getTag().getString("Look")), "Egg " + egg.getTag() + " spawned " + look);
            helper.assertTrue(TitanoboaTests.class.getResource("/assets/fossil/textures/entity/titanoboa/titanoboa_" + look + ".png") != null,
                    "Missing texture " + look);
            helper.assertTrue(snake.getHealth() == snake.getMaxHealth(), look + " spawned hurt: " + snake.getHealth() + "/" + snake.getMaxHealth());
            looks.add(look);
            snake.discard();
        }
        helper.assertTrue(looks.size() == 12, "Versions spawned: " + looks);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void growsWithAge(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setNoAi(true);
        snake.setGender(Gender.MALE);
        snake.setAgeInTicks(0);
        float babyWidth = snake.getBbWidth();
        helper.assertTrue(snake.isBaby() && snake.getMaxHealth() == 8, "Baby with health " + snake.getMaxHealth());
        snake.setHealth(5);
        snake.setAgeInTicks(TEEN);
        helper.assertTrue(snake.isTeen(), "Should be a teen");
        helper.assertTrue(snake.getMaxHealth() - snake.getHealth() == 3, "Growing should neither heal nor hurt");
        snake.setAgeInTicks(ADULT);
        helper.assertTrue(Math.abs(snake.getScale() - 1) < 0.001 && snake.getBbWidth() > babyWidth * 8, "Adult scale " + snake.getScale());
        snake.setGender(Gender.FEMALE);
        helper.assertTrue(Math.abs(snake.getScale() - Titanoboa.FEMALE_SCALE) < 0.001, "Female should be bigger");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void timeMakesItGrow(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setAgeInTicks(TEEN - 20);
        helper.assertTrue(snake.isBaby(), "Should start as a baby");
        helper.succeedWhen(() -> helper.assertTrue(snake.isTeen(), "Still a baby: " + snake.getAge()));
    }

    @GameTest(template = "empty")
    public static void survivesSaving(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setAgeInTicks(100_080);
        snake.setGender(Gender.FEMALE);
        snake.setColor(SnakeColor.ALBINO);
        snake.setHealth(11);
        CompoundTag tag = new CompoundTag();
        helper.assertTrue(snake.save(tag), "Did not save");
        Titanoboa loaded = (Titanoboa) EntityType.create(tag, helper.getLevel()).orElseThrow();
        helper.assertTrue(loaded.getAge() == 100_080 && loaded.isFemale() && loaded.isAlbino() && loaded.getHealth() == 11,
                "Came back different: age " + loaded.getAge() + " health " + loaded.getHealth());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void wholeBodyCanBeHit(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setNoAi(true);
        snake.setAgeInTicks(0);
        helper.runAfterDelay(5, () -> {
            PartEntity<?>[] parts = snake.getParts();
            for (int i = 0; i < parts.length; i++) {
                helper.assertTrue(parts[i].getId() == snake.getId() + i + 1, "Number of part " + i + " out of order");
                helper.assertTrue(helper.getLevel().getEntityOrPart(parts[i].getId()) == parts[i], "The game does not know part " + i);
                helper.assertTrue(helper.getLevel().getEntities((Entity) null, parts[i].getBoundingBox()).contains(parts[i]), "Cannot aim at part " + i);
            }
            helper.assertTrue(parts[9].distanceTo(snake) > 0.6, "The tail should be far from the head: " + parts[9].distanceTo(snake));
            float before = snake.getHealth();
            parts[9].hurt(helper.getLevel().damageSources().generic(), 3);
            helper.assertTrue(snake.getHealth() == before - 3, "Hitting the tail did not hurt");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void bodyShapeSurvivesSaving(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setNoAi(true);
        snake.setAgeInTicks(0);
        helper.runAfterDelay(5, () -> {
            CompoundTag tag = new CompoundTag();
            snake.save(tag);
            Titanoboa loaded = (Titanoboa) EntityType.create(tag, helper.getLevel()).orElseThrow();
            loaded.spine.tick(loaded);
            snake.spine.tick(snake);
            for (int i = 0; i < SnakeSpine.SLICES; i++) {
                double moved = loaded.spine.joint(i + 1, 1).distanceTo(snake.spine.joint(i + 1, 1));
                helper.assertTrue(moved < 0.05, "Joint " + i + " changed " + moved);
            }
            // The same goes for the copy sent to the player
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            snake.writeBody(buffer);
            Titanoboa copy = ModEntities.TITANOBOA.get().create(helper.getLevel());
            copy.setAgeInTicks(0);
            copy.setGender(snake.getGender());
            copy.moveTo(snake.getX(), snake.getY(), snake.getZ(), snake.getYRot(), 0);
            copy.yBodyRot = snake.yBodyRot;
            copy.readBody(buffer); // the rest of the packet belongs to F&A, and only opens on the client
            copy.spine.tick(copy);
            snake.spine.tick(snake);
            helper.assertTrue(buffer.readableBytes() == 0, "Data left over in the packet");
            for (int i = 0; i < SnakeSpine.SLICES; i++) {
                double moved = copy.spine.joint(i + 1, 1).distanceTo(snake.spine.joint(i + 1, 1));
                helper.assertTrue(moved < 0.05, "Joint " + i + " arrived different " + moved);
            }
            helper.succeed();
        });
    }

    /** Measure body penetration on steps, a corner and a slope. */
    @GameTest(template = "empty", batch = "course")
    public static void bodyStaysOutOfBlocks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(250) /* well above the terrain */;
        StringBuilder report = new StringBuilder();
        double worst = 0;
        buildCourse(level, origin, true);
        try {
            for (int age : new int[]{ADULT, TEEN, 0}) {
                for (Gender sex : Gender.values()) worst = Math.max(worst, walkCourse(helper, level, origin, age, sex, report));
            }
        } finally {
            buildCourse(level, origin, false);
        }
        FossilsAddon.LOGGER.info("Body inside blocks: {}", report);
        helper.assertTrue(worst < 0.01, "Body inside blocks: " + report);
        helper.succeed();
    }

    private static final double[][] COURSE = {{13, 6}, {13, 28}, {13, 35}, {31, 35}, {31, 20}, {6, 20}, {6, 6}, {30, 6}};

    private static void buildCourse(ServerLevel level, BlockPos origin, boolean build) {
        for (int x = 0; x < 40; x++) {
            for (int z = 0; z < 40; z++) {
                int top = 0;
                if (x >= 10 && x <= 16 && z >= 10 && z <= 30) top = 1;
                if (x >= 12 && x <= 14 && z >= 12 && z <= 26) top = 2;
                if (x >= 16 && x <= 28 && (z == 33 || z == 36)) top = 4;
                for (int y = 0; y <= top; y++) {
                    level.setBlock(origin.offset(x, y, z), (build ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                }
            }
        }
    }

    private static double walkCourse(GameTestHelper helper, ServerLevel level, BlockPos origin, int age, Gender sex, StringBuilder report) {
        Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
        snake.setAgeInTicks(age);
        snake.setGender(sex);
        snake.setPos(origin.getX() + 20, origin.getY() + 1, origin.getZ() + 6);
        snake.setYRot(90);
        snake.yBodyRot = 90;
        int inside = 0, total = 0, ticks = 0, target = 0;
        double fold = 0, jump = 0, shake = 0, hover = 0, speed = Mth.lerp(snake.getGrowth(), 0.08, 0.1);
        Vec3[] last = null, lastMove = null;
        while (target < COURSE.length) {
            helper.assertTrue(++ticks < 3000, "Got stuck on the way to point " + target + " at " + snake.position().subtract(Vec3.atLowerCornerOf(origin)));
            double dx = origin.getX() + COURSE[target][0] - snake.getX(), dz = origin.getZ() + COURSE[target][1] - snake.getZ();
            if (dx * dx + dz * dz < 0.8) {
                target++;
                continue;
            }
            float wanted = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
            snake.setYRot(Mth.approachDegrees(snake.getYRot(), wanted, SnakeMovement.turnLimit(snake)));
            snake.yBodyRot = snake.getYRot();
            double now = SnakeMovement.speedForTurn(speed, Math.sqrt(dx * dx + dz * dz), Mth.wrapDegrees(wanted - snake.getYRot()), SnakeMovement.turnLimit(snake));
            snake.move(MoverType.SELF, Vec3.directionFromRotation(0, snake.getYRot()).scale(now).add(0, -0.3, 0));
            snake.spine.tick(snake);
            Vec3[] body = new Vec3[SnakeSpine.SLICES + 1], move = new Vec3[body.length];
            for (int i = 0; i < body.length; i++) {
                body[i] = snake.spine.joint(i, 1);
                if (last == null) continue;
                move[i] = body[i].subtract(last[i]);
                if (i > 2) jump = Math.max(jump, move[i].length());
                if (i > 2 && lastMove != null && lastMove[i] != null) shake = Math.max(shake, move[i].subtract(lastMove[i]).length());
            }
            for (int i = 2; i < body.length; i++) fold = Math.max(fold, bend(body[i - 2], body[i - 1], body[i]));
            last = body;
            lastMove = move;
            for (int i = 0; i < SnakeSpine.SLICES; i++) {
                for (double t = 0.25; t < 1; t += 0.5) {
                    Vec3 belly = body[i].lerp(body[i + 1], t);
                    total++;
                    if (inBlock(level, belly, snake.getScale())) inside++;
                    if (!level.getBlockCollisions(null, new AABB(belly, belly).inflate(0.4 * snake.getScale(), 0.4 * snake.getScale(), 0.4 * snake.getScale())).iterator().hasNext()) hover++;
                }
            }
        }
        report.append(String.format("%s: maximum bend %.0f degrees, inside %.2f%%, in the air %.1f%%, longest step %.2f, biggest jolt %.2f (head moves %.2f); ",
                snake.getTextureVariant() + " " + sex, fold, 100.0 * inside / total, 100 * hover / total, jump, shake, speed));
        helper.assertTrue(fold < 75, "The body crumpled in a bend: " + report);
        helper.assertTrue(shake < 0.45, "The body jolted: " + report);
        return inside / (double) total;
    }

    /** The body skips its calculations while still, but must notice blocks placed or broken under it. */
    @GameTest(template = "empty", batch = "still_body")
    public static void stillBodyFollowsTheGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(250);
        buildCourse(level, origin, true);
        try {
            Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
            snake.setAgeInTicks(ADULT);
            snake.setPos(origin.getX() + 20, origin.getY() + 1, origin.getZ() + 5.5);
            snake.yBodyRot = 90;
            int middle = SnakeSpine.SLICES / 2;
            for (int i = 0; i < 200; i++) snake.spine.tick(snake);
            Vec3 resting = snake.spine.joint(middle, 1);
            BlockPos under = BlockPos.containing(resting.x, origin.getY() + 1, resting.z);
            level.setBlock(under, Blocks.STONE_SLAB.defaultBlockState(), 2);
            for (int i = 0; i < 100; i++) snake.spine.tick(snake);
            double raised = snake.spine.joint(middle, 1).y - resting.y;
            helper.assertTrue(raised > 0.3, "A slab under the still body raised it by " + raised);
            level.setBlock(under, Blocks.AIR.defaultBlockState(), 2);
            for (int i = 0; i < 200; i++) snake.spine.tick(snake);
            double left = snake.spine.joint(middle, 1).distanceTo(resting);
            helper.assertTrue(left < 0.01, "The body did not settle back: " + left);
        } finally {
            buildCourse(level, origin, false);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void tailPushesAnimals(GameTestHelper helper) {
        Titanoboa snake = helper.spawn(ModEntities.TITANOBOA.get(), CENTER);
        snake.setNoAi(true);
        snake.setAgeInTicks(TEEN);
        helper.runAfterDelay(5, () -> {
            PartEntity<?> tail = snake.getParts()[8];
            Entity pig = EntityType.PIG.create(helper.getLevel());
            pig.setPos(tail.getX() + 0.2, tail.getY(), tail.getZ());
            helper.getLevel().addFreshEntity(pig);
            helper.assertTrue(!pig.getBoundingBox().intersects(snake.getBoundingBox()), "The pig should only touch the tail");
            helper.runAfterDelay(3, () -> {
                double moved = Math.hypot(pig.getX() - tail.getX() - 0.2, pig.getZ() - tail.getZ());
                pig.discard();
                helper.assertTrue(moved > 0.02, "The tail did not push the pig: " + moved);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "meia_volta", timeoutTicks = 700)
    public static void turnsAroundWhileWalking(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(250);
        buildCourse(level, origin, true);
        Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
        snake.setGender(Gender.FEMALE);
        snake.moveTo(origin.getX() + 25, origin.getY() + 1, origin.getZ() + 6, 90, 0);
        snake.yBodyRot = 90;
        snake.goalSelector.removeAllGoals(goal -> true);
        level.addFreshEntity(snake);
        Vec3 goal = new Vec3(origin.getX() + 33.5, origin.getY() + 1, origin.getZ() + 8.5);
        helper.onEachTick(() -> {
            if (snake.tickCount > 5 && snake.getNavigation().isDone()) snake.getNavigation().moveTo(goal.x, goal.y, goal.z, 1);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(snake.position().distanceTo(goal) < 2, "Stopped at " + snake.position().subtract(Vec3.atLowerCornerOf(origin)));
            snake.discard();
            buildCourse(level, origin, false);
        });
    }

    @GameTest(template = "empty")
    public static void modelMatchesSpine(GameTestHelper helper) {
        InputStream file = TitanoboaTests.class.getResourceAsStream("/assets/fossil/geo/entity/titanoboa_body.geo.json");
        JsonArray bones = JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        int slices = 0;
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            if (!bone.get("name").getAsString().equals("spine_" + slices)) continue;
            helper.assertTrue(bone.getAsJsonArray("pivot").get(2).getAsInt() == SnakeSpine.SLICE_Z[slices], "Slice " + slices + " out of place");
            slices++;
        }
        helper.assertTrue(slices == SnakeSpine.SLICES, "The model has " + slices + " slices");
        helper.succeed();
    }

    private static boolean inBlock(ServerLevel level, Vec3 belly, float scale) {
        Vec3 point = belly.add(0, 0.12 * scale, 0);
        return level.getBlockCollisions(null, new AABB(point, point).inflate(0.02 * scale)).iterator().hasNext();
    }

    private static String around(ServerLevel level, BlockPos origin, Titanoboa snake) {
        StringBuilder found = new StringBuilder(" box " + snake.getBoundingBox() + " origin " + origin);
        BlockPos.betweenClosedStream(snake.getBoundingBox().inflate(1.5, 1, 1.5)).filter(p -> p.getY() > origin.getY() && !level.getBlockState(p).isAir())
                .forEach(p -> found.append(' ').append(p.subtract(origin).toShortString()).append('=').append(level.getBlockState(p).getBlock()));
        return found.toString();
    }

    /** Angle between two neighboring slices. */
    private static double bend(Vec3 a, Vec3 b, Vec3 c) {
        return Math.toDegrees(Math.acos(Mth.clamp(b.subtract(a).normalize().dot(c.subtract(b).normalize()), -1, 1)));
    }

    @GameTest(template = "empty", batch = "pool", timeoutTicks = WANDER_TICKS + 100)
    public static void swimsWithoutCircling(GameTestHelper helper) {
        wander(helper, true);
    }

    @GameTest(template = "empty", batch = "pen", timeoutTicks = WANDER_TICKS + 100)
    public static void walksWithoutCircling(GameTestHelper helper) {
        wander(helper, false);
    }

    private static final int WANDER_TICKS = 2000;

    private static void wander(GameTestHelper helper, boolean water) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(240);
        buildPool(level, origin, true, water);
        int[] ages = {ADULT, ADULT, 0, 0, 0};
        List<Titanoboa> snakes = new ArrayList<>();
        for (int n = 0; n < ages.length; n++) {
            Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
            snake.setAgeInTicks(ages[n]);
            snake.setGender(n % 2 == 0 ? Gender.FEMALE : Gender.MALE);
            snake.moveTo(origin.getX() + 20, origin.getY() + (water ? 3 : 1), origin.getZ() + 6 + 7 * n, 90, 0);
            snake.yBodyRot = 90;
            level.addFreshEntity(snake);
            snakes.add(snake);
        }
        double[][] turned = new double[ages.length][WANDER_TICKS];
        float[] last = new float[ages.length];
        double[] travelled = new double[ages.length];
        int[] ticks = {0};
        helper.onEachTick(() -> {
            int tick = ticks[0]++;
            if (tick >= WANDER_TICKS) return;
            for (int n = 0; n < ages.length; n++) {
                Titanoboa snake = snakes.get(n);
                snake.setNoActionTime(0); // keep wandering active without players
                if (tick > 0) turned[n][tick] = Mth.wrapDegrees(snake.getYRot() - last[n]);
                last[n] = snake.getYRot();
                travelled[n] += Math.sqrt(square(snake.getX() - snake.xo) + square(snake.getZ() - snake.zo));
            }
        });
        helper.runAtTickTime(WANDER_TICKS + 10, () -> {
            StringBuilder report = new StringBuilder();
            boolean circling = false, still = false;
            for (int n = 0; n < ages.length; n++) {
                boolean adult = ages[n] > 0;
                int loops = countLoops(turned[n]);
                circling |= loops > (adult ? 4 : 10);
                still |= travelled[n] < (adult ? 40 : 15);
                report.append(String.format("%s: %d turns, moved %.0f blocks; ", adult ? "adult" : "baby", loops, travelled[n]));
                snakes.get(n).discard();
            }
            buildPool(level, origin, false, water);
            FossilsAddon.LOGGER.info("Wandering {}: {}", water ? "in water" : "on land", report);
            helper.assertTrue(!circling, "Kept circling: " + report);
            helper.assertTrue(!still, "Hardly moved: " + report);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "surface")
    public static void bodyStaysUnderwater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(240);
        StringBuilder report = new StringBuilder();
        double worst = 0;
        buildPool(level, origin, true, true);
        try {
            for (int n = 0; n < 6; n++) {
                int age = new int[]{ADULT, TEEN, 0}[n / 2];
                Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
                snake.setAgeInTicks(age);
                snake.setGender(Gender.values()[n % 2]);
                snake.setYRot(-90);
                snake.yBodyRot = -90;
                double surface = origin.getY() + 6 + 8 / 9.0, highest = -10;
                for (double x = 2; x < 37; x += 0.15) {
                    snake.setPos(origin.getX() + x, surface - 0.3 * snake.getScale(), origin.getZ() + 20);
                    snake.spine.tick(snake);
                    if (x < 25) continue; // waits for the whole body to get on the path
                    for (int i = 8; i < SnakeSpine.SLICES; i++) highest = Math.max(highest, (snake.spine.joint(i, 1).y - surface) / snake.getScale() + 14 / 16.0);
                }
                report.append(String.format("age %d: back %.2f; ", age, highest));
                worst = Math.max(worst, highest);
            }
        } finally {
            buildPool(level, origin, false, true);
        }
        FossilsAddon.LOGGER.info("Back above the surface: {}", report);
        helper.assertTrue(worst < 0.05, "Back out of the water: " + report);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "breath", timeoutTicks = 500)
    public static void comesUpToBreathe(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(240);
        buildPool(level, origin, true, true);
        List<Titanoboa> snakes = new ArrayList<>();
        // The first one starts under a stone ceiling and has to find the way out
        List<BlockPos> roof = new ArrayList<>();
        BlockPos.betweenClosed(origin.offset(15, 5, 5), origin.offset(25, 5, 12)).forEach(pos -> roof.add(pos.immutable()));
        for (BlockPos pos : roof) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2 | 16);
        int[] ages = {ADULT, ADULT, 0};
        for (int n = 0; n < ages.length; n++) {
            Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
            snake.setAgeInTicks(ages[n]);
            snake.setGender(n % 2 == 0 ? Gender.FEMALE : Gender.MALE);
            snake.moveTo(origin.getX() + 20, origin.getY() + 1.5, origin.getZ() + 8 + 11 * n, 90, 0);
            snake.yBodyRot = 90;
            snake.setAirSupply(500);
            snake.setHunger(snake.getMaxHunger()); // exclude starvation damage
            level.addFreshEntity(snake);
            snakes.add(snake);
        }
        helper.succeedWhen(() -> {
            for (Titanoboa snake : snakes) {
                helper.assertTrue(snake.getAirSupply() > 1000, "Out of air: " + snake.getAirSupply() + " at " + snake.position().subtract(Vec3.atLowerCornerOf(origin)));
                helper.assertTrue(snake.getHealth() == snake.getMaxHealth(), "Drowned: health " + snake.getHealth() + " of " + snake.getMaxHealth() + ", hunger " + snake.getHunger() + ", last hit " + snake.getLastDamageSource() + " at " + snake.position().subtract(Vec3.atLowerCornerOf(origin)));
            }
            snakes.forEach(Entity::discard);
            buildPool(level, origin, false, true);
        });
    }

    @GameTest(template = "empty", batch = "leaves")
    public static void hatchesOutsideLeaves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-20, 0, -20).atY(240);
        buildPool(level, origin, true, false);
        List<BlockPos> leaves = new ArrayList<>();
        BlockPos.betweenClosed(origin.offset(14, 1, 22), origin.offset(26, 3, 34)).forEach(pos -> leaves.add(pos.immutable()));
        for (BlockPos pos : leaves) level.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState(), 2 | 16);
        StringBuilder report = new StringBuilder();
        int inside = 0;
        try {
            for (int n = 0; n < 6; n++) {
                int age = new int[]{ADULT, TEEN, 0}[n / 2];
                Titanoboa snake = ModEntities.TITANOBOA.get().create(level);
                snake.setAgeInTicks(age);
                snake.setGender(Gender.values()[n % 2]);
                snake.moveTo(origin.getX() + 20.5, origin.getY() + 1, origin.getZ() + 20.5, 180, 0);
                snake.yBodyRot = 180;
                snake.spine.tick(snake);
                int found = 0;
                for (int i = 1; i <= SnakeSpine.SLICES; i++) if (inBlock(level, snake.spine.joint(i, 1), snake.getScale())) found++;
                report.append(String.format("age %d: %d slices in the leaves, turned to %.0f; ", age, found, snake.yBodyRot));
                inside += found;
            }
        } finally {
            for (BlockPos pos : leaves) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
            buildPool(level, origin, false, false);
        }
        FossilsAddon.LOGGER.info("Spawning near leaves: {}", report);
        helper.assertTrue(inside == 0, "Body inside the leaves: " + report);
        helper.succeed();
    }

    /** Full 360 degree turns to the same side, made within 10 seconds. */
    private static int countLoops(double[] turned) {
        int loops = 0;
        for (int start = 0; start < turned.length; start++) {
            double sum = 0;
            for (int i = start; i < Math.min(start + 200, turned.length); i++) {
                sum += turned[i];
                if (Math.abs(sum) < 360) continue;
                loops++;
                start = i;
                break;
            }
        }
        return loops;
    }

    private static double square(double value) {
        return value * value;
    }

    static void buildPool(ServerLevel level, BlockPos origin, boolean build, boolean water) {
        for (int x = 0; x < 40; x++) {
            for (int z = 0; z < 40; z++) {
                boolean wall = x == 0 || z == 0 || x == 39 || z == 39;
                for (int k = 0; k <= 8; k++) {
                    int y = build ? k : 8 - k;
                    boolean solid = y == 0 || wall;
                    if (!solid && y > 6) continue;
                    level.setBlock(origin.offset(x, y, z), (!build ? Blocks.AIR : solid ? Blocks.STONE : water ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2 | 16);
                }
            }
        }
    }
}
