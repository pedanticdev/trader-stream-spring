package com.fintech.trading.gcstress.domain.model;

/**
 * Result of a single allocation iteration.
 *
 * @param objectsAllocated  Number of objects created
 * @param bytesAllocated    Total bytes allocated
 * @param objectsRetained   Number of objects retained in live set
 */
public record AllocationResult(
    long objectsAllocated,
    long bytesAllocated,
    int objectsRetained
) {
    public static final AllocationResult EMPTY = new AllocationResult(0, 0, 0);

    public AllocationResult add(AllocationResult other) {
        return new AllocationResult(
            this.objectsAllocated + other.objectsAllocated,
            this.bytesAllocated + other.bytesAllocated,
            this.objectsRetained + other.objectsRetained
        );
    }
}
