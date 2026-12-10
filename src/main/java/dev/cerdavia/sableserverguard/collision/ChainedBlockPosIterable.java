package dev.cerdavia.sableserverguard.collision;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.cerdavia.sableserverguard.collision.CollisionBoundsGuard.IntBox;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import net.minecraft.core.BlockPos;

/**
 * Lazily chains {@code BlockPos.betweenClosed} iterators across a small list of exact loaded
 * {@code PlotChunkHolder} intersection boxes, guaranteeing zero unloaded chunk lookups and zero
 * intermediate {@code BlockPos} list allocation.
 */
public final class ChainedBlockPosIterable implements Iterable<BlockPos> {
    private final List<IntBox> boxes;
    private final Operation<Iterable<BlockPos>> original;

    public ChainedBlockPosIterable(final List<IntBox> boxes, final Operation<Iterable<BlockPos>> original) {
        this.boxes = boxes;
        this.original = original;
    }

    @Override
    public Iterator<BlockPos> iterator() {
        return new ChainedIterator(boxes, original);
    }

    private static final class ChainedIterator implements Iterator<BlockPos> {
        private final List<IntBox> boxes;
        private final Operation<Iterable<BlockPos>> original;
        private int boxIndex;
        private Iterator<BlockPos> current;

        ChainedIterator(final List<IntBox> boxes, final Operation<Iterable<BlockPos>> original) {
            this.boxes = boxes;
            this.original = original;
            advance();
        }

        private void advance() {
            while ((current == null || !current.hasNext()) && boxIndex < boxes.size()) {
                final IntBox box = boxes.get(boxIndex++);
                current = original.call(
                        new BlockPos(box.minX(), box.minY(), box.minZ()),
                        new BlockPos(box.maxX(), box.maxY(), box.maxZ())
                ).iterator();
            }
        }

        @Override
        public boolean hasNext() {
            advance();
            return current != null && current.hasNext();
        }

        @Override
        public BlockPos next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            return current.next();
        }
    }
}
