package elm.alert.controller;

import elm.alert.engine.AlertEngine;
import elm.alert.entity.AlertEvent;
import elm.alert.entity.AlertRule;
import elm.alert.service.AlertEventQuery;
import elm.alert.service.AlertEventService;
import elm.alert.service.AlertRuleService;
import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/api-alerts")
@RequiredArgsConstructor
public class AdminAlertController {
    private final AlertRuleService rules;
    private final AlertEventQuery query;
    private final AlertEventService events;
    private final AlertEngine engine;

    public record Status(boolean enabled) {}

    private void admin() {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可操作接口告警");
    }

    @GetMapping("/rules")
    public Result<List<AlertRule>> rules() {
        admin();
        return Result.success(rules.list());
    }

    @PostMapping("/rules")
    public Result<AlertRule> create(@RequestBody AlertRule rule) {
        admin();
        return Result.success(rules.save(null, rule));
    }

    @PutMapping("/rules/{id}")
    public Result<AlertRule> edit(@PathVariable long id, @RequestBody AlertRule rule) {
        admin();
        return Result.success(rules.save(id, rule));
    }

    @PatchMapping("/rules/{id}/status")
    public Result<Void> status(@PathVariable long id, @RequestBody Status status) {
        admin();
        rules.status(id, status.enabled());
        return Result.success(null);
    }

    @DeleteMapping("/rules/{id}")
    public Result<Void> remove(@PathVariable long id) {
        admin();
        rules.remove(id);
        return Result.success(null);
    }

    @GetMapping("/events")
    public Result<PageResult<AlertEvent>> events(
            PageQuery page,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) Long ruleId) {
        admin();
        return Result.success(query.page(page, severity, ruleId));
    }

    @PatchMapping("/events/{id}/ack")
    public Result<Void> ack(@PathVariable long id) {
        admin();
        events.ack(id);
        return Result.success(null);
    }

    @GetMapping("/overview")
    public Result<AlertEventService.AlertOverview> overview() {
        admin();
        return Result.success(events.overview());
    }

    @PostMapping("/evaluate")
    public Result<Integer> evaluate() {
        admin();
        return Result.success(engine.evaluate());
    }
}
