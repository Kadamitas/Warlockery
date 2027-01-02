package test.warlockery.quilt.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.mojang.renderpearl.api.device.GpuBackend;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static org.lwjgl.sdl.SDLVideo.*;

/** This probe never claims the desktop, mouse or audio device. Only the fixture includes these hooks. */
@Mixin(Window.class)
abstract class QuietWindow {
    @Redirect(method = "createWindow", require = 1, allow = 1, at = @At(value = "INVOKE",
        target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private long hidden(GpuBackend backend, String title, int width, int height, long flags) {
        if (!"null".equals(System.getenv("ALSOFT_DRIVERS")) || (flags & SDL_WINDOW_FULLSCREEN) != 0) {
            throw new IllegalStateException("Expected a silent, windowed client");
        }
        long required = SDL_WINDOW_HIDDEN | SDL_WINDOW_NOT_FOCUSABLE;
        long window = backend.createWindow(title, width, height, flags | required);
        if (window == 0L) return 0L;
        long actual = SDL_GetWindowFlags(window);
        if ((actual & required) != required || (actual & (SDL_WINDOW_MOUSE_FOCUS | SDL_WINDOW_INPUT_FOCUS
                | SDL_WINDOW_MOUSE_GRABBED | SDL_WINDOW_MOUSE_CAPTURE | SDL_WINDOW_KEYBOARD_GRABBED)) != 0) {
            SDL_DestroyWindow(window);
            throw new IllegalStateException("SDL did not create a private test window");
        }
        System.out.println("QUIET_QUILT_WINDOW flags=" + actual);
        return window;
    }

    // 26.4.1 explicitly shows the SDL window after creating it, even when its initial flags hide it.
    @Inject(method = "show", at = @At("HEAD"), cancellable = true)
    private void stayHidden(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "updateWindowMouseGrab", at = @At("HEAD"), cancellable = true)
    private void noGrab(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "applyFullscreen", at = @At("HEAD"), cancellable = true)
    private void noFullscreen(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}

@Mixin(MouseHandler.class)
abstract class QuietMouse {
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void noGrab(CallbackInfo ci) {
        ci.cancel();
    }
}

@Mixin(InputConstants.class)
abstract class KeepCursor {
    @Inject(method = {"grabMouse", "releaseMouse"}, at = @At("HEAD"), cancellable = true, require = 2)
    private static void noWarp(Window window, double x, double y, CallbackInfo ci) {
        ci.cancel();
    }
}
