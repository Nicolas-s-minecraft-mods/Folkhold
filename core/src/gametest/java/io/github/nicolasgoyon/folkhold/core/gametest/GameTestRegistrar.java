package io.github.nicolasgoyon.folkhold.core.gametest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import io.github.nicolasgoyon.folkhold.core.FolkholdCore;
import java.lang.annotation.ElementType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Registers the GameTests of all the Folkhold mods, when GameTest is enabled (dev runs and CI).
 *
 * <ul>
 *   <li>The registrar finds the classes with {@link GameTestHolder} in the scan data of the mods. Each method with
 *       {@link GameTest} gives one test, and each method with {@link GameTestGenerator} gives its tests.</li>
 *   <li>The id of a test is {@code modid:class.method}, in lowercase. Each test function goes to the registry of the
 *       test functions with the same id.</li>
 *   <li>Each batch is a test environment, {@code modid:batch}. The GameTest server runs the tests of one environment
 *       at the same time. An environment sets the time of the level to noon, and a batch can have its own setup
 *       (see {@link #setUp}).</li>
 *   <li>Only the tests of the shard of the run are registered (see {@link GameTestShards}).</li>
 * </ul>
 */
@EventBusSubscriber(modid = FolkholdCore.MOD_ID)
public final class GameTestRegistrar {
    /** The time of the day at the start of each batch. */
    static final long NOON = 6000L;
    /** The game time at the setup of the last batch, when the time of the day became {@link #NOON}. */
    private static long setupTime;
    /** The setup of each batch with a setup, by the name of the batch. */
    private static final Map<String, Supplier<Runnable>> SETUPS = new ConcurrentHashMap<>();
    @Nullable
    private static List<Entry> tests;

    private GameTestRegistrar() {
    }

    /** The ticks since the setup of the batch: the server loads the chunks of the tests before the first test tick. */
    static long ticksSinceSetup(ServerLevel level) {
        return level.getGameTime() - setupTime;
    }

    /** A test and the mod of its holder. */
    private record Entry(String modId, TestFunction test) {
        Identifier id() {
            return Identifier.fromNamespaceAndPath(modId, test.testName().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * Gives a setup to a batch. Call this method before the registration of the tests.
     *
     * @param batch the name of the batch
     * @param setup runs before the tests of the batch, and gives the action that runs after them
     */
    public static void setUp(String batch, Supplier<Runnable> setup) {
        SETUPS.put(batch, setup);
    }

    /**
     * The environment of a batch. The clock of the level advances during a run, and the order of the batches is random:
     * the environment sets the time to {@link #NOON}, then it runs the setup of the batch. The server sends the
     * environments to the clients.
     */
    private record Setup(String batch) implements TestEnvironmentDefinition<Runnable> {
        private static final MapCodec<Setup> CODEC = Codec.STRING.fieldOf("batch").xmap(Setup::new, Setup::batch);

        @Override
        public Runnable setup(ServerLevel level) {
            setupTime = level.getGameTime();
            level.dimensionType().defaultClock()
                    .ifPresent(clock -> level.clockManager().setTotalTicks(clock, NOON));
            return SETUPS.getOrDefault(batch, () -> () -> { }).get();
        }

        @Override
        public void teardown(ServerLevel level, Runnable after) {
            after.run();
        }

        @Override
        public MapCodec<Setup> codec() {
            return CODEC;
        }
    }

    private static TestEnvironmentDefinition<?> environment(String batch) {
        return new Setup(batch);
    }

    /** Registers the test functions. */
    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        if (!GameTestHooks.isGametestEnabled()) {
            return;
        }
        event.register(Registries.TEST_ENVIRONMENT_DEFINITION_TYPE, registry -> registry.register(
                Identifier.fromNamespaceAndPath(FolkholdCore.MOD_ID, "batch_setup"), Setup.CODEC));
        event.register(Registries.TEST_FUNCTION, registry -> {
            for (Entry entry : tests()) {
                // The registry refuses a value two times. A generator can give the same function to two tests (a
                // lambda with no captured value is one instance), thus each test gets its own function.
                Consumer<GameTestHelper> function = entry.test().function();
                registry.register(entry.id(), helper -> {
                    EarlierBlocks.clear(helper);
                    placeGround(helper);
                    raiseCeiling(helper);
                    function.accept(helper);
                });
            }
        });
    }

    /**
     * Moves the barrier ceiling of a test one block up: the ceiling is 2 blocks above the top layer of the structure.
     * Thus a mob on the top layer has the free height of 2 blocks. A test with access to the sky has no ceiling. At the
     * end of the test, the barriers of the ceiling go away.
     */
    private static void raiseCeiling(GameTestHelper helper) {
        AABB bounds = helper.getBounds();
        int minX = (int) Math.floor(bounds.minX) - 1;
        int minZ = (int) Math.floor(bounds.minZ) - 1;
        int maxX = (int) Math.ceil(bounds.maxX);
        int maxZ = (int) Math.ceil(bounds.maxZ);
        int y = (int) Math.ceil(bounds.maxY);
        ServerLevel level = helper.getLevel();
        if (!level.getBlockState(new BlockPos(minX + 1, y, minZ + 1)).is(Blocks.BARRIER)) {
            return;
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState barrier = Blocks.BARRIER.defaultBlockState();
        List<BlockPos> ceiling = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean edge = x == minX || x == maxX || z == minZ || z == maxZ;
                if (!edge) {
                    level.setBlock(new BlockPos(x, y, z), air, Block.UPDATE_CLIENTS);
                }
                BlockPos pos = new BlockPos(x, y + 1, z);
                level.setBlock(pos, barrier, Block.UPDATE_CLIENTS);
                ceiling.add(pos);
            }
        }
        helper.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo info) {
            }

            @Override
            public void testPassed(GameTestInfo info, GameTestRunner runner) {
                removeCeiling(level, ceiling);
            }

            @Override
            public void testFailed(GameTestInfo info, GameTestRunner runner) {
                removeCeiling(level, ceiling);
            }

            @Override
            public void testAddedForRerun(GameTestInfo info, GameTestInfo rerun, GameTestRunner runner) {
            }
        });
    }

    private static void removeCeiling(ServerLevel level, List<BlockPos> ceiling) {
        for (BlockPos pos : ceiling) {
            if (level.getBlockState(pos).is(Blocks.BARRIER)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /**
     * Puts the ground of the flat world under the structure of a test: grass at y = -1 and dirt at y = -2, also one
     * block out from the structure. The structure of a test is 2 blocks above the flat ground. Without this ground,
     * the floor of a test has air below it. A ring of grass at y = -2, 2 blocks out from the structure, makes steps of
     * one block from the flat ground: a mob from outside walks onto the floor of the test.
     */
    private static void placeGround(GameTestHelper helper) {
        AABB bounds = helper.getBounds();
        int minX = (int) Math.floor(bounds.minX);
        int minZ = (int) Math.floor(bounds.minZ);
        int maxX = (int) Math.ceil(bounds.maxX);
        int maxZ = (int) Math.ceil(bounds.maxZ);
        int y = (int) Math.floor(bounds.minY);
        ServerLevel level = helper.getLevel();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        for (int x = minX - 2; x <= maxX + 1; x++) {
            for (int z = minZ - 2; z <= maxZ + 1; z++) {
                boolean ring = x < minX - 1 || x > maxX || z < minZ - 1 || z > maxZ;
                if (ring) {
                    level.setBlock(new BlockPos(x, y - 2, z), grass, Block.UPDATE_CLIENTS);
                } else {
                    level.setBlock(new BlockPos(x, y - 1, z), grass, Block.UPDATE_CLIENTS);
                    level.setBlock(new BlockPos(x, y - 2, z), dirt, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** Registers one environment for each batch and the test instances. */
    @SubscribeEvent
    public static void onRegisterGameTests(RegisterGameTestsEvent event) {
        Map<Identifier, Holder<TestEnvironmentDefinition<?>>> environments = new HashMap<>();
        for (Entry entry : tests()) {
            TestFunction test = entry.test();
            Identifier batch = Identifier.fromNamespaceAndPath(entry.modId(),
                    test.batchName().toLowerCase(Locale.ROOT));
            Holder<TestEnvironmentDefinition<?>> environment = environments.computeIfAbsent(batch,
                    id -> event.registerEnvironment(id, environment(test.batchName())));
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(environment,
                    Identifier.parse(test.structureName()), test.maxTicks(), (int) test.setupTicks(),
                    test.required(), test.rotation(), test.manualOnly(), test.maxAttempts(),
                    test.requiredSuccesses(), test.skyAccess(), 0);
            event.registerTest(entry.id(), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, entry.id()), data));
        }
    }

    /** The tests of the shard of the run. The first call finds them. */
    private static synchronized List<Entry> tests() {
        List<Entry> found = tests;
        if (found == null) {
            found = find();
            tests = found;
        }
        return found;
    }

    private static List<Entry> find() {
        List<Entry> all = new ArrayList<>();
        ModList.get().getAllScanData().forEach(scan -> scan.getAnnotatedBy(GameTestHolder.class, ElementType.TYPE)
                .forEach(annotation -> {
                    Class<?> holder = load(annotation.clazz().getClassName());
                    String modId = holder.getAnnotation(GameTestHolder.class).value();
                    for (TestFunction test : testsOf(holder)) {
                        all.add(new Entry(modId, test));
                    }
                }));
        Set<TestFunction> selected = Collections.newSetFromMap(new IdentityHashMap<>());
        selected.addAll(GameTestShards.select(all.stream().map(Entry::test).toList()));
        return all.stream().filter(entry -> selected.contains(entry.test())).toList();
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name, true, GameTestRegistrar.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("No GameTest holder class " + name, e);
        }
    }

    /** The tests of a holder class, in the order of its methods by name. */
    private static List<TestFunction> testsOf(Class<?> holder) {
        List<TestFunction> found = new ArrayList<>();
        String prefix = holder.getSimpleName().toLowerCase(Locale.ROOT) + ".";
        List<Method> methods = new ArrayList<>(List.of(holder.getDeclaredMethods()));
        methods.sort((a, b) -> a.getName().compareTo(b.getName()));
        for (Method method : methods) {
            GameTest annotation = method.getAnnotation(GameTest.class);
            if (annotation != null) {
                checkStatic(method);
                String modId = holder.getAnnotation(GameTestHolder.class).value();
                found.add(new TestFunction(annotation.batch(), prefix + method.getName().toLowerCase(Locale.ROOT),
                        modId + ":" + annotation.template(), Rotation.NONE, annotation.timeoutTicks(),
                        annotation.setupTicks(), annotation.required(), false, annotation.attempts(),
                        annotation.requiredSuccesses(), annotation.skyAccess(), function(method)));
            }
            if (method.isAnnotationPresent(GameTestGenerator.class)) {
                checkStatic(method);
                for (Object test : (Collection<?>) invoke(method)) {
                    found.add((TestFunction) test);
                }
            }
        }
        return found;
    }

    private static void checkStatic(Method method) {
        if (!Modifier.isStatic(method.getModifiers())) {
            throw new IllegalStateException("The GameTest method " + method + " is not static");
        }
    }

    private static Object invoke(Method method, Object... arguments) {
        try {
            return method.invoke(null, arguments);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("The GameTest method " + method + " is not public", e);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(e.getCause());
        }
    }

    private static Consumer<GameTestHelper> function(Method method) {
        return helper -> invoke(method, helper);
    }
}
