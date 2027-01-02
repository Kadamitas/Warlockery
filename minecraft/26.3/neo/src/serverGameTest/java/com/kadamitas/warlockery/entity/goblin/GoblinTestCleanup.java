package com.kadamitas.warlockery.entity.goblin;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;

/** Bound statues are saved outside the test structure. Remove them even on early success or failure. */
final class GoblinTestCleanup {
    private GoblinTestCleanup() {}

    static void add(final GameTestHelper helper, final Runnable cleanup) {
        helper.testInfo.addListener(new GameTestListener() {
            @Override public void testStructureLoaded(final GameTestInfo info) { }
            @Override public void testPassed(final GameTestInfo info, final GameTestRunner runner) { cleanup.run(); }
            @Override public void testFailed(final GameTestInfo info, final GameTestRunner runner) { cleanup.run(); }
            @Override public void testAddedForRerun(
                final GameTestInfo original, final GameTestInfo rerun, final GameTestRunner runner
            ) { }
        });
    }
}
