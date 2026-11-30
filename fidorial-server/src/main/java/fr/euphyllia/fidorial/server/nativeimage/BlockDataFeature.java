package fr.euphyllia.fidorial.server.nativeimage;

import fr.euphyllia.fidorial.server.registry.data.BlockStateIds;
import fr.fidorial.registry.TypedKey;
import fr.fidorial.world.block.BlockData;
import fr.fidorial.world.block.BlockRegistry;
import fr.fidorial.world.block.BlockType;
import org.graalvm.nativeimage.hosted.Feature;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Generates the block data classes of every vanilla block while the native image is built.
 *
 * <p>A native image cannot define classes at run time, so the hidden classes {@code BlockDataFactory} generates
 * for each combination of block traits have to exist before the image is written. Registering every vanilla block
 * into a throwaway registry fills the factory's cache, which is initialized at build time (see
 * {@code native-image.properties}) and so lands in the image heap with its classes.</p>
 */
public final class BlockDataFeature implements Feature {

    @Override
    public String getDescription() {
        return "Generates the Fidorial block data classes at build time";
    }

    @Override
    public void beforeAnalysis(final BeforeAnalysisAccess access) {
        BlockStateIds.registerAll(new DiscardingRegistry());
    }

    private static final class DiscardingRegistry implements BlockRegistry {

        @Override
        public Optional<BlockType> type(final TypedKey<BlockType> key) {
            return Optional.empty();
        }

        @Override
        public @Nullable BlockData fromNetworkId(final int networkId) {
            return null;
        }

        @Override
        public void register(final BlockType type) {
        }

        @Override
        public Collection<BlockType> types() {
            return List.of();
        }
    }
}
