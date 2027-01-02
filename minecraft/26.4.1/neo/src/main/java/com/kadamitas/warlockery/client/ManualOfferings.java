package com.kadamitas.warlockery.client;

import static com.kadamitas.warlockery.client.ManualCanvas.clamp;
import static com.kadamitas.warlockery.client.ManualCanvas.lerp;

import com.kadamitas.warlockery.client.ManualArticleCatalog.Pictogram;
import java.util.List;
import net.minecraft.network.chat.Component;

/** Each stack leaves the casting hand in turn and lands on the golden heart. */
record ManualOfferings(int handX, int handY, int heartX, int heartY, int tallyX, int tallyY) {
    // Playback reserves the last part of a step for looking at the result.
    static final int TICKS_PER_STACK = 18;
    private static final int GOLD = 0xFFD36E;

    private static String icon(Pictogram stack) {
        return stack.potion().isEmpty() ? stack.itemId() : ManualCanvas.potionIcon(stack.potion());
    }

    void draw(ManualCanvas c, List<Pictogram> stacks, float t, boolean showCount) {
        if (stacks.isEmpty()) return;
        float elapsed = clamp(t) * stacks.size();
        int active = Math.min((int) elapsed, stacks.size() - 1);
        float part = elapsed - active;
        // Give the next offering room while keeping the pile on the central mark.
        for (int i = 0; i < active; i++) {
            float settle = i + 1 == active ? clamp(part * 4) : 1;
            double angle = i * 2.4;
            int x = heartX + (int) Math.round(6 * Math.cos(angle) * settle);
            int y = heartY + (int) Math.round(5 * Math.sin(angle) * settle);
            c.item(icon(stacks.get(i)), x, y, lerp(16, 11, settle));
        }

        Pictogram stack = stacks.get(active);
        float flight = clamp((part - .09F) / .70F);
        c.travel(icon(stack), handX, handY, heartX, heartY, flight);
        if (!showCount) return;
        c.label(Component.literal((active + 1) + " / " + stacks.size()), tallyX, tallyY, 42, GOLD);
        if (stack.count() > 1) {
            c.label(Component.literal("×" + stack.count()), tallyX, tallyY + 11, 30, 0xFFF0D2);
        }
        if (flight == 1 && part < 1) {
            int offset = lerp(7, 12, (part - .79F) / .21F);
            c.spark(heartX - offset, heartY + 3, GOLD);
            c.spark(heartX + offset, heartY - 3, GOLD);
        }
    }
}
