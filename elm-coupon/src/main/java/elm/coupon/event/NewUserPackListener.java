package elm.coupon.event;

import elm.common.event.UserRegisteredEvent;
import elm.coupon.service.CouponGrantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 新人红包（S1）。监听注册事件，把配置好的几个模板各发一张。
 *
 * 逐张发、单张失败不影响其他张：某个模板抢完了，新人也该拿到剩下的。
 * v1 新人判定在注册时刻天然成立（历史订单为 0），不再查订单。
 */
@Component
public class NewUserPackListener {

    /** 新人红包包含的模板 id，逗号分隔。为空则不发 */
    @Value("${elm.coupon.new-user-pack.template-ids:}")
    private List<Long> templateIds;

    @Autowired
    private CouponGrantService grantService;

    @EventListener
    public void onUserRegistered(UserRegisteredEvent event) {
        throw new UnsupportedOperationException("待实现");
    }

    /** 供测试注入配置 */
    void setTemplateIds(List<Long> templateIds) {
        this.templateIds = templateIds;
    }
}
