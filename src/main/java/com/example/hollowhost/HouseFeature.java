package com.example.hollowhost;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public class HouseFeature extends Feature<NoneFeatureConfiguration> {
    public HouseFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        // The house (15x11 + yard) is pinned to the chunk so it never writes outside the generating region.
        ChunkPos cp = new ChunkPos(ctx.origin());
        return HouseBuilder.build(ctx.level(), cp.getMinBlockX(), cp.getMinBlockZ(), Heightmap.Types.WORLD_SURFACE_WG, false);
    }
}
