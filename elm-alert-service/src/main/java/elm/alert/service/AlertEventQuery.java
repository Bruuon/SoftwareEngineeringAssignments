package elm.alert.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import elm.alert.domain.AlertSeverity;
import elm.alert.entity.AlertEvent;
import elm.alert.mapper.AlertEventMapper;
import elm.common.PageQuery;
import elm.common.PageResult;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

/** 告警事件查询：按级别与规则筛选，默认按发生时间倒序。 */
@Service
@RequiredArgsConstructor
public class AlertEventQuery {
    private final AlertEventMapper mapper;

    public PageResult<AlertEvent> page(PageQuery query, String severity, Long ruleId) {
        query.normalize();
        QueryWrapper<AlertEvent> filter = new QueryWrapper<>();
        if (severity != null && !severity.isBlank()) {
            filter.eq("severity", AlertSeverity.parse(severity).name());
        }
        if (ruleId != null) {
            filter.eq("rule_id", ruleId);
        }
        filter.orderByDesc("created_at", "id");
        Page<AlertEvent> page =
                mapper.selectPage(
                        new Page<>(query.getPage(), query.getPageSize()), filter);
        return new PageResult<>(
                page.getRecords(), page.getTotal(), query.getPage(), query.getPageSize());
    }
}
