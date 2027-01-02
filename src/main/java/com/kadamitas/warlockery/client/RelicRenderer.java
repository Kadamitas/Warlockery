package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.StatueBlock;
import com.kadamitas.warlockery.block.entity.RelicBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Only the moving inlays are submitted here. The stone, timber and fittings stay in the chunk mesh. */
public final class RelicRenderer implements BlockEntityRenderer<RelicBlockEntity, RelicRenderer.State> {
    private static final Identifier SILVER = texture("iron_block");
    private static final Identifier JADE = texture("emerald_block");
    private static final Identifier LIGHT = texture("diamond_block");
    private static final Identifier AMETHYST = texture("amethyst_block");
    private static final Identifier GOLD = texture("gold_block");
    private static final Identifier BLOOD = texture("redstone_block");
    private final ModelPart cube;

    private static Identifier texture(final String name) {
        return Identifier.withDefaultNamespace("textures/block/" + name + ".png");
    }

    public RelicRenderer(final BlockEntityRendererProvider.Context context) {
        final MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("inlay",
            CubeListBuilder.create().texOffs(3, 3).addBox(-1, -1, -1, 2, 2, 2), PartPose.ZERO);
        cube = LayerDefinition.create(mesh, 16, 16).bakeRoot().getChild("inlay");
    }

    public static final class State extends BlockEntityRenderState {
        private String id = "";
        private boolean active;
        private boolean wallWeave;
        private StatueBlock.Part section = StatueBlock.Part.SINGLE;
        private float yaw;
        private float phase;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(final RelicBlockEntity entity, final State state, final float partialTicks,
        final Vec3 cameraPosition, final ModelFeatureRenderer.@Nullable CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTicks, cameraPosition, overlay);
        final var block = entity.getBlockState();
        state.id = BuiltInRegistries.BLOCK.getKey(block.getBlock()).getPath();
        state.section = block.getValueOrElse(StatueBlock.PART, StatueBlock.Part.SINGLE);
        state.active = block.getValueOrElse(BlockStateProperties.ENABLED, false);
        final Direction face = block.getValueOrElse(BlockStateProperties.FACING, Direction.UP);
        state.wallWeave = state.id.equals("dreamcatcher") && face.getAxis().isHorizontal();
        state.yaw = 180 - (state.wallWeave ? face
            : block.getValueOrElse(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)).toYRot();
        final long tick = entity.getLevel().getGameTime() + entity.getBlockPos().hashCode();
        state.phase = (Math.floorMod(tick, 240) + partialTicks) * (Mth.TWO_PI / 240);
    }

    @Override
    public void submit(final State state, final PoseStack pose, final SubmitNodeCollector out,
        final CameraRenderState camera) {
        // The center of the figure hosts its one moving detail, even on a nine-block monument.
        if (state.section != StatueBlock.Part.SINGLE && state.section != StatueBlock.Part.MIDDLE) return;
        final boolean monument = state.section == StatueBlock.Part.MIDDLE;
        final float t = state.phase;
        final float wave = Mth.sin(3 * t);
        final int glow = LightCoordsUtil.lightCoordsWithEmission(state.lightCoords, 11);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.rotate(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-0.5, 0, -0.5);
        switch (state.id) {
            case "statuegoddess" -> {
                if (monument) {
                    gem(pose, out, LIGHT, glow, 8, 14.19F + wave * 0.47F, 1.93F, 2.18F, 2 * t);
                    for (int i = 0; i < 3; i++) {
                        final float angle = t * 3 + i * Mth.TWO_PI / 3;
                        gem(pose, out, SILVER, glow, 8 + Mth.cos(angle) * 2.47F, 13.87F + Mth.sin(angle),
                            1.93F + 1.46F * Mth.sin(angle), 0.57F, angle);
                    }
                    break;
                }
                // A suspended drop above the palms, with two smaller drops spiralling inward.
                gem(pose, out, LIGHT, glow, 8, 9.87F + wave * 0.34F, 3.2F, 1.24F, 2 * t);
                for (int i = 0; i < 2; i++) {
                    final float a = 3 * t + i * Mth.PI;
                    gem(pose, out, SILVER, glow, 8 + Mth.cos(a) * 1.44F,
                        9.35F + 0.53F * Mth.sin(a), 3.2F + Mth.sin(a) * 0.86F, 0.34F, a);
                }
            }
            case "statueofworship" -> {
                // Turn a single embossed coin on the outstretched offering tray.
                pose.pushPose();
                if (monument) {
                    pose.translate(20.45F / 16, (11.32F + wave * 0.37F) / 16, 1.95F / 16);
                    pose.scale(2.16F, 2.16F, 2.16F);
                } else {
                    pose.translate(5.27F / 16, (8.78F + wave * 0.21F) / 16, 3.43F / 16);
                }
                pose.rotate(Axis.YP.rotation(t * 2));
                box(pose, out, SILVER, state.lightCoords, 0, 0, 0, 1.94F, 1.36F, 0.39F);
                box(pose, out, SILVER, state.lightCoords, 0, 0, 0, 1.36F, 1.94F, 0.36F);
                box(pose, out, GOLD, glow, 0, 0, 0, 0.62F, 0.62F, 0.52F);
                pose.popPose();
            }
            case "broken_hexes_statue" -> {
                if (state.active) {
                    for (int i = 0; i < 4; i++) {
                        final float angle = t * 3 + i * Mth.HALF_PI;
                        final float radius = 1.45F + 0.36F * Mth.sin(6 * t);
                        if (monument) {
                            gem(pose, out, LIGHT, glow, 8 + Mth.cos(angle) * radius * 2.36F,
                                7.52F + Mth.sin(angle) * radius * 2, -1.02F, 0.93F, angle);
                        } else {
                            gem(pose, out, LIGHT, glow, 8 + Mth.cos(angle) * radius, 7.36F + Mth.sin(angle) * radius,
                                2.07F, 0.52F, angle);
                        }
                    }
                }
            }
            case "occluded_summons_statue" -> {
                if (state.active) {
                    pose.pushPose();
                    if (monument) {
                        pose.translate(0.5F, 9.26F / 16, 0.68F / 16);
                        pose.scale(1.43F, 1.43F, 1.43F);
                    } else {
                        pose.translate(0.5F, 7.03F / 16, 1.79F / 16);
                    }
                    pose.rotate(Axis.ZP.rotation(-2 * t));
                    for (int i = 0; i < 8; i++) {
                        pose.rotate(Axis.ZP.rotationDegrees(45));
                        box(pose, out, AMETHYST, glow, 0, 2.28F, 0, 1.11F, 0.25F, 0.41F);
                        if (i % 2 == 0) box(pose, out, SILVER, glow, 0, 2.6F, 0, 0.28F, 0.66F, 0.34F);
                    }
                    pose.popPose();
                }
            }
            case "dreamcatcher" -> {
                pose.pushPose();
                pose.translate(0.5F, 4.62F / 16, state.wallWeave ? 15.0F / 16 : 0.5F);
                pose.rotate(Axis.ZP.rotation(0.27F * Mth.sin(4 * t) + 0.06F * Mth.sin(7 * t)));
                pose.rotate(Axis.XP.rotation(0.11F * wave));
                box(pose, out, GOLD, state.lightCoords, 0, -0.74F, 0, 0.22F, 1.72F, 0.22F);
                gem(pose, out, LIGHT, glow, 0, -2.19F, 0, 1.06F, 2 * t);
                box(pose, out, GOLD, state.lightCoords, 0, -3.22F, 0, 0.43F, 0.51F, 0.43F);
                pose.popPose();
            }
            case "trent" -> gem(pose, out, JADE, glow, 8, 6.4F + 0.28F * wave, 4.8F, 1.2F, 2 * t);
            case "wolfaltar" -> {
                for (int i = 0; i < 4; i++) {
                    final float a = 5 * t + i * Mth.HALF_PI;
                    gem(pose, out, LIGHT, glow, i % 2 == 0 ? 3.2F : 12.8F,
                        10.12F + 0.37F * Mth.sin(a), i < 2 ? 3.2F : 12.8F, 0.77F, a);
                }
            }
            case "bloodcrucible" -> {
                // Bubbles grow at the liquid surface, break free and vanish at the end of their arc.
                for (int i = 0; i < 5; i++) {
                    final float age = (t * 6 / Mth.TWO_PI + i * 0.2F) % 1;
                    final float r = 0.78F * Mth.sin(age * Mth.PI);
                    if (r < 0.025F) continue;
                    final float a = i * 2.4F + t;
                    box(pose, out, BLOOD, glow, 8 + Mth.cos(a) * 2.55F, 10.65F + age * age * 2.9F,
                        8 + Mth.sin(a) * 2.55F, r, r, r);
                }
            }
        }
        pose.popPose();
    }

    private void gem(final PoseStack pose, final SubmitNodeCollector out, final Identifier texture, final int light,
        final float x, final float y, final float z, final float size, final float angle) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        pose.rotate(Axis.YP.rotation(angle));
        pose.scale(0.84F, 1.1F, 0.84F);
        pose.rotate(Axis.XP.rotationDegrees(35.26439F));
        pose.rotate(Axis.ZP.rotationDegrees(45));
        box(pose, out, texture, light, 0, 0, 0, size, size, size);
        pose.popPose();
    }

    private void box(final PoseStack pose, final SubmitNodeCollector out, final Identifier texture, final int light,
        final float x, final float y, final float z, final float width, final float height, final float depth) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        pose.scale(width / 2, height / 2, depth / 2);
        out.submitModelPart(cube, pose, RenderTypes.entitySolid(texture), light, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }

    @Override
    public int getViewDistance() {
        return 28;
    }
}
