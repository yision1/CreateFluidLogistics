package com.yision.fluidlogistics.content.decoration.copperGlassCasing;

import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.SimpleCTBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

public class CopperGlassCasingCTBehaviour extends SimpleCTBehaviour {

	public CopperGlassCasingCTBehaviour(CTSpriteShiftEntry shift) {
		super(shift);
	}

	@Override
	public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
		BlockPos otherPos, Direction face) {
		return canConnect(state, other) && !isBeingBlocked(state, reader, pos, otherPos, face);
	}

	public static boolean canConnect(BlockState state, BlockState other) {
		return allowsConnection(state) && allowsConnection(other);
	}

	private static boolean allowsConnection(BlockState state) {
		return state.getBlock() instanceof CopperGlassCasingBlock;
	}
}
