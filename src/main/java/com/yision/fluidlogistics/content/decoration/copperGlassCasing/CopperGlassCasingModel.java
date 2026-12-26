package com.yision.fluidlogistics.content.decoration.copperGlassCasing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTType;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour.CTContext;
import com.simibubi.create.foundation.model.BakedModelWrapperWithData;
import com.simibubi.create.foundation.model.BakedQuadHelper;
import com.yision.fluidlogistics.registry.AllSpriteShifts;

import net.createmod.catnip.data.Iterate;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelData.Builder;
import net.neoforged.neoforge.client.model.data.ModelProperty;

public class CopperGlassCasingModel extends BakedModelWrapperWithData {

	private static final ModelProperty<CTData> CT_PROPERTY = new ModelProperty<>();

	private final ConnectedTextureBehaviour behaviour;

	public CopperGlassCasingModel(BakedModel originalModel) {
		super(originalModel);
		this.behaviour = new CopperGlassCasingCTBehaviour(AllSpriteShifts.COPPER_GLASS_CASING);
	}

	@Override
	protected Builder gatherModelData(Builder builder, BlockAndTintGetter world, BlockPos pos, BlockState state,
		ModelData blockEntityData) {
		return builder.with(CT_PROPERTY, createCTData(world, pos, state));
	}

	private CTData createCTData(BlockAndTintGetter world, BlockPos pos, BlockState state) {
		CTData data = new CTData();
		MutableBlockPos mutablePos = new MutableBlockPos();
		for (Direction face : Iterate.directions) {
			BlockState adjacent = world.getBlockState(mutablePos.setWithOffset(pos, face));
			boolean connected = CopperGlassCasingCTBehaviour.canConnect(state, adjacent);
			data.setConnected(face, connected);
			if (connected)
				continue;
			CTType dataType = behaviour.getDataType(world, pos, state, face);
			if (dataType == null)
				continue;
			CTContext context = behaviour.buildContext(world, pos, state, face, dataType.getContextRequirement());
			data.put(face, dataType.getTextureIndex(context));
		}
		return data;
	}

	@Override
	public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData extraData,
		RenderType renderType) {
		List<BakedQuad> quads = super.getQuads(state, side, rand, extraData, renderType);
		if (!extraData.has(CT_PROPERTY))
			return quads;

		CTData data = extraData.get(CT_PROPERTY);
		List<BakedQuad> result = new ArrayList<>(quads.size());

		for (BakedQuad quad : quads) {
			boolean invertedInnerFace = side == null;
			Direction ctFace = invertedInnerFace ? quad.getDirection().getOpposite() : quad.getDirection();

			CTSpriteShiftEntry spriteShift = behaviour.getShift(state, rand, ctFace, quad.getSprite());
			TextureAtlasSprite original = spriteShift == null ? null : spriteShift.getOriginal();
			if (original == null || quad.getSprite() != original) {
				result.add(quad);
				continue;
			}

			if (invertedInnerFace && data.isConnected(ctFace))
				continue;

			int index = data.get(ctFace);
			if (index == -1) {
				result.add(quad);
				continue;
			}

			BakedQuad newQuad = BakedQuadHelper.clone(quad);
			int[] vertexData = newQuad.getVertices();

			for (int vertex = 0; vertex < 4; vertex++) {
				float u = BakedQuadHelper.getU(vertexData, vertex);
				float v = BakedQuadHelper.getV(vertexData, vertex);
				if (invertedInnerFace) {
					if (ctFace.getAxis().isHorizontal()) {
						u = original.getU0() + original.getU1() - u;
					} else {
						v = original.getV0() + original.getV1() - v;
					}
				}
				BakedQuadHelper.setU(vertexData, vertex, spriteShift.getTargetU(u, index));
				BakedQuadHelper.setV(vertexData, vertex, spriteShift.getTargetV(v, index));
			}

			result.add(newQuad);
		}

		return result;
	}

	private static final class CTData {
		private final int[] indices;
		private final boolean[] connected;

		CTData() {
			indices = new int[6];
			connected = new boolean[6];
			Arrays.fill(indices, -1);
		}

		void put(Direction face, int texture) {
			indices[face.get3DDataValue()] = texture;
		}

		int get(Direction face) {
			return indices[face.get3DDataValue()];
		}

		void setConnected(Direction face, boolean value) {
			connected[face.get3DDataValue()] = value;
		}

		boolean isConnected(Direction face) {
			return connected[face.get3DDataValue()];
		}
	}
}
