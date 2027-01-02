package com.kadamitas.warlockery.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kadamitas.warlockery.client.SpinningWheelFibre.Fibre;
import com.kadamitas.warlockery.crafting.MachineDisplay;
import com.kadamitas.warlockery.crafting.MachineRecipeManager.Diagnostic;
import com.kadamitas.warlockery.crafting.MachineRecipeManager.MissingInput;
import com.kadamitas.warlockery.crafting.MachineStatus;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SpinningWheelDriveTest {
    private static final float RUNNING_SPEED = (float) (Math.PI / 16);
    private static final float EPSILON = 1.0E-6F;

    @Test
    void idleWheelStaysStillThenAcceleratesToRunningSpeed() {
        var motion = new SpinningWheelDrive.Motion();
        assertEquals(0F, motion.sample(0, false));
        assertEquals(0F, motion.sample(10, false));

        float first = motion.sample(11, true);
        float second = motion.sample(12, true) - first;
        assertTrue(0 < first && first < second && second < RUNNING_SPEED);
        motion.sample(30, true);
        float cruising = motion.sample(39, true);
        assertEquals(RUNNING_SPEED, motion.sample(40, true) - cruising, 0.0001F);
    }

    @Test
    void alreadyRunningWheelCompletesOneRevolutionInThirtyTwoTicks() {
        var motion = new SpinningWheelDrive.Motion();
        assertEquals(0F, motion.sample(700, true));
        assertEquals((float) Math.PI, motion.sample(716, true), EPSILON);
        assertEquals(0F, motion.sample(732, true), EPSILON);
        assertEquals(RUNNING_SPEED, motion.sample(733, true), EPSILON);
    }

    @Test
    void disengagedWheelCoastsToRestWithoutSnappingBack() {
        var motion = new SpinningWheelDrive.Motion();
        motion.sample(0, true);
        float running = motion.sample(4, true);
        float first = motion.sample(5, false);
        float second = motion.sample(6, false);
        assertTrue(0 < second - first && second - first < first - running && first - running < RUNNING_SPEED);

        motion.sample(26, false);
        motion.sample(46, false);
        float stopped = motion.sample(66, false);
        assertTrue(stopped > second);
        assertEquals(stopped, motion.sample(86, false), EPSILON);
    }

    @Test
    void partialTickRenderingPreservesPhaseAcrossStartsAndStops() {
        var coarse = new SpinningWheelDrive.Motion();
        var fine = new SpinningWheelDrive.Motion();
        coarse.sample(0, false);
        fine.sample(0, false);
        for (int tick = 1; tick <= 80; tick++) {
            boolean active = tick <= 18 || tick > 25 && tick <= 53;
            for (int part = 1; part < 8; part++) {
                fine.sample(tick - 1 + part / 8.0, active);
            }
            assertEquals(coarse.sample(tick, active), fine.sample(tick, active), EPSILON, "tick " + tick);
        }
    }

    @Test
    void pausedFramesDoNotChangePhaseOrVelocity() {
        var motion = new SpinningWheelDrive.Motion();
        motion.sample(50, true);
        float paused = motion.sample(51.5, true);
        for (int frame = 0; frame < 100; frame++) {
            assertEquals(paused, motion.sample(51.5, false));
        }
        assertEquals(paused + RUNNING_SPEED, motion.sample(52.5, true), EPSILON);
    }

    @Test
    void clockJumpsPreservePhaseAndResetVelocityToCurrentState() {
        var motion = new SpinningWheelDrive.Motion();
        motion.sample(100, true);
        float previous = motion.sample(105, true);
        assertEquals(previous, motion.sample(500, false));
        assertEquals(previous, motion.sample(501, false));
        assertEquals(previous, motion.sample(20, true));
        assertEquals(previous + RUNNING_SPEED, motion.sample(21, true), EPSILON);
    }

    @Test
    void wheelUsesEachShippedRecipeOutputFromTheFirstProcessingFrame() throws IOException {
        assertEquals(Fibre.GOLD, processingFibre("spin_golden_thread"));
        assertEquals(Fibre.FANCIFUL, processingFibre("spin_fanciful_thread"));
        assertEquals(Fibre.TORMENTED, processingFibre("spin_tormented_twine"));
        assertEquals(Fibre.WEB, processingFibre("spin_wool"));
    }

    private static Fibre processingFibre(String recipe) throws IOException {
        JsonObject json = readJson("/data/warlockery/warlockery_machine/" + recipe + ".json");
        String output = json.getAsJsonArray("outputs").get(0).getAsJsonObject().get("item").getAsString();
        var batch = new Diagnostic("warlockery:" + recipe, output, json.get("processing_time").getAsInt(), List.of(), List.of());
        return Fibre.forBatch(new MachineDisplay(batch, MachineStatus.PROCESSING, 0));
    }

    @Test
    void incompleteRecipeHintDoesNotPutFibreOnTheWheel() {
        var hint = new Diagnostic("warlockery:spin_wool", "minecraft:cobweb", 300,
            List.of(new MissingInput("#c:strings", 3)), List.of());
        assertNull(Fibre.forBatch(new MachineDisplay(hint, MachineStatus.INCOMPLETE, 0)));
        assertNull(Fibre.forBatch(MachineDisplay.EMPTY));
    }

    @Test
    void pausedWorkKeepsItsFibreAndUnknownOutputsUsePlainThread() {
        var familiar = new Diagnostic("custom:weave", "warlockery:ingredient_golden_thread", 100, List.of(), List.of());
        var unknown = new Diagnostic("custom:weave", "custom:linen", 100, List.of(), List.of());
        assertEquals(Fibre.GOLD, Fibre.forBatch(new MachineDisplay(familiar, MachineStatus.NO_ALTAR_POWER, 50)));
        assertEquals(Fibre.PLAIN, Fibre.forBatch(new MachineDisplay(unknown, MachineStatus.PROCESSING, 50)));
    }

    @Test
    void placedWheelUsesSeparateDriveWhileInventoryIncludesTheWheel() throws IOException {
        JsonObject variants = resource("blockstates/spinningwheel").getAsJsonObject("variants");
        assertEquals("warlockery:block/spinningwheel_frame", variants.getAsJsonObject("lit=false").get("model").getAsString());
        assertEquals("warlockery:block/spinningwheel_active", variants.getAsJsonObject("lit=true").get("model").getAsString());
        assertEquals("warlockery:block/spinningwheel_frame", resource("models/block/spinningwheel_active").get("parent").getAsString());
        assertEquals("warlockery:item/spinningwheel", resource("items/spinningwheel").getAsJsonObject("model").get("model").getAsString());
        assertEquals("warlockery:block/spinningwheel", resource("models/item/spinningwheel").get("parent").getAsString());
    }

    private static JsonObject resource(String path) throws IOException {
        return readJson("/assets/warlockery/" + path + ".json");
    }

    private static JsonObject readJson(String path) throws IOException {
        try (var input = SpinningWheelDriveTest.class.getResourceAsStream(path)) {
            assertNotNull(input, path);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
