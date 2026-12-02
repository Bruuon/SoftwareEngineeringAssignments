package elm.coupon.mq;

import elm.common.event.UserRegisteredEvent;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.coupon.service.CouponGrantService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 新人红包（S1）。监听注册事件，把配置好的几个模板各发一张。
 *
 * <p>逐张发、单张失败不影响其他张：某个模板抢完了，新人也该拿到剩下的。 v1 新人判定在注册时刻天然成立（历史订单为 0），不再查订单。
 */
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(
        topic = UserRegisteredEvent.TOPIC,
        consumerGroup = "elm-coupon-new-user-pack")
@Slf4j
public class NewUserPackListener implements RocketMQListener<UserRegisteredEvent> {

    /** 新人红包包含的模板 id，逗号分隔。为空则不发 */
    @Value("${elm.coupon.new-user-pack.template-ids:}")
    private List<Long> templateIds;

    private final CouponGrantService grantService;

    @Override
    public void onMessage(UserRegisteredEvent event) {
        if (templateIds == null || templateIds.isEmpty()) {
            return;
        }
        Long userId = event.getUserId();
        for (Long templateId : templateIds) {
            // 幂等键由用户与模板唯一确定，事件重复投递也只会发一次
            String requestId = "REGISTER:" + userId + ":" + templateId;
            try {
                grantService.grantTo(userId, templateId, requestId, "REGISTER");
            } catch (BusinessException | NotFoundException e) {
                // 某张抢完或配置有误不该拖累其余几张，更不该让注册失败
                log.warn(
                        "新人红包发放失败 userId={} templateId={} reason={}",
                        userId,
                        templateId,
                        e.getMessage());
            }
        }
    }

    /** 供测试注入配置 */
    public void setTemplateIds(List<Long> templateIds) {
        this.templateIds = templateIds;
    }
}
