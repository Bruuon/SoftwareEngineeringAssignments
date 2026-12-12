package elm.point.service;

import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.point.dto.PointRuleRequest;
import elm.point.mapper.PointRuleMapper;
import elm.point.mapper.PointRuleRow;
import elm.point.vo.PointRuleVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PointRuleAdminService {

    private static final Set<String> CHANNELS = Set.of("ORDER", "COMMENT", "ACTIVITY", "BIRTHDAY");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");
    private static final BigDecimal MAX_EARN_RATIO = new BigDecimal("999999.9999");
    // 抵扣规则不使用积分有效期，兼容现有规则表的非空字段。
    private static final int DEDUCTION_VALID_DAYS = 365;

    private final PointRuleMapper rules;

    public List<PointRuleVO> list() {
        requireAdmin();
        return rules.listRules().stream().map(PointRuleAdminService::toVO).toList();
    }

    @Transactional
    public PointRuleVO save(Long id, PointRuleRequest request) {
        requireAdmin();
        PointRuleRow row = normalize(request);
        if (id == null) {
            rules.insertRule(row);
        } else {
            lockExisting(id);
            row.setId(id);
            rules.updateRule(row);
        }
        return toVO(row);
    }

    @Transactional
    public void setEnabled(long id, Boolean enabled) {
        requireAdmin();
        if (enabled == null) {
            throw new ParamException("请选择规则启用状态");
        }
        lockExisting(id);
        rules.updateRuleEnabled(id, enabled);
    }

    private void lockExisting(long id) {
        if (rules.lockRuleId(id) == null) {
            throw new NotFoundException("积分规则不存在");
        }
    }

    private static PointRuleRow normalize(PointRuleRequest request) {
        if (request.name() == null || request.name().isBlank() || request.name().strip().length() > 50) {
            throw new ParamException("规则名称必须为 1 至 50 个字符");
        }
        if (request.channel() == null || !CHANNELS.contains(request.channel())) {
            throw new ParamException("未知积分规则渠道");
        }
        if (request.effectiveFrom() != null && request.effectiveTo() != null
                && request.effectiveTo().isBefore(request.effectiveFrom())) {
            throw new ParamException("规则结束日期不能早于开始日期");
        }
        if (request.enabled() == null) {
            throw new ParamException("请选择规则启用状态");
        }

        PointRuleRow row = new PointRuleRow();
        row.setName(request.name().strip());
        row.setRuleType(request.ruleType());
        row.setChannel(request.channel());
        row.setEffectiveFrom(request.effectiveFrom());
        row.setEffectiveTo(request.effectiveTo());
        row.setEnabled(request.enabled());
        row.setMinOrderAmount(request.minOrderAmount() == null ? BigDecimal.ZERO : request.minOrderAmount());
        requireDecimal(row.getMinOrderAmount(), MAX_AMOUNT, 2, true, "订单最低金额无效");

        if ("EARN".equals(request.ruleType())) {
            applyEarn(request, row);
        } else if ("DEDUCT".equals(request.ruleType())) {
            applyDeduction(request, row);
        } else {
            throw new ParamException("未知积分规则类型");
        }
        return row;
    }

    private static void applyEarn(PointRuleRequest request, PointRuleRow row) {
        row.setValidDays(requirePositive(request.validDays(), "积分有效期必须大于零"));
        row.setEarnType(request.earnType());
        if ("FIXED".equals(request.earnType())) {
            row.setFixedPoints(requirePositive(request.fixedPoints(), "固定奖励积分必须大于零"));
        } else if ("RATIO".equals(request.earnType()) && "ORDER".equals(request.channel())) {
            requireDecimal(request.ratio(), MAX_EARN_RATIO, 4, false, "获取比例必须为正数且最多四位小数");
            row.setRatio(request.ratio());
        } else {
            throw new ParamException("非订单渠道仅支持固定积分，订单支持固定积分和按金额比例");
        }
        if (!"ORDER".equals(request.channel()) && row.getMinOrderAmount().signum() != 0) {
            throw new ParamException("非订单渠道不能设置订单最低金额");
        }
    }

    private static void applyDeduction(PointRuleRequest request, PointRuleRow row) {
        if (!"ORDER".equals(request.channel())) {
            throw new ParamException("仅订单渠道支持金额抵扣");
        }
        row.setPointsPerYuan(requirePositive(request.pointsPerYuan(), "每元兑换积分必须大于零"));
        requireDecimal(request.maxDeductRatio(), BigDecimal.ONE, 4, true, "最大抵扣比例必须在 0 至 1 之间且最多四位小数");
        row.setMaxDeductRatio(request.maxDeductRatio());
        row.setValidDays(DEDUCTION_VALID_DAYS);
    }

    private static int requirePositive(Integer value, String message) {
        if (value == null || value <= 0) {
            throw new ParamException(message);
        }
        return value;
    }

    private static void requireDecimal(
            BigDecimal value, BigDecimal max, int scale, boolean allowsZero, String message) {
        if (value == null || value.signum() < (allowsZero ? 0 : 1)
                || value.compareTo(max) > 0 || value.stripTrailingZeros().scale() > scale) {
            throw new ParamException(message);
        }
    }

    private static void requireAdmin() {
        UserContext.requireRole(UserRole.ADMIN, "仅管理员可维护积分规则");
    }

    private static PointRuleVO toVO(PointRuleRow row) {
        return new PointRuleVO(row.getId(), row.getName(), row.getRuleType(), row.getChannel(),
                row.getEarnType(), row.getRatio(), row.getFixedPoints(), row.getValidDays(),
                row.getMinOrderAmount(), row.getPointsPerYuan(), row.getMaxDeductRatio(),
                row.getEffectiveFrom(), row.getEffectiveTo(), row.isEnabled());
    }
}
