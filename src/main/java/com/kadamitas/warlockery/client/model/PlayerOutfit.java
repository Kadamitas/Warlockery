package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelType;

public final class PlayerOutfit {
    private PlayerOutfit() {
    }

    public static PlayerModel select(
        final AvatarRenderState state, final EquipmentSlot slot, final PlayerModel original,
        final PoseStack poses, final SubmitNodeCollector collector
    ) {
        final var stack = slot == EquipmentSlot.HEAD ? state.headEquipment : state.chestEquipment;
        final var gear = stack.get(DataComponents.EQUIPPABLE);
        if (gear == null || gear.slot() != slot || gear.assetId().isEmpty()) {
            return original;
        }
        final var asset = gear.assetId().orElseThrow().identifier();
        if (!Warlockery.MOD_ID.equals(asset.getNamespace())) {
            return original;
        }
        final Shape shape = switch (slot) {
            case HEAD -> switch (asset.getPath()) {
                case "death" -> Shape.DEATH_HOOD;
                case "koshays_hat" -> Shape.KOSHAY;
                case "circle_mage" -> Shape.MAGE;
                case "werewolf_hunter", "werewolf_hunter_silvered", "werewolf_hunter_dawn" -> Shape.RANGER;
                case "vampire_court" -> Shape.TOP_HAT;
                default -> null;
            };
            case CHEST -> switch (asset.getPath()) {
                case "circle_mage", "necromancer_robes", "death" -> Shape.ROBE;
                case "vampire_court", "vampire_court_feminine", "vampire_chain", "vampire_chain_feminine" -> Shape.COURT;
                default -> null;
            };
            default -> null;
        };
        if (shape == null) {
            return original;
        }
        if (shape == Shape.DEATH_HOOD) {
            // Queue only the eyes above the normal armor, trim and enchantment passes.
            collector.order(4).submitModel(DeathEyes.MODEL, state, poses, RenderTypes.eyes(DeathEyes.TEXTURE),
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
        return state.skin.model() == PlayerModelType.SLIM ? shape.slim : shape.wide;
    }

    private enum Shape {
        DEATH_HOOD(EquipmentSlot.HEAD, PlayerOutfit::deathHood),
        KOSHAY(EquipmentSlot.HEAD, PlayerOutfit::koshay),
        MAGE(EquipmentSlot.HEAD, PlayerOutfit::mage),
        RANGER(EquipmentSlot.HEAD, PlayerOutfit::ranger),
        TOP_HAT(EquipmentSlot.HEAD, PlayerOutfit::topHat),
        ROBE(EquipmentSlot.CHEST, body -> tails(body, false)),
        COURT(EquipmentSlot.CHEST, PlayerOutfit::court);

        private final PlayerModel wide;
        private final PlayerModel slim;

        Shape(final EquipmentSlot slot, final Consumer<PartDefinition> shape) {
            final var mesh = PlayerModel.createArmorMeshSet(new CubeDeformation(0.5F), new CubeDeformation(1.0F)).get(slot);
            // Attach to the posed body parts so the skin's hat and jacket toggles leave equipment alone.
            final boolean chest = slot == EquipmentSlot.CHEST;
            shape.accept(mesh.getRoot().getChild(chest ? "body" : "head"));
            final var layer = LayerDefinition.create(mesh, 64, 32);
            wide = chest ? new CoatModel(layer.bakeRoot(), false) : new PlayerModel(layer.bakeRoot(), false);
            slim = chest ? new CoatModel(layer.bakeRoot(), true) : new PlayerModel(layer.bakeRoot(), true);
        }
    }

    private static final class CoatModel extends PlayerModel {
        private final ModelPart rightTail;
        private final ModelPart leftTail;

        CoatModel(final ModelPart root, final boolean slim) {
            super(root, slim);
            rightTail = body.getChild("right_tail");
            leftTail = body.getChild("left_tail");
        }

        @Override
        public void setupAnim(final AvatarRenderState state) {
            super.setupAnim(state);
            // Each panel follows its own leg on the backswing. Keep it close under an equipped cape.
            final float rest = state.showCape && state.skin.cape() != null ? 0.06F : 0.17F;
            rightTail.xRot = Math.max(rest, rightLeg.xRot + 0.07F) - body.xRot;
            leftTail.xRot = Math.max(rest, leftLeg.xRot + 0.07F) - body.xRot;
        }
    }

    private static void tails(final PartDefinition body, final boolean court) {
        for (final int side : new int[] {-1, 1}) {
            // Plain cloth at the rear seam avoids stretching the back emblems across the hem.
            final var panel = CubeListBuilder.create().mirror(side > 0);
            if (court) {
                panel.texOffs(32, 22).addBox(-1.5F, 1.5F, -0.5F, 3, 4, 1, new CubeDeformation(0.9F, 2.3F, -0.08F))
                    .texOffs(33, 23).addBox(-1, 7.65F, -0.5F, 2, 2, 1, new CubeDeformation(0.55F, 0, -0.11F));
            } else {
                panel.texOffs(27, 20).addBox(-1, 0.9F, -0.5F, 2, 6, 1, new CubeDeformation(1.4F, 1.7F, -0.08F))
                    .texOffs(27, 26).addBox(-1, 8.5F, -0.5F, 2, 1, 1, new CubeDeformation(1.43F, 0, -0.05F));
            }
            body.addOrReplaceChild(side < 0 ? "right_tail" : "left_tail", panel,
                PartPose.offsetAndRotation(side * 2.45F, 11.0F, 3.18F, 0, 0, -side * (court ? 0.14F : 0.09F)));
        }
    }

    private static void court(final PartDefinition body) {
        tails(body, true);
        body.addOrReplaceChild("collar", CubeListBuilder.create().texOffs(32, 20)
            .addBox(-1.5F, -3, -0.5F, 3, 4, 1, new CubeDeformation(2.5F, 0, 0)),
            PartPose.offsetAndRotation(0, -0.3F, 3.55F, -0.48F, 0, 0));
        for (final int side : new int[] {-1, 1}) {
            body.addOrReplaceChild(side < 0 ? "right_collar" : "left_collar", CubeListBuilder.create().mirror(side > 0)
                .texOffs(32, 21).addBox(-1.5F, -4, -0.5F, 3, 5, 1, new CubeDeformation(0.55F, 0, 0))
                .texOffs(32, 20).addBox(-1.5F, -4.25F, -0.5F, 3, 1, 1, new CubeDeformation(0.6F, -0.18F, 0.06F)),
                PartPose.offsetAndRotation(side * 4.25F, -0.55F, 2.8F, -0.28F, side * 0.85F, side * 0.5F));
        }
    }

    private static void deathHood(final PartDefinition head) {
        // Keep the folded hem close to the cloth, independent of the skin's hat toggle.
        head.clearChild("hat");
        head.addOrReplaceChild("hem", CubeListBuilder.create().texOffs(32, 0)
            .addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(1.05F, 1.06F, 1.12F)), PartPose.ZERO);

        // The hood sits at 5 pixels from center, the player's outer skin at 4.5.
        // Line the face and underside with the darkest fold at (10, 10).
        head.addOrReplaceChild("lining", CubeListBuilder.create()
            .texOffs(9, 9).addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1, Set.of(Direction.NORTH))
            .texOffs(8, 10).addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1, Set.of(Direction.UP)),
            new PartPose(0, -4, 0, 0, 0, 0, 9.6F, 9.6F, 9.6F));
    }

    private static final class DeathEyes {
        private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Warlockery.MOD_ID, "textures/entity/equipment/humanoid/death.png"
        );
        private static final PlayerModel MODEL = eyes();

        private static PlayerModel eyes() {
            // Reuse the two cyan texels of Death's clasp. Only these quads emit light.
            final var mesh = PlayerModel.createArmorMeshSet(CubeDeformation.NONE, CubeDeformation.NONE).get(EquipmentSlot.HEAD);
            final var head = mesh.getRoot().clearChild("head");
            head.clearChild("hat");
            head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(23, 23).addBox(-2.5F, -4, -4.97F, 1, 1, 0, Set.of(Direction.NORTH))
                .texOffs(24, 23).addBox(1.5F, -4, -4.97F, 1, 1, 0, Set.of(Direction.NORTH)), PartPose.ZERO);
            return new PlayerModel(LayerDefinition.create(mesh, 64, 32).bakeRoot(), false);
        }
    }

    private static void mage(final PartDefinition head) {
        section(head, "brim", 0, -6.05F, 14, 1, 0.055F);
        section(head, "crown", 0, -10.05F, 8.7F, 3.3F, 0.08F);
        section(head, "cone", 0.6F, -12.45F, 6.4F, 3.2F, 0.27F);
        section(head, "bend", 1.7F, -14.62F, 4.1F, 2.85F, 0.7F);
        section(head, "curl", 3.58F, -15.82F, 2.16F, 2.92F, 1.35F);
        section(head, "tip", 5.3F, -15.65F, 1.22F, 2.1F, 1.96F);
    }

    private static void ranger(final PartDefinition head) {
        section(head, "brim", 0, -6.05F, 12.5F, 1, 0.02F);
        section(head, "crown", 0, -9.56F, 8.9F, 1.9F, 0.02F);
    }

    private static void topHat(final PartDefinition head) {
        section(head, "brim", 0, -4.85F, 12.5F, 0.85F, 0);
        section(head, "crown", 0, -10.92F, 9.7F, 4.65F, 0);
        section(head, "rim", 0, -13.28F, 10.15F, 0.7F, 0);
    }

    private static void koshay(final PartDefinition head) {
        // This hat has its own UV islands below the vanilla helmet. The brim turns up at both ears.
        final var brim = head.addOrReplaceChild("brim", CubeListBuilder.create().texOffs(0, 16)
            .addBox(-5, -0.5F, -6, 10, 1, 12, new CubeDeformation(0.5F, 0.1F, 0.7F)),
            PartPose.offsetAndRotation(0, -6.1F, 0, 0.055F, 0, 0));
        for (final int side : new int[] {-1, 1}) {
            final String prefix = side < 0 ? "right_" : "left_";
            brim.addOrReplaceChild(prefix + "edge", CubeListBuilder.create().texOffs(12, 16)
                .addBox(-1, -0.5F, -4, 2, 1, 8, new CubeDeformation(0.7F, 0.1F, 1.2F)),
                PartPose.offsetAndRotation(side * 6.55F, -0.35F, 0, 0, 0, -side * 0.3F));
            head.addOrReplaceChild(prefix + "point", CubeListBuilder.create().texOffs(4, 24)
                .addBox(-0.5F, -2, -0.5F, 1, 2, 1)
                .addBox(-0.5F, -3.25F, -0.5F, 1, 2, 1, new CubeDeformation(-0.23F)),
                PartPose.offsetAndRotation(side * 4.1F, -8.65F, -4.7F, -0.14F, 0, side * 0.26F));
        }
        head.addOrReplaceChild("garnet", CubeListBuilder.create()
            .texOffs(6, 29).addBox(-1, -1, -0.5F, 2, 2, 1, new CubeDeformation(0.36F, 0.36F, 0))
            .texOffs(0, 29).addBox(-1, -1, -0.85F, 2, 2, 1),
            PartPose.offsetAndRotation(0, -8.45F, -5.05F, 0, 0, 0.7853982F));
        final var crown = head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(32, 16)
            .addBox(-3.5F, -4, -3.5F, 7, 4, 7, new CubeDeformation(0.25F)),
            PartPose.offsetAndRotation(0, -8.7F, 0, -0.12F, 0, 0));
        final var fold = crown.addOrReplaceChild("fold", CubeListBuilder.create().texOffs(0, 16)
            .addBox(-1.5F, -4, -1.5F, 3, 5, 3, new CubeDeformation(0.85F, 0, 0.85F)),
            PartPose.offsetAndRotation(0, -3.65F, 0.3F, -0.26F, 0, -0.08F));
        fold.addOrReplaceChild("tip", CubeListBuilder.create()
            .texOffs(44, 27).addBox(-1, -3, -1, 2, 3, 2, new CubeDeformation(0.43F))
            .texOffs(0, 24).addBox(-0.5F, -5, -0.5F, 1, 2, 1, new CubeDeformation(0.32F, 0, 0.32F)),
            PartPose.offsetAndRotation(0, -3.6F, 0, -0.58F, 0, 0.12F));
    }

    private static void section(
        final PartDefinition head, final String name, final float x, final float y,
        final float width, final float height, final float tilt
    ) {
        // Both horizontal faces sample the solid crown at (8,0). The four sides use the band at (0,8).
        final var box = CubeListBuilder.create().texOffs(0, 0)
            .addBox(-4, -0.5F, -4, 8, 1, 8, EnumSet.complementOf(EnumSet.of(Direction.UP)))
            .texOffs(-8, 0).addBox(-4, -0.5F, -4, 8, 1, 8, Set.of(Direction.UP));
        head.addOrReplaceChild(name, box, new PartPose(x, y, 0, 0, 0, tilt, width / 8, height, width / 8));
    }
}
