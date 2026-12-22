package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.guardian.ThornedPursuerEntity;
import com.kadamitas.warlockery.entity.guardian.ThornedPursuerRules;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** The Wild Hunt. The two grips are sockets on the same polearm, even while it turns through the swing. */
public final class ThornedPursuerModel extends EntityModel<ThornedPursuerModel.State> {
    public static final int TEXTURE_WIDTH = 160;
    public static final int TEXTURE_HEIGHT = 128;
    private static final int HOOD = 0, COAT = 1, FUR = 3, ICE = 4, EBONY = 5, HIDE = 6, TAN = 7;
    private static final int MAIL = 8, STEEL = 9, BONE = 10, BRASS = 11, SCARLET = 12, WOLF = 13;
    private static final int CLOAK = 14, EDGE = 16, ROPE = 17, BOOT = 18, AMBER = 19;
    // Keep the UV rectangles on the pixel grid and separate overlapping armor faces.
    private static final CubeDeformation LEATHER = new CubeDeformation(-0.17F, 0, -0.06F);
    private static final CubeDeformation CUFF = new CubeDeformation(0.12F, 0, 0);
    private static final CubeDeformation PLATE = new CubeDeformation(0.24F, 0, 0);
    private static final PoseBlend HORN = new PoseBlend(7);
    private static final PoseBlend STAGGER = new PoseBlend(6);

    private final ModelPart coat, hood, mantle, hem, pole, horn, net, pennant;
    private final Limb left, right;
    private final Leg leftBoot, rightBoot;

    public ThornedPursuerModel(final ModelPart root) {
        super(root);
        coat = root.getChild("coat");
        hood = coat.getChild("hood");
        mantle = coat.getChild("cloak");
        hem = mantle.getChild("train");
        pole = root.getChild("glaive");
        pennant = pole.getChild("pennant");
        horn = root.getChild("horn");
        net = root.getChild("net");
        left = new Limb(root.getChild("left_arm"), root.getChild("left_bracer"));
        right = new Limb(root.getChild("right_arm"), root.getChild("right_bracer"));
        leftBoot = new Leg(root, "left_");
        rightBoot = new Leg(root, "right_");
    }

    private static CubeListBuilder material(final int tile) {
        return CubeListBuilder.create().texOffs(tile % 5 * 32, tile / 5 * 32);
    }

    private static PartDefinition piece(final PartDefinition parent, final String name, final int tile,
        final float x, final float y, final float z, final int w, final int h, final int d) {
        return parent.addOrReplaceChild(name, material(tile).addBox(-w / 2F, -h / 2F, -d / 2F, w, h, d),
            PartPose.offset(x, y, z));
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final var coat = root.addOrReplaceChild("coat", material(COAT).addBox(-5,-12,-3,10,12,6),
            PartPose.offset(0, 7.5F, 0));
        piece(coat, "belt", BOOT, 0,-1,0, 11,2,7);
        piece(coat, "buckle", BRASS, 0,-1,-3.7F, 3,2,1);
        piece(coat, "clasp", MAIL, 0,-1,-4.26F, 1,1,1);
        coat.addOrReplaceChild("baldric", material(HIDE).addBox(-1,-6,-0.5F,2,12,1),
            PartPose.offsetAndRotation(0,-6.85F,-3.24F,0,0,0.75F));
        piece(coat,"pouch",HIDE,-4.57F,-0.25F,-2.94F,3,4,2);
        piece(coat,"pouch_flap",TAN,-4.57F,-1.11F,-3.5F,3,2,2);
        piece(coat,"stud",BRASS,-4.57F,-0.85F,-4.21F,1,1,1);
        piece(coat,"gorget",SCARLET,0,-11.48F,-0.69F,10,3,7);
        piece(coat,"scarf",SCARLET,-1,-10.61F,-3.98F,6,2,2);
        piece(coat,"mantle",FUR,0,-11.65F,1.03F,14,3,6);
        piece(coat,"medallion",BRASS,0,-8.54F,-4.29F,3,3,1);
        piece(coat,"medallion_stone",ICE,0,-8.54F,-4.88F,1,1,1);
        final var cloak = coat.addOrReplaceChild("cloak", material(CLOAK).addBox(-6,0,-1,12,12,2),
            PartPose.offsetAndRotation(0,-11,3.82F,0.13F,0,0));
        final var train = cloak.addOrReplaceChild("train", material(CLOAK).addBox(-6,-0.35F,-1,12,8,2,new CubeDeformation(-0.12F,0,0)),
            PartPose.offset(0,11.8F,0));
        train.addOrReplaceChild("border",material(MAIL).addBox(-6,-0.5F,-1.5F,12,1,3,CUFF),
            PartPose.offset(0,6.95F,0));
        piece(cloak,"skin",FUR,0,2.43F,1.31F,10,5,2);
        piece(cloak,"pelt",WOLF,0,5.83F,1.37F,6,3,2);
        piece(cloak,"tail",FUR,0,8.16F,1.49F,3,3,2);
        // Two steel-tipped hunting spears in leather loops on the outside of the cloak.
        for (int i=0; i<2; i++) {
            final var spare = coat.addOrReplaceChild("spare_"+i, material(HIDE).addBox(-0.75F,-14,-0.75F,1.5F,26,1.5F),
                PartPose.offsetAndRotation(-2.5F+i*2.4F,-4.5F,7.7F+i*0.45F,0,0,-0.45F+i*0.11F));
            piece(spare,"loop",TAN,0,-6,0,3,3,3);
            piece(spare,"rivet",BRASS,0,-6,1.6F,1,1,1);
            piece(spare,"ferrule",BRASS,0,11.5F,0,2,2,2);
            piece(spare,"collar",BRASS,0,-13.2F,0,3,2,3);
            piece(spare,"head",STEEL,0,-16.34F,0,2,5,2);
            piece(spare,"point",EDGE,0,-19.4F,0,1,2,1);
            piece(spare,"lug",MAIL,0,-14.5F,0,4,1,1);
        }
        final var hood = coat.addOrReplaceChild("hood",material(HOOD).addBox(-4,-7,-5,8,8,8),
            PartPose.offset(0,-12.4F,-0.69F));
        piece(hood,"cowl",CLOAK,0,-6.66F,-0.73F,9,2,8);
        piece(hood,"mask",MAIL,0,-0.78F,-5.12F,5,3,1);
        piece(hood,"nasal",STEEL,0,-2.47F,-5.63F,1,4,1);
        piece(hood,"circlet",BRASS,0,-5.62F,-5.02F,7,1,1);
        for (int sign : new int[]{-1,1}) {
            final String s = sign > 0 ? "left_" : "right_";
            piece(hood,s+"eye",ICE,1.96F*sign,-2.81F,-4.92F,2,1,1);
            piece(hood,s+"ember",AMBER,1.96F*sign,-2.81F,-5.02F,2,1,1);
            piece(hood,s+"cheek",MAIL,3.13F*sign,-0.84F,-4.94F,1,3,2);
            hood.addOrReplaceChild(s+"brow", material(STEEL).addBox(-1.5F,-0.5F,-0.5F,3,1,1),
                PartPose.offsetAndRotation(1.83F*sign,-3.91F,-5.29F,0,0,-0.21F*sign));
            final var antler = hood.addOrReplaceChild(s+"antler", material(BONE).addBox(-1,-5,-1,2,6,2),
                PartPose.offsetAndRotation(3.58F*sign,-5.73F,-1,-0.38F,0,sign*0.78F));
            antler.addOrReplaceChild("fork",material(BONE).addBox(-0.5F,-5,-0.5F,1,6,1),
                PartPose.offsetAndRotation(0,-4.74F,0,0,0,-sign*0.63F));
            antler.addOrReplaceChild("tine",material(BONE).addBox(-0.5F,-4,-0.5F,1,4,1),
                PartPose.offsetAndRotation(0,-2.41F,0,0.6F,0,-sign*0.94F));
            piece(hood,s+"socket",BRASS,3.93F*sign,-5.93F,-0.98F,2,2,3);
            piece(coat,s+"pelt",WOLF,5.37F*sign,-11.23F,-1.4F,5,3,6);
            piece(coat,s+"ruff",FUR,4.97F*sign,-9.52F,-2.05F,4,2,5);
            piece(coat,s+"mantle_tip",WOLF,4.42F*sign,-8.49F,-2.87F,2,2,3);
            root.addOrReplaceChild(s+"arm",material(HIDE).addBox(-2,-0.66F,-2,4,9,4,LEATHER),PartPose.offset(sign*6,-3,0));
            final var sleeve = root.addOrReplaceChild(s+"bracer",material(MAIL).addBox(-2,-0.35F,-2,4,8,4),
                PartPose.offset(sign*6,4,0));
            sleeve.addOrReplaceChild("rim",material(BRASS).addBox(-2,-0.5F,-2.5F,4,1,5,CUFF),PartPose.offset(0,1,0));
            sleeve.addOrReplaceChild("binding",material(STEEL).addBox(-2,-0.5F,-2.5F,4,1,5,CUFF),PartPose.offset(0,5.84F,0));
            sleeve.addOrReplaceChild("glove",material(BOOT).addBox(-2,-1.5F,-2,4,3,4,LEATHER),PartPose.offset(0,7.86F,0));
            final var leg = root.addOrReplaceChild(s+"leg",material(BOOT).addBox(-2,-0.52F,-2,4,8,4),
                PartPose.offset(sign*2.72F,7.23F,0));
            // Each split panel hangs from its own hip, outside the trouser leg.
            piece(leg,"coattail",CLOAK,sign*2.06F,2.62F,0.34F,1,5,5);
            final var shin = leg.addOrReplaceChild("shin",material(HIDE).addBox(-2,-0.38F,-2,4,8,4,LEATHER),
                PartPose.offset(0,7.35F,0));
            shin.addOrReplaceChild("knee",material(MAIL).addBox(-2,-1.5F,-1,4,3,2,PLATE),
                PartPose.offset(0,0,-1.83F));
            shin.addOrReplaceChild("strap",material(TAN).addBox(-2,-0.5F,-2.5F,4,1,5,CUFF),
                PartPose.offset(0,4.28F,-0.1F));
            // Boots own their footprint. A bent knee, breathing or an aiming twist
            // must never rotate a planted sole through a second chain of transforms.
            root.addOrReplaceChild(s+"boot",material(BOOT).addBox(-2,0,-4.33F,4,3,7,
                new CubeDeformation(0.18F,0,0)),PartPose.offset(sign*2.72F,21,0));
        }
        tools(root);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void tools(final PartDefinition root) {
        final var pole = root.addOrReplaceChild("glaive", CubeListBuilder.create(), PartPose.offset(0,4,-9));
        pole.addOrReplaceChild("shaft", material(HIDE).addBox(-7,-1,-1,14,2,2),
            new PartPose(0,0,0,0,0,0,2.08F,0.74F,0.74F));
        piece(pole,"ferrule",MAIL,-14.4F,0,0,3,2,2);
        piece(pole,"counterweight",BRASS,-16,0,0,1,3,3);
        for (int i : new int[]{-1,1}) {
            piece(pole,"grip_"+i,TAN,i*4.8F,0,0,6,2,2);
            piece(pole,"ring_"+i,BRASS,i*8.31F,0,0,1,2,2);
        }
        piece(pole,"socket",MAIL,13,0,0,5,3,3);
        piece(pole,"collar",BRASS,11,0,0,1,4,4);
        piece(pole,"blade",STEEL,18.2F,0,0,7,3,2);
        piece(pole,"edge",EDGE,17.8F,-1.6F,0,6,1,1);
        piece(pole,"spine",MAIL,17.3F,0,0,5,1,3);
        piece(pole,"tip",EDGE,22.5F,0,0,3,1,1);
        for (int i : new int[]{-1,1}) {
            pole.addOrReplaceChild("lug_"+i,material(STEEL).addBox(-1,-2,-0.5F,2,4,1),
                PartPose.offsetAndRotation(14.3F,i*2.4F,0,0,0,-i*0.38F));
        }
        final var silk = pole.addOrReplaceChild("pennant",material(SCARLET).addBox(-1.5F,0,-0.5F,3,7,1),
            PartPose.offset(11,1,0));
        piece(silk,"tip",SCARLET,-0.5F,7.5F,0,2,2,1);
        piece(silk,"stripe",BRASS,0,5.4F,-0.08F,3,1,1);

        // The horn pivots at the mouthpiece. Its bell points out and up during the call.
        final var horn = root.addOrReplaceChild("horn",material(BRASS).addBox(-0.5F,-0.5F,-2,1,1,3),
            PartPose.offset(-5,7,-4));
        piece(horn,"stem",BONE,0,0,-3,2,2,3);
        piece(horn,"band",BRASS,0,-0.14F,-4.22F,3,3,1);
        piece(horn,"curve",BONE,0,-0.54F,-5.44F,3,3,2);
        piece(horn,"bell",BRASS,0,-1.3F,-6.8F,4,4,1);
        piece(horn,"hollow",EBONY,0,-1.3F,-7.02F,3,3,1);

        final var net = root.addOrReplaceChild("net",CubeListBuilder.create(),PartPose.offset(5,6,-4));
        for (int i = -2; i <= 2; i++) {
            for (int sign : new int[]{-1,1}) {
                net.addOrReplaceChild("cord_"+i+"_"+sign,material(ROPE).addBox(-0.5F,-5,-0.5F,1,10,1),
                    new PartPose(2.05F*i,sign*2.05F*i,0.14F*sign,0,0,sign*0.785F,0.57F,1.26F,0.57F));
            }
            piece(net,"weight_"+i,MAIL,2.05F*i-4.34F,2.05F*i+4.34F,0,1,1,1);
        }
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final BossPose pose = state.pose;
        final float effort = pose.weight();
        final float t = pose.ticksFromRelease();
        final boolean throwing = pose.move() == BossMove.HUNT_THROW;
        // Travel through the target in one continuous arc, without stopping on the contact frame.
        final float travel = eased((t + 7) / 14) * (1 - pose.recovery());
        final float sweep = pose.move() == BossMove.HUNT_CLEAVE ? effort : 0;
        final float cut = pose.move() == BossMove.HUNT_CLEAVE ? travel : 0;
        final float thrust = throwing ? eased((t + 24) / 14) * (1 - eased((t - 5) / 22)) : 0;
        final float lunge = throwing ? eased((t + 7) / 9) * (1 - eased((t - 4) / 15)) : 0;
        final float cast = pose.move() == BossMove.HUNT_SNARE ? effort : 0;
        final float toss = pose.move() == BossMove.HUNT_SNARE ? travel : 0;
        final float call = state.horn;
        hood.getChild("left_ember").visible = hood.getChild("right_ember").visible = state.bloodied;
        final float pace = state.walkAnimationPos * 0.72F;
        final float speed = Math.clamp(state.walkAnimationSpeed, 0F, 1F);
        final float drive = speed * eased((speed - 0.045F) / 0.12F) * (1 - effort) * (1 - call);
        final float breath = Mth.sin(state.ageInTicks * 0.109F);
        final float shift = 0.18F * breath - drive * Mth.sin(pace) * Mth.sin(pace) * 0.64F;
        coat.y += shift + 1.35F * sweep + thrust + 1.6F * lunge + state.stagger + 0.57F * call;
        coat.xRot = 0.036F + drive*0.16F + state.stagger*0.29F - call*0.075F + cut*0.15F
            - thrust*0.1F + lunge*0.43F - cast*0.14F + toss*0.42F;
        coat.yRot = drive * 0.19F * Mth.cos(pace) - 0.68F*sweep + 1.6F*cut + 0.86F*thrust - 1.48F*lunge
            - 0.55F*cast + 1.02F*toss;
        hood.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD,-0.82F,0.82F)*(1-call) - coat.yRot*0.85F;
        hood.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD,-0.51F,0.48F)*(1-call)
            - coat.xRot*0.78F - 0.26F*call + 0.18F*state.stagger;
        mantle.xRot += 0.045F*breath + 0.31F*drive + 0.35F*lunge;
        mantle.yRot -= 0.52F*coat.yRot;
        hem.xRot = 0.12F + 0.09F*Mth.sin(state.ageInTicks*0.11F-1.4F) + drive*0.18F + 0.32F*cut;
        // Set the rear foot first, transfer weight, then plant the lead foot before release.
        // The snare leaves the right hand on the upright spear and leads with the opposite boot.
        final boolean netCast = pose.move() == BossMove.HUNT_SNARE;
        final int leadSide = netCast ? -1 : 1;
        final var brace = switch (pose.move()) {
            case HUNT_THROW -> BossFootwork.step(t, -23, -15, 10, 18);
            case HUNT_CLEAVE -> BossFootwork.step(t, -20, -13, 7, 14);
            case HUNT_SNARE -> BossFootwork.step(t, -22, -14, 6, 13);
            default -> BossFootwork.REST;
        };
        final var lead = switch (pose.move()) {
            case HUNT_THROW -> BossFootwork.step(t, -13, -3, 21, 32);
            case HUNT_CLEAVE -> BossFootwork.step(t, -12, -5, 17, 27);
            case HUNT_SNARE -> BossFootwork.step(t, -12, -4, 15, 25);
            default -> BossFootwork.REST;
        };
        final float transfer = pose.active() ? eased((t + 7) / 10) : 0;
        final float weight = lead.plant() * transfer - brace.plant() * (1 - transfer);
        coat.x = leadSide * (0.82F * weight + 0.48F * (brace.lift() - lead.lift()));
        coat.z = -weight * (throwing ? 1.22F : 0.72F);
        final float reach = throwing ? 4.85F : netCast ? 3.72F : 3.25F;
        leftBoot.step(coat,1,pace,drive,leadSide > 0 ? lead : brace,leadSide > 0 ? -reach : 2.45F);
        rightBoot.step(coat,-1,pace+Mth.PI,drive,leadSide < 0 ? lead : brace,leadSide < 0 ? -reach : 2.45F);

        // Carry the spear upright outside the right shoulder. The off hand only joins
        // the shaft when winding up a sweep. All coordinates are in model space.
        final float carry = 0.52F * drive * Mth.cos(pace);
        pole.x = -10.85F;
        pole.y = -0.28F + shift + carry + 0.8F * state.stagger;
        pole.z = -4.82F - 1.8F * drive * Mth.sin(pace);
        pole.yRot = 0.16F + 0.1F * drive;
        pole.zRot = -1.68F + 0.018F * breath + 0.036F * drive * Mth.sin(pace);
        if (pose.move() == BossMove.HUNT_CLEAVE) {
            final float grip = eased((t + 20) / 11) * (1 - eased((t - 13) / 15));
            pole.x = Mth.lerp(grip, pole.x, 3.4F*sweep - 6.5F*cut);
            pole.y = Mth.lerp(grip, pole.y, 1.7F - 2.8F*sweep + 7.2F*cut);
            pole.z = Mth.lerp(grip, pole.z, -9.55F - 1.45F*sweep + 1.6F*cut);
            pole.yRot = Mth.lerp(grip, pole.yRot, 0.23F - 0.52F*sweep + 3.31F*cut);
            pole.zRot = Mth.lerp(grip, pole.zRot, -0.31F + 0.21F*sweep + 0.24F*cut);
        }
        // Cock the wrist behind the helmet, drive the elbow forward, then follow
        // through with an empty hand before drawing the next spear over the shoulder.
        final float load = throwing ? eased((t + 24) / 14) : 0;
        final float driveArm = throwing ? eased((t + 7) / 8.5F) : 0;
        final float reload = throwing ? eased((t - 2) / 11) : 0;
        final float settle = throwing ? eased((t - 12) / 21) : 0;
        if (throwing) {
            final float arc = 4 * driveArm * (1 - driveArm);
            pole.x = Mth.lerp(settle, Mth.lerp(reload,
                Mth.lerp(load, pole.x, -12.4F + 7.3F*driveArm), -9.4F), pole.x) - 16 * settle * (1 - settle);
            pole.y = Mth.lerp(settle, Mth.lerp(reload,
                Mth.lerp(load, pole.y, -11.6F + 8.1F*driveArm - 4.2F*arc), -1.4F), pole.y);
            pole.z = Mth.lerp(settle, Mth.lerp(reload,
                Mth.lerp(load, pole.z, 9.8F - 23.2F*driveArm), 5.5F), pole.z);
            pole.yRot = Mth.lerp(settle, Mth.lerp(reload,
                Mth.lerp(load, pole.yRot, 1.43F - 0.14F*driveArm), 0.04F), pole.yRot);
            pole.zRot = Mth.lerp(settle, Mth.lerp(reload,
                Mth.lerp(load, pole.zRot, -0.65F + 2.04F*driveArm), -1.96F), pole.zRot);
        }
        pole.visible = !throwing || t < 0 || t >= 13;
        coat.getChild("spare_0").visible = !throwing || t < 13 || settle >= 0.99F;
        pennant.zRot = -pole.zRot + 0.11F*breath + 0.4F*lunge;
        pennant.xRot = 0.18F + drive*0.26F + cut*0.64F;
        horn.x = Mth.lerp(call, -6.25F + coat.x - 1.5F*effort, 0.53F);
        horn.y = coat.y - 0.67F - 12.12F*call;
        horn.z = Mth.lerp(call, -3.84F + coat.z, -5.72F);
        horn.xRot = 1.39F - 1.66F*call;
        horn.yRot = -0.42F - 0.42F*call;
        final Vector3f rear = point(pole,-4.8F*(1-load*(1-settle)),0,0);
        final Vector3f front = new Vector3f(9.1F, 10.0F + shift, -3.6F + 3.3F*drive*Mth.sin(pace));
        if (pose.move() == BossMove.HUNT_CLEAVE) {
            front.lerp(point(pole,4.8F,0,0), eased((t + 17) / 9) * (1 - eased((t - 11) / 10)));
        }
        front.lerp(point(horn,0,0,-3.45F),call);
        net.x = 5.43F + 7.34F*cast - 8.22F*toss;
        net.y = coat.y - 0.21F - 17.6F*cast + 11.4F*toss;
        net.z = -4.14F + 1.7F*cast - 13.4F*toss;
        net.zRot = -0.68F + 0.96F*cast;
        net.xRot = -0.28F + 1.41F*toss;
        net.xScale = net.yScale = 0.31F + 0.47F*cast + 0.16F*toss;
        net.visible = pose.move() == BossMove.HUNT_SNARE ? pose.strike() < 0.03F : state.netReady;
        if (throwing) {
            front.lerp(new Vector3f(6.2F + 4.6F*lunge, -1.5F + 6*lunge, -16.2F + 13*lunge),
                thrust);
        }
        front.lerp(new Vector3f(net.x,net.y,net.z),cast);
        right.reach(coat,-1,rear,load * (1 - driveArm));
        left.reach(coat,1,front,0);
    }

    private static float eased(final float value) {
        final float t = Math.clamp(value, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static Vector3f point(final ModelPart part, final float x, final float y, final float z) {
        return new Vector3f(x,y,z).rotateX(part.xRot).rotateY(part.yRot).rotateZ(part.zRot).add(part.x,part.y,part.z);
    }
    private record Limb(ModelPart upper, ModelPart lower) {
        // Project an outward elbow hint onto the plane perpendicular to the shoulder-to-grip line.
        void reach(final ModelPart coat, final int side, final Vector3f hand, final float cocked) {
            final Vector3f shoulder = point(coat,side*6.18F,-10.43F,0);
            final Vector3f line = new Vector3f(hand).sub(shoulder);
            final float length = Math.max(0.001F,line.length());
            line.div(length);
            final Vector3f elbow = new Vector3f(side*(0.57F + cocked),1-0.73F*cocked,0.46F+0.35F*cocked);
            elbow.fma(-elbow.dot(line),line);
            if (elbow.lengthSquared() < 0.0001F) elbow.set(side,0,0);
            final float slack = 8.1F*8.1F - length*length*0.25F;
            final float bend = (float) Math.sqrt(0.5 * (slack + Math.hypot(slack, 11.0)));
            // Keep both sleeves oriented to the elbow hinge. Solving each segment
            // from yaw independently causes a half-turn when the hand passes overhead.
            final Vector3f hinge = line.cross(elbow, new Vector3f()).normalize(side);
            elbow.normalize(bend).add(shoulder).fma(length*0.5F,line);
            aim(upper,shoulder,elbow,hinge);
            aim(lower,elbow,hand,hinge);
        }

        private static void aim(final ModelPart segment, final Vector3f a, final Vector3f b,
                                final Vector3f hinge) {
            final Vector3f axis = new Vector3f(b).sub(a);
            segment.setPos(a.x, a.y, a.z);
            segment.yScale = axis.length() / 8;
            axis.normalize();
            segment.zRot = (float) Math.atan2(hinge.y, hinge.x);
            segment.yRot = (float) Math.atan2(-hinge.z, Math.hypot(hinge.x, hinge.y));
            segment.xRot = (float) Math.atan2(axis.z, hinge.x * axis.y - hinge.y * axis.x);
        }
    }
    private record Leg(ModelPart thigh, ModelPart shin, ModelPart boot) {
        Leg(final ModelPart root, final String side) {
            this(root.getChild(side + "leg"), root.getChild(side + "leg").getChild("shin"),
                root.getChild(side + "boot"));
        }

        void step(final ModelPart hips, final int side, final float phase, final float speed,
                  final BossFootwork.Step step, final float stride) {
            final float swing = Math.max(0, Mth.sin(phase));
            final float walkLift = 2.12F * swing * swing * speed;
            boot.x = side * (2.72F + step.plant() * 1.26F);
            boot.y = 21 - walkLift - 2.05F * step.lift();
            boot.z = stride * step.plant() + 3.86F * speed * Mth.cos(phase);
            boot.yRot = -side * (0.055F + (stride > 0 ? 0.37F : 0.15F) * step.plant());
            boot.xRot = 0.14F * walkLift * Mth.cos(phase) + 0.13F * step.lift();
            final float turn = hips.yRot * 0.43F;
            thigh.setPos(hips.x + side * 2.72F * Mth.cos(turn), hips.y - 0.27F,
                hips.z - side * 2.72F * Mth.sin(turn));

            // Solve the knee to a fixed ground-space ankle, even while the belt turns above it.
            final float dx = boot.x - thigh.x;
            final float dy = boot.y - thigh.y;
            final float dz = boot.z - thigh.z;
            final float down = (float) Math.hypot(dx, dy);
            final float span = (float) Math.hypot(down, dz);
            final float extra = span - 14.35F;
            final float extension = 0.25F * (extra + (float) Math.hypot(extra, 0.4F));
            final float a = 7.35F + extension;
            shin.y = a;
            final float b = 7 + extension;
            final float bend = (float) Math.acos(Math.clamp((span*span - a*a - b*b) / (2*a*b), -1F, 1F));
            thigh.zRot = (float) Math.atan2(-dx, dy);
            thigh.xRot = (float) (Math.atan2(dz, down) - Math.atan2(b*Mth.sin(bend), a + b*Mth.cos(bend)));
            shin.xRot = bend;
            shin.yScale = b / 7;
        }
    }

    public static void extractRenderState(final ThornedPursuerEntity entity, final State state, final float partialTicks) {
        final var phase = entity.presentationPhase();
        state.bloodied = entity.getHealth() <= entity.getMaxHealth() * 0.5F;
        state.netReady = entity.presentationNetReady();
        state.pose = entity.bossAction().pose(partialTicks);
        state.horn = HORN.sample(entity, partialTicks, phase == ThornedPursuerRules.Phase.BAY);
        state.stagger = STAGGER.sample(entity, partialTicks, phase == ThornedPursuerRules.Phase.RECOVER);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public boolean bloodied;
        public boolean netReady = true;
        public float horn;
        public float stagger;
    }
}
