package com.yision.fluidlogistics.foundation.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4fc;

import com.yision.fluidlogistics.content.logistics.fluidPackage.client.FluidPackageItemRenderer.FluidDisplayData;

import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.visual.util.InstanceRecycler;
import net.createmod.catnip.data.Iterate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;

import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

public class FluidPackageContentsVisual {
	private static final Direction[] SIDES = Arrays.copyOfRange(Iterate.directions, 1, Iterate.directions.length);
	private final VisualizationContext context;
	private final Map<SurfaceKey, SurfaceGroup> surfaces = new HashMap<>();
	private SurfaceGroup lastGroup;

	public FluidPackageContentsVisual(VisualizationContext context) {
		this.context = context;
	}

	public void update(FluidDisplayData data, Matrix4fc pose, int light) {
		if (data == null)
			return;

		var fluidStack = data.fluid();
		IClientFluidTypeExtensions clientFluid = IClientFluidTypeExtensions.of(fluidStack.getFluid());
		var atlas = Minecraft.getInstance()
			.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
		TextureAtlasSprite stillTexture = atlas.apply(clientFluid.getStillTexture(fluidStack));
		int color = clientFluid.getTintColor(fluidStack);
		int fluidLight = LightTexture.pack(
			Math.max(LightTexture.block(light), fluidStack.getFluidType().getLightLevel(fluidStack)),
			LightTexture.sky(light));

		SurfaceGroup group = lastGroup;
		if (group == null || !group.key.matches(stillTexture, data)) {
			SurfaceKey key = new SurfaceKey(stillTexture, data.minY(), data.maxY(), data.gas());
			group = surfaces.computeIfAbsent(key, this::createGroup);
			lastGroup = group;
		}
		group.used = true;
		for (int i = 0; i < group.faces.size(); i++) {
			TransformedInstance buffer = group.faces.get(i).get();
			buffer.setTransform(pose);
			buffer.colorArgb(color).light(fluidLight);
			buffer.setChanged();
		}
	}

	private SurfaceGroup createGroup(SurfaceKey key) {
		SurfaceGroup group = new SurfaceGroup(key);
		for (Direction side : SIDES) {
			Direction renderedSide = key.gas && side == Direction.UP ? Direction.DOWN : side;
			var mesh = new FluidPackageFluidMesh(key.texture, renderedSide, key.minY, key.maxY);
			var instancer = context.instancerProvider().instancer(InstanceTypes.TRANSFORMED, mesh.model());
			group.faces.add(new InstanceRecycler<>(instancer::createInstance));
		}
		return group;
	}

	public void begin() {
		surfaces.values().forEach(group -> {
			group.used = false;
			group.faces.forEach(InstanceRecycler::resetCount);
		});
	}

	public void end() {
		if (lastGroup != null && !lastGroup.used)
			lastGroup = null;
		surfaces.values().removeIf(group -> {
			if (group.used)
				group.faces.forEach(InstanceRecycler::discardExtra);
			else
				group.faces.forEach(InstanceRecycler::delete);
			return !group.used;
		});
	}

	public void delete() {
		lastGroup = null;
		surfaces.values().forEach(group -> group.faces.forEach(InstanceRecycler::delete));
		surfaces.clear();
	}

	private record SurfaceKey(TextureAtlasSprite texture, float minY, float maxY, boolean gas) {
		boolean matches(TextureAtlasSprite sprite, FluidDisplayData data) {
			return texture == sprite && minY == data.minY() && maxY == data.maxY() && gas == data.gas();
		}
	}

	private static class SurfaceGroup {
		final SurfaceKey key;
		final List<InstanceRecycler<TransformedInstance>> faces = new ArrayList<>(SIDES.length);
		boolean used;

		SurfaceGroup(SurfaceKey key) {
			this.key = key;
		}
	}
}
