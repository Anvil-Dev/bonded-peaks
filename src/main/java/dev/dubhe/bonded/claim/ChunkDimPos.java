package dev.dubhe.bonded.claim;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Objects;

/** Dimension-qualified chunk coordinate. */
public record ChunkDimPos(ResourceKey<Level> dimension, ChunkPos pos) {
    public ChunkDimPos {
        Objects.requireNonNull(dimension, "dimension");
        Objects.requireNonNull(pos, "pos");
    }

    public int x() {
        return this.pos.x();
    }

    public int z() {
        return this.pos.z();
    }

    public String dimensionId() {
        return this.dimension.identifier().toString();
    }

    public static ChunkDimPos of(ResourceKey<Level> dimension, int x, int z) {
        return new ChunkDimPos(dimension, new ChunkPos(x, z));
    }
}
