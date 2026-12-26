package com.yision.fluidlogistics.content.logistics.copperFrogport;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.infrastructure.config.AllConfigs;
import com.yision.fluidlogistics.registry.AllBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class CopperFrogportPlacementPreview {
	private CopperFrogportPlacementPreview() {
	}

	@Nullable
	public static Direction attachedDirection(BlockPos pos) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level != null) {
			var state = minecraft.level.getBlockState(pos);
			if (AllBlocks.COPPER_FROGPORT.has(state)) {
				return CopperFrogportBlock.getAttachedDirection(state);
			}
		}
		return holdingCopperFrogport(minecraft) ? getPreviewAttachedDirection(minecraft) : null;
	}

	private static boolean holdingCopperFrogport(Minecraft minecraft) {
		return minecraft.player != null && AllBlocks.COPPER_FROGPORT.isIn(minecraft.player.getMainHandItem());
	}

	public static Vec3 connectionSource(Vec3 original) {
		if (Minecraft.getInstance().level == null) {
			return original;
		}
		BlockPos pos = BlockPos.containing(original);
		Direction direction = attachedDirection(pos);
		return direction == null ? original : CopperFrogportBlock.getConnectionSource(pos, direction);
	}

	public static AABB placementBounds(AABB original) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!holdingCopperFrogport(minecraft)) {
			return original;
		}
		BlockPos pos = BlockPos.containing(original.minX, original.minY, original.minZ);
		return getPlacementPreviewBounds(pos, getPreviewAttachedDirection(minecraft));
	}

	@Nullable
	public static String validateDiff(Vec3 target, BlockPos placedPos, Direction attachedDirection) {
		if (!CopperFrogportRules.isChainPositionValid(attachedDirection, target,
			CopperFrogportBlock.getConnectionSource(placedPos, attachedDirection))) {
			return "fluidlogistics.package_port.cannot_connect";
		}
		double distance = target.distanceTo(Vec3.atBottomCenterOf(placedPos));
		if (distance > AllConfigs.server().logistics.packagePortRange.get()) {
			return "package_port.too_far";
		}
		return null;
	}

	private static Direction getPreviewAttachedDirection(Minecraft minecraft) {
		if (minecraft.hitResult instanceof BlockHitResult blockHitResult) {
			return blockHitResult.getDirection().getOpposite();
		}
		return Direction.UP;
	}

	private static AABB getPlacementPreviewBounds(BlockPos pos, Direction attachedDirection) {
		double minX = pos.getX();
		double minY = pos.getY();
		double minZ = pos.getZ();
		double maxX = minX + 1;
		double maxY = minY + 1;
		double maxZ = minZ + 1;
		double inset = 0.125;

		return switch (attachedDirection) {
		case DOWN -> new AABB(minX + inset, minY, minZ + inset,
			maxX - inset, minY, maxZ - inset);
		case UP -> new AABB(minX + inset, maxY, minZ + inset,
			maxX - inset, maxY, maxZ - inset);
		case NORTH -> new AABB(minX + inset, minY + inset, minZ,
			maxX - inset, maxY - inset, minZ);
		case SOUTH -> new AABB(minX + inset, minY + inset, maxZ,
			maxX - inset, maxY - inset, maxZ);
		case WEST -> new AABB(minX, minY + inset, minZ + inset,
			minX, maxY - inset, maxZ - inset);
		case EAST -> new AABB(maxX, minY + inset, minZ + inset,
			maxX, maxY - inset, maxZ - inset);
		};
	}
}
