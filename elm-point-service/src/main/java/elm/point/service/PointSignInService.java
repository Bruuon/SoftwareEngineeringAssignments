package elm.point.service;

import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.point.mapper.PointLedgerMapper;
import elm.point.mapper.PointRuleMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

@Service
@RequiredArgsConstructor
public class PointSignInService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final PointLedgerService ledger;
    private final PointLedgerMapper accounts;
    private final PointRuleMapper rules;
    private final Clock clock;

    public Status status() {
        long user = customer();
        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate day = now.withZoneSameInstant(BUSINESS_ZONE).toLocalDate();
        Integer points = earned(source(user, day), user);
        if (points != null) {
            return new Status(true, true, points);
        }
        return new Status(false, rules.findSignInRule(day) != null, 0);
    }

    public Status signIn() {
        long user = customer();
        ZonedDateTime now = ZonedDateTime.now(clock);
        LocalDate day = now.withZoneSameInstant(BUSINESS_ZONE).toLocalDate();
        String source = source(user, day);
        Integer previous = earned(source, user);
        if (previous != null) {
            return new Status(true, true, previous);
        }

        var rule = rules.findSignInRule(day);
        if (rule == null) {
            throw new BusinessException("当前没有可用的签到规则");
        }
        // 账本在账户行锁内按业务编号去重。返回实际已落库的积分，包含并发重试的情况。
        ledger.earn(user, "SIGN_IN", source, rule.getFixedPoints(), now.toLocalDateTime().plusDays(rule.getValidDays()));
        return new Status(true, true, earned(source, user));
    }

    private Integer earned(String source, long user) {
        return accounts.findEarnPoints("SIGN_IN:" + source, user);
    }

    private static String source(long user, LocalDate day) {
        return user + ":" + day;
    }

    private static long customer() {
        return UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可签到");
    }

    public record Status(boolean signedIn, boolean available, int points) {}
}
