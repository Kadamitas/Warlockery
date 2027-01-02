package test.warlockery.quilt;

import com.kadamitas.warlockery.client.ManualScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import static org.lwjgl.sdl.SDLVideo.*;

/** Test the public inventory lookup and actual live widgets in a throwaway flat world. */
public final class ManualProbe implements ClientModInitializer {
    private static final String MOTION = "manual.warlockery.motion.";
    private int phase, ticks, wait, pausedAt;
    private Screen reader;
    private Object playback;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (phase < 0) return;
        try {
            long expected = SDL_WINDOW_HIDDEN | SDL_WINDOW_NOT_FOCUSABLE;
            check((SDL_GetWindowFlags(client.getWindow().handle()) & expected) == expected, "Client window became visible");
            check(++ticks < 3600, "Client timeout at phase " + phase);
            if (wait > 0) {
                wait--;
                return;
            }
            Screen screen = client.gui.screen();
            switch (phase) {
                case 0 -> {
                    if (!(screen instanceof TitleScreen)) return;
                    var level = new LevelSettings("Book probe", GameType.CREATIVE,
                        LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT);
                    client.createWorldOpenFlows().createFreshLevel("book-probe", level,
                        new WorldOptions(2718281828L, false, false), registries -> registries
                            .lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                            .value().createWorldDimensions(), screen);
                }
                case 1 -> {
                    if (client.player == null || client.level == null || screen != null) return;
                    var item = BuiltInRegistries.ITEM.get(Identifier.parse("warlockery:ruby_slippers")).orElseThrow();
                    check(ManualScreen.explain(new ItemStack(item.value()), null), "Ruby Slippers did not resolve");
                    wait = 4;
                }
                case 2 -> {
                    check(screen instanceof ManualScreen && "ruby_slippers".equals(field(screen, "selectedSection")),
                        "Wrong illustrated lesson");
                    reader = screen;
                    playback = field(screen, "playback");
                    check(playback != null && (boolean) field(playback, "playing"), "Animation did not start");
                    click(screen, MOTION + "expand");
                }
                case 3 -> {
                    check(screen.getClass().getSimpleName().equals("ManualTheatreScreen")
                        && field(screen, "playback") == playback, "Expanded view lost the animation");
                    click(screen, MOTION + "pause");
                    check(!(boolean) field(playback, "playing"), "Pause failed");
                    pausedAt = (int) field(playback, "ticks");
                    wait = 6;
                }
                case 4 -> {
                    check(pausedAt == (int) field(playback, "ticks"), "Animation advanced while paused");
                    click(screen, MOTION + "next");
                    check((int) field(playback, "step") == 1, "Next step failed");
                }
                case 5 -> {
                    click(screen, MOTION + "previous");
                    check((int) field(playback, "step") == 0, "Previous step failed");
                    click(screen, MOTION + "replay");
                    check((boolean) field(playback, "playing") && (int) field(playback, "ticks") == 0,
                        "Replay did not restart playback");
                    wait = 5;
                }
                case 6 -> {
                    check((int) field(playback, "ticks") > 0, "Replay is not advancing");
                    click(screen, "screen.warlockery.manual.back");
                }
                case 7 -> {
                    check(screen == reader && field(reader, "playback") == playback
                        && "ruby_slippers".equals(field(reader, "selectedSection")), "Back lost the lesson");
                    System.out.println("QUILT_MANUAL_PASS ruby_slippers expand pause next previous replay back");
                    phase = -1;
                    client.stop();
                    return;
                }
                default -> throw new AssertionError(phase);
            }
            phase++;
        } catch (Throwable error) {
            System.err.println("QUILT_MANUAL_FAIL phase=" + phase);
            error.printStackTrace();
            phase = -1;
            client.stop();
        }
    }

    private static Object field(Object instance, String name) throws ReflectiveOperationException {
        var field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(instance);
    }

    private static void click(Screen screen, String key) {
        String label = Component.translatable(key).getString();
        check(!label.equals(key), "Missing translation " + key);
        var button = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(b -> b.isVisible() && b.active && b.getMessage().getString().equals(label)).findFirst()
            .orElseThrow(() -> new AssertionError("Missing control " + label));
        var click = new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
            button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        check(screen.mouseClicked(click, false), "Missed control " + label);
        screen.mouseReleased(click);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
