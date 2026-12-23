package com.titans.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.titans.entity.TitanFallingTree;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws a toppling tree as its real blocks, turned about the break. */
public class FallingTreeRenderer extends EntityRenderer<TitanFallingTree, FallingTreeRenderer.State> {
    public static class State extends EntityRenderState {
        List<TitanFallingTree.Piece> pieces = List.of();
        final Matrix4f turn = new Matrix4f();
        ClientLevel level;
        BlockPos lightAt = BlockPos.ZERO;
    }

    public FallingTreeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected boolean affectedByCulling(TitanFallingTree tree) {
        return false;
    }

    @Override
    public void extractRenderState(TitanFallingTree tree, State s, float pt) {
        super.extractRenderState(tree, s, pt);
        s.pieces = tree.pieces;
        s.level = (ClientLevel) tree.level();
        s.lightAt = tree.blockPosition().above(2);
        float lean = Mth.lerp(pt, tree.leanO, tree.lean);
        s.turn.rotation(lean, new Vector3f((float) tree.way.z, 0, (float) -tree.way.x).normalize());
    }

    @Override
    public void submit(State s, PoseStack stack, SubmitNodeCollector submits, CameraRenderState camera) {
        stack.pushPose();
        stack.mulPose(s.turn);
        for (TitanFallingTree.Piece piece : s.pieces) {
            MovingBlockRenderState block = new MovingBlockRenderState();
            block.blockState = piece.state();
            block.randomSeedPos = piece.at();
            block.blockPos = s.lightAt;
            block.biome = s.level.getBiome(s.lightAt);
            block.cardinalLighting = s.level.cardinalLighting();
            block.lightEngine = s.level.getLightEngine();
            stack.pushPose();
            stack.translate(piece.at().getX() - 0.5, piece.at().getY(), piece.at().getZ() - 0.5);
            submits.submitMovingBlock(stack, block, s.outlineColor);
            stack.popPose();
        }
        stack.popPose();
        super.submit(s, stack, submits, camera);
    }
}
