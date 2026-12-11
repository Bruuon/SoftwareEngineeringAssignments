package elm.point.domain;

import java.util.List;

/** 一次积分消费的结果。 */
public final class PointSpend {

    private final String bizNo;
    private final List<PointAllocation> allocations;

    public PointSpend(String bizNo, List<PointAllocation> allocations) {
        this.bizNo = bizNo;
        this.allocations = allocations;
    }

    public String bizNo() {
        return bizNo;
    }

    public List<PointAllocation> allocations() {
        return allocations;
    }

    /** 本次消费的总积分。 */
    public int points() {
        return allocations.stream().mapToInt(PointAllocation::points).sum();
    }
}
