package com.yision.fluidlogistics.datacomponent;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.yision.fluidlogistics.infrastructure.config.Config;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import net.neoforged.neoforge.fluids.FluidStack;

public record PackageFluidContents(List<FluidTankContent> tanks) {
	public static final int MAX_FLUIDS = 10;

	public PackageFluidContents {
		int remaining = Config.getFluidPerPackage();
		List<FluidTankContent> contents = new ArrayList<>(tanks.size());
		for (FluidTankContent tank : tanks) {
			if (tank.isEmpty())
				throw new IllegalArgumentException("package fluid slots must not be empty");
			if (remaining == 0)
				continue;
			int amount = Math.min(remaining, tank.getAmount());
			contents.add(amount == tank.getAmount() ? tank : new FluidTankContent(tank.fluid().copyWithAmount(amount)));
			remaining -= amount;
		}
		tanks = List.copyOf(contents);
	}

	public static final Codec<PackageFluidContents> CODEC = FluidTankContent.CODEC.listOf()
		.xmap(PackageFluidContents::new, PackageFluidContents::tanks);

	public static final StreamCodec<RegistryFriendlyByteBuf, PackageFluidContents> STREAM_CODEC
		= FluidTankContent.STREAM_CODEC.apply(ByteBufCodecs.list())
			.map(PackageFluidContents::new, PackageFluidContents::tanks);

	public static PackageFluidContents single(FluidStack fluid) {
		return new PackageFluidContents(List.of(new FluidTankContent(fluid)));
	}

	public boolean isEmpty() {
		return tanks.isEmpty();
	}
}
