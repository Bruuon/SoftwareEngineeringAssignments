package elm.point.controller;

import elm.common.Result;
import elm.point.dto.PointRuleRequest;
import elm.point.service.PointRuleAdminService;
import elm.point.vo.PointRuleVO;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/point-rules")
@RequiredArgsConstructor
public class PointRuleAdminController {

    private final PointRuleAdminService rules;

    @GetMapping
    public Result<List<PointRuleVO>> list() {
        return Result.success(rules.list());
    }

    @PostMapping
    public Result<PointRuleVO> create(@RequestBody PointRuleRequest request) {
        return Result.success(rules.save(null, request));
    }

    @PutMapping("/{id}")
    public Result<PointRuleVO> edit(@PathVariable long id, @RequestBody PointRuleRequest request) {
        return Result.success(rules.save(id, request));
    }

    @PatchMapping("/{id}/status")
    public Result<Void> setEnabled(@PathVariable long id, @RequestBody Status request) {
        rules.setEnabled(id, request.enabled());
        return Result.success(null);
    }

    public record Status(Boolean enabled) {}
}
