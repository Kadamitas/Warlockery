package com.kadamitas.warlockery.client.model;

import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The two patrons have short shins and long, two-pixel-thick webbed feet. */
record PenguinLeg(ModelPart shin, ModelPart foot) {
    static PenguinLeg create(final ModelPart root, final String side) {
        final ModelPart shin = root.getChild(side + "leg");
        return new PenguinLeg(shin, shin.getChild(side + "webbed_foot"));
    }

    // The ankle is a target in model space. The knee can travel under the apron
    // as weight moves between feet, but it must not drag the planted toes along.
    void place(final float hipX, final float hipZ, final float x, final float z,
               final float lift, final float turn) {
        final float dx = 0.54F * (x - hipX);
        final float dz = 0.62F * (z - hipZ);
        final float dy = (float) Math.sqrt(Math.max(0, foot.y * foot.y - dx * dx - dz * dz));
        shin.x += x - dx;
        shin.y = 22 - lift - dy;
        shin.z += z - dz;
        shin.xRot = (float) Math.atan2(dz, Math.hypot(dx, dy));
        shin.zRot = (float) Math.atan2(-dx, dy);

        // Cancel both shin axes before turning the toes. Only tip a lifted web.
        final Vector3f local = new Quaternionf().rotationX(-shin.xRot).rotateZ(-shin.zRot)
            .rotateY(foot.yRot + turn).rotateX(-0.085F * lift).getEulerAnglesZYX(new Vector3f());
        foot.setRotation(local.x, local.y, local.z);
    }
}
