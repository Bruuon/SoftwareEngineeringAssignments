package elm.point.service;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.BusinessException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;
import elm.point.domain.PointLedger;
import elm.point.domain.PointLot;
import elm.point.dto.PointRedemptionRequest;
import elm.point.mapper.PointAccountRow;
import elm.point.mapper.PointLedgerMapper;
import elm.point.mapper.PointMallMapper;
import elm.point.mapper.PointMallMapper.GoodsRow;
import elm.point.mapper.PointMallMapper.RedemptionRow;
import elm.point.vo.PointGoodsVO;
import elm.point.vo.PointRedemptionVO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PointMallService {

    private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private final PointMallMapper mall;
    private final PointLedgerMapper accounts;
    private final PointLedgerService ledgerService;
    private final Clock clock;

    public List<PointGoodsVO> listGoods() {
        customer();
        return mall.listGoods().stream()
                .map(row -> new PointGoodsVO(row.getId(), row.getName(), row.getDescription(),
                        row.getPointsPrice(), row.getStock(), row.getPickupLocation()))
                .toList();
    }

    @Transactional
    public PointRedemptionVO redeem(PointRedemptionRequest request) {
        long userId = customer();
        if (request.goodsId() == null || request.goodsId() <= 0 || request.requestId() == null
                || !REQUEST_ID.matcher(request.requestId()).matches()) {
            throw new ParamException("积分兑换参数无效");
        }

        // 统一先锁积分账户，避免同一顾客并发扣减或重复下单。
        PointAccountRow account = accounts.lockAccount(userId);
        RedemptionRow previous = mall.findByRequest(userId, request.requestId());
        if (previous != null) {
            if (previous.getGoodsId() != request.goodsId()) {
                throw new BusinessException("该兑换请求已用于其他商品");
            }
            return toVO(previous);
        }
        if (account == null) {
            throw new BusinessException("可用积分不足");
        }

        GoodsRow goods = mall.lockGoods(request.goodsId());
        if (goods == null) {
            throw new NotFoundException("积分商品不存在或不可兑换");
        }
        if (goods.getStock() <= 0) {
            throw new BusinessException("商品库存不足");
        }

        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        List<PointLot> lots = accounts.lockSpendableLots(account.getId(), now);
        PointLedger ledger = new PointLedger(userId, account.getBalance(), lots);
        String redemptionNo = "PM-" + UUID.randomUUID();
        ledgerService.spendLocked(account.getId(), ledger, "MALL:" + redemptionNo, "MALL",
                goods.getPointsPrice(), 0, now);
        mall.deductStock(goods.getId());
        RedemptionRow redemption = new RedemptionRow(
                redemptionNo, userId, request.requestId(), goods.getId(), goods.getName(),
                goods.getPointsPrice(), goods.getPickupLocation(), now);
        mall.insertRedemption(redemption);
        return toVO(redemption);
    }

    @Transactional(readOnly = true)
    public PageResult<PointRedemptionVO> listMine(PageQuery query) {
        long userId = customer();
        query.normalize();
        long offset = (query.getPage() - 1L) * query.getPageSize();
        long total = mall.countRedemptions(userId);
        List<PointRedemptionVO> records = mall.pageRedemptions(userId, query.getPageSize(), offset)
                .stream().map(PointMallService::toVO).toList();
        return new PageResult<>(records, total, query.getPage(), query.getPageSize());
    }

    private static long customer() {
        return UserContext.requireRole(UserRole.CUSTOMER, "仅顾客可使用积分商城");
    }

    private static PointRedemptionVO toVO(RedemptionRow row) {
        return new PointRedemptionVO(row.getRedemptionNo(), row.getGoodsId(), row.getGoodsName(),
                row.getPoints(), row.getPickupLocation(), row.getCreatedAt());
    }
}
