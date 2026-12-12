package elm.point.domain;

import java.time.LocalDateTime;

/** 一笔消费在某个批次上的分摊，expiresAt 保留批次原过期时间。 */
public record PointAllocation(Long lotId, int points, LocalDateTime expiresAt) {}
