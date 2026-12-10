package elm.alert.service;

import elm.alert.domain.AlertSeverity;
import elm.alert.entity.AlertRule;
import elm.alert.evaluate.AlertEvaluatorFactory;
import elm.alert.mapper.AlertRuleMapper;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 告警规则治理：管理端新增、修改、启停与删除。
 *
 * <p>规则里的指标与级别都存枚举名，写库前统一成大写；可选字段在这里补默认值，
 * 让 DB 中不出现 null 语义——评估器可以少做一层判空。
 */
@Service
@RequiredArgsConstructor
public class AlertRuleService {
    private static final String DEFAULT_PATTERN = "/**";
    private static final String DEFAULT_CHANNELS = "LOG";
    private static final int DEFAULT_SILENCE_SECONDS = 300;
    private static final int MIN_WINDOW_SECONDS = 10;
    private static final int MAX_WINDOW_SECONDS = 3600;

    private final AlertRuleMapper mapper;
    private final AlertEvaluatorFactory evaluators;

    public List<AlertRule> list() {
        return mapper.selectList(null);
    }

    /** 调度器每轮只关心启用的规则，排序让同一批数据的评估顺序稳定。 */
    public List<AlertRule> enabledRules() {
        return list().stream()
                .filter(rule -> Boolean.TRUE.equals(rule.getEnabled()))
                .sorted(Comparator.comparing(AlertRule::getId))
                .toList();
    }

    public AlertRule save(Long id, AlertRule rule) {
        if (rule == null) {
            throw new ParamException("请填写告警规则");
        }
        normalize(rule);
        rule.setId(id);
        if (id == null) {
            mapper.insert(rule);
        } else {
            require(id);
            mapper.updateById(rule);
        }
        return rule;
    }

    public void status(long id, boolean enabled) {
        AlertRule rule = require(id);
        rule.setEnabled(enabled);
        mapper.updateById(rule);
    }

    public void remove(long id) {
        require(id);
        mapper.deleteById(id);
    }

    private void normalize(AlertRule rule) {
        if (rule.getName() == null || rule.getName().isBlank()) {
            throw new ParamException("请填写规则名称");
        }
        rule.setName(rule.getName().trim());

        rule.setMetric(evaluators.of(rule.getMetric()).metric());

        String pattern = rule.getEndpointPattern();
        rule.setEndpointPattern(
                pattern == null || pattern.isBlank() ? DEFAULT_PATTERN : pattern.trim());

        if (rule.getThreshold() == null || rule.getThreshold() < 0) {
            throw new ParamException("告警阈值不能为负");
        }
        Integer window = rule.getWindowSeconds();
        if (window == null || window < MIN_WINDOW_SECONDS || window > MAX_WINDOW_SECONDS) {
            throw new ParamException(
                    "评估窗口必须在 " + MIN_WINDOW_SECONDS + " 到 " + MAX_WINDOW_SECONDS + " 秒之间");
        }
        if (rule.getSilenceSeconds() == null) {
            rule.setSilenceSeconds(DEFAULT_SILENCE_SECONDS);
        }
        if (rule.getSilenceSeconds() < 0) {
            throw new ParamException("静默时长不能为负");
        }
        rule.setSeverity(AlertSeverity.parse(rule.getSeverity()).name());
        rule.setChannels(channels(rule.getChannels()));
        if (rule.getEnabled() == null) {
            rule.setEnabled(true);
        }
    }

    /** 渠道串统一去空格、转大写，既方便注册表查表，也避免 "log, webhook" 这类写法漏配。 */
    private static String channels(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_CHANNELS;
        }
        List<String> names =
                List.of(raw.split(",")).stream()
                        .map(name -> name.trim().toUpperCase(Locale.ROOT))
                        .filter(name -> !name.isEmpty())
                        .distinct()
                        .toList();
        return names.isEmpty() ? DEFAULT_CHANNELS : String.join(",", names);
    }

    private AlertRule require(long id) {
        AlertRule rule = mapper.selectById(id);
        if (rule == null) {
            throw new NotFoundException("告警规则不存在");
        }
        return rule;
    }
}
