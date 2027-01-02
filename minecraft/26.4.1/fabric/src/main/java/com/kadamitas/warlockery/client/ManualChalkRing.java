package com.kadamitas.warlockery.client;

import static com.kadamitas.warlockery.client.ManualCanvas.clamp;
import static com.kadamitas.warlockery.client.ManualCanvas.lerp;

import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;

/** One flight from the casting hand, followed by one clockwise lap of a real ring. */
record ManualChalkRing(String chalk, int color, List<BlockPos> marks) {
    private static final float LANDING = .2F;

    static ManualChalkRing from(ChalkCircleLayout.Ring ring) {
        // The shape checker pairs opposite sides. Drawing needs adjacent marks instead.
        var points = ring.size().offsets().stream()
            .sorted(Comparator.comparingDouble(p -> Math.atan2(p.getZ(), p.getX()))).toList();
        return switch (ring.glyph()) {
            case "circleglyphgolden" -> new ManualChalkRing("chalkheart", 0xFFD36E, points);
            case "circleglyphinfernal" -> new ManualChalkRing("chalkinfernal", 0x76ACFF, points);
            case "circleglyph_veil" -> new ManualChalkRing("chalk_veil", 0xEE9DFA, points);
            default -> new ManualChalkRing("chalkritual", 0xFFF0D2, points);
        };
    }

    private float distance(float t) {
        return clamp((t - LANDING) / (1 - LANDING)) * marks.size();
    }

    int drawn(float t) {
        return t < LANDING ? 0 : Math.min(marks.size(), (int) distance(t) + 1);
    }

    void drawChalk(ManualCanvas c, int handX, int handY, int cx, int cy, int spacing, float t) {
        // Land the lower left tip on the first mark. Only the launch has an arc.
        float distance = distance(t);
        int index = Math.min(marks.size() - 1, (int) distance);
        var mark = marks.get(index);
        int x = cx + mark.getX() * spacing, y = cy + mark.getZ() * spacing;
        if (t < LANDING) {
            c.travel(chalk, handX, handY, x + 5, y - 5, t / LANDING);
            return;
        }
        var next = marks.get((index + 1) % marks.size());
        int tipX = lerp(x, cx + next.getX() * spacing, distance - index);
        int tipY = lerp(y, cy + next.getZ() * spacing, distance - index);
        c.spark(tipX, tipY, 0xFFF0D2);
        c.item(chalk, tipX + 5, tipY - 5);
    }
}
