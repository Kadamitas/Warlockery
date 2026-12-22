package com.kadamitas.warlockery.client.model;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;

/**
 * A client-side transition for one pose channel. Models are shared between mobs and
 * render states can be recycled, so keep timing per entity, outside both. The value
 * never retains the entity. Only sample during render-state extraction.
 */
public final class PoseBlend {
    private final Map<Entity, Transition> transitions = new WeakHashMap<>();
    private final float ticks;

    public PoseBlend(final float ticks) {
        if (!(ticks > 0.0F) || !Float.isFinite(ticks)) {
            throw new IllegalArgumentException("Expected a positive blend duration");
        }
        this.ticks = ticks;
    }

    /**
     * The initial spawn packet has no ground flag. A stationary mob on a block can otherwise
     * stay in its jump pose until its first movement update.
     */
    static boolean airborne(final Entity entity) {
        return !entity.onGround() && (Math.abs(entity.getY() - entity.yOld) > 0.001D
            || entity.getBlockStateOn().isAir());
    }

    public float sample(final Entity entity, final float partialTicks, final boolean active) {
        final double now = (double) entity.tickCount + partialTicks;
        final Transition transition = transitions.get(entity);
        if (transition == null || now < transition.start) {
            final float initial = active ? 1.0F : 0.0F;
            transitions.put(entity, new Transition(now, initial, active));
            return initial;
        }
        final float current = transition.value(now, ticks);
        if (transition.active != active) {
            transitions.put(entity, new Transition(now, current, active));
        }
        return current;
    }

    private record Transition(double start, float from, boolean active) {
        float value(final double now, final float duration) {
            final float t = Math.clamp((float) (now - start) / duration, 0.0F, 1.0F);
            final float eased = t * t * (3.0F - 2.0F * t);
            return from + ((active ? 1.0F : 0.0F) - from) * eased;
        }
    }
}
