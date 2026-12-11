package elm.alert.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

import elm.alert.domain.AlertEventStatus;
import elm.alert.domain.AlertSeverity;
import elm.alert.entity.AlertEvent;
import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertFinding;
import elm.alert.mapper.AlertEventMapper;
import elm.common.exception.NotFoundException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 告警事件的落库与处理：记录时把规则当时的口径快照下来，之后规则怎么改都不影响历史。
 */
@Service
@RequiredArgsConstructor
public class AlertEventService {
    private static final String DEFAULT_CHANNELS = "LOG";
    private static final int LATEST_LIMIT = 5;

    private final AlertEventMapper mapper;

    /**
     * 概览卡片用的统计。
     *
     * @param acknowledged 已确认数，等于总数减去未确认数
     * @param latest 最近产生的几条事件
     */
    public record AlertOverview(
            long total, long open, long acknowledged, List<AlertEvent> latest) {}

    public AlertEvent record(AlertFinding finding) {
        return persist(build(finding));
    }

    /** 按规则当前口径构造事件，尚未落库—— 观察者先落库，再交给通知环节。 */
    public AlertEvent build(AlertFinding finding) {
        AlertRule rule = finding.rule();
        AlertEvent event = new AlertEvent();
        event.setRuleId(rule.getId());
        event.setRuleName(rule.getName());
        event.setMetric(rule.getMetric());
        event.setEndpoint(finding.endpoint());
        event.setSeverity(AlertSeverity.parse(rule.getSeverity()).name());
        event.setObservedValue(finding.observedValue());
        event.setThreshold(rule.getThreshold());
        event.setMessage(finding.message());
        event.setChannels(
                rule.getChannels() == null || rule.getChannels().isBlank()
                        ? DEFAULT_CHANNELS
                        : rule.getChannels());
        event.setNotified(false);
        event.setStatus(AlertEventStatus.OPEN.name());
        return event;
    }

    public AlertEvent persist(AlertEvent event) {
        mapper.insert(event);
        return event;
    }

    public void ack(long id) {
        AlertEvent event = require(id);
        event.setStatus(AlertEventStatus.ACKED.name());
        mapper.updateById(event);
    }

    public void markNotified(long id) {
        AlertEvent event = require(id);
        event.setNotified(true);
        mapper.updateById(event);
    }

    public AlertOverview overview() {
        long total = count(null);
        long open = count(new QueryWrapper<AlertEvent>().eq("status", AlertEventStatus.OPEN.name()));
        List<AlertEvent> latest =
                mapper.selectList(
                        new QueryWrapper<AlertEvent>()
                                .orderByDesc("created_at", "id")
                                .last("LIMIT " + LATEST_LIMIT));
        return new AlertOverview(total, open, total - open, latest);
    }

    private long count(Wrapper<AlertEvent> wrapper) {
        Integer count = mapper.selectCount(wrapper);
        return count == null ? 0 : count;
    }

    private AlertEvent require(long id) {
        AlertEvent event = mapper.selectById(id);
        if (event == null) {
            throw new NotFoundException("告警事件不存在");
        }
        return event;
    }
}
