package elm.trade.mq;

import elm.common.event.OrderCompletedEvent;
import elm.trade.mapper.OrderCompletedOutboxMapper;
import elm.trade.mapper.OrderCompletedOutboxRow;

import io.seata.spring.annotation.GlobalLock;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderCompletedOutboxService implements OrderCompletedOutbox {

    private final OrderCompletedOutboxMapper mapper;

    @Override
    public List<Long> pendingIds() {
        return mapper.listPendingIds();
    }

    @Override
    @GlobalLock(lockRetryTimes = 0)
    @Transactional
    public OrderCompletedEvent readReady(long id) {
        // Seata AT 的本地提交先于全局提交，行锁检查可阻止提前发送。
        OrderCompletedOutboxRow row = mapper.findForUpdate(id);
        return row == null ? null : new OrderCompletedEvent(
                row.getOrderNo(), row.getUserId(), row.getAmountCents(), row.getCompletedAt().toString());
    }

    @Override
    public void acknowledge(long id) {
        mapper.delete(id);
    }
}
