package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.network.ModNetwork.BrewTintPayload;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;

/** Bind color to the tracked entity and then to the render state captured for this frame. */
public final class BrewTintState {
    private static final Map<LivingEntity, Tint> TINTS = new WeakHashMap<>();
    private static final Map<LivingEntityRenderState, Integer> FRAME_COLORS = new WeakHashMap<>();

    private BrewTintState() {
    }

    public static void update(final BrewTintPayload payload) {
        final var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(payload.entityId()) instanceof LivingEntity target)) {
            return;
        }
        if (payload.ticks() <= 0) {
            TINTS.remove(target);
        } else {
            TINTS.put(target, new Tint(ARGB.opaque(payload.rgb()), level.getGameTime() + payload.ticks()));
        }
    }

    public static void capture(final LivingEntity entity, final LivingEntityRenderState state) {
        if (TINTS.isEmpty() && FRAME_COLORS.isEmpty()) {
            return;
        }
        final Tint tint = TINTS.get(entity);
        if (tint == null || entity.level().getGameTime() >= tint.expiration()) {
            FRAME_COLORS.remove(state);
            if (tint != null) {
                TINTS.remove(entity);
            }
        } else {
            FRAME_COLORS.put(state, tint.argb());
        }
    }

    public static int multiply(final LivingEntityRenderState state, final int original) {
        final Integer tint = FRAME_COLORS.get(state);
        return tint == null ? original : ARGB.multiply(original, tint);
    }

    private record Tint(int argb, long expiration) {
    }
}
