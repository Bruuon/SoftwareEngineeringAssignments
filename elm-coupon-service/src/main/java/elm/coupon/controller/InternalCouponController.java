package elm.coupon.controller;

import elm.api.client.CouponClient;
import elm.api.dto.CouponEvaluationDTO;
import elm.api.dto.CouponOptionDTO;
import elm.api.dto.OrderSnapshotDTO;
import elm.coupon.entity.Coupon;
import elm.coupon.entity.CouponTemplate;
import elm.coupon.model.CouponOption;
import elm.coupon.model.OrderSnapshot;
import elm.coupon.service.CouponUsageService;
import elm.coupon.support.Money;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class InternalCouponController implements CouponClient {

    private final CouponUsageService usage;

    @Override
    public List<CouponOptionDTO> listOptions(OrderSnapshotDTO order) {
        return usage.listOptions(snapshot(order)).stream()
                .map(InternalCouponController::option)
                .toList();
    }

    @Override
    public CouponEvaluationDTO evaluate(String code, OrderSnapshotDTO order) {
        CouponOption evaluation = usage.evaluate(code, snapshot(order));
        return new CouponEvaluationDTO(evaluation.getCoupon().getCode(), evaluation.getDiscount());
    }

    @Override
    public long use(String code, OrderSnapshotDTO order, Long orderId) {
        return usage.use(code, snapshot(order), orderId);
    }

    @Override
    public void release(String code, Long orderId) {
        usage.release(code, orderId);
    }

    @Override
    public boolean releaseAfterRefund(String code, Long orderId) {
        return usage.releaseAfterRefund(code, orderId);
    }

    private static OrderSnapshot snapshot(OrderSnapshotDTO request) {
        List<OrderSnapshot.Line> lines =
                request.getLines().stream()
                        .map(line -> new OrderSnapshot.Line(line.getCategoryId(), line.getAmount()))
                        .toList();
        OrderSnapshot order =
                new OrderSnapshot(request.getShopId(), request.getItemsTotal(), lines);
        order.setDeliveryFee(request.getDeliveryFee());
        return order;
    }

    private static CouponOptionDTO option(CouponOption source) {
        Coupon coupon = source.getCoupon();
        CouponTemplate template = source.getTemplate();
        long threshold = template.getThreshold() == null ? 0 : template.getThreshold();

        CouponOptionDTO result = new CouponOptionDTO();
        result.setCode(coupon.getCode());
        result.setTemplateName(template.getName());
        result.setType(template.getType());
        result.setFaceValue(Money.toYuan(coupon.getFaceValue()));
        result.setThreshold(Money.toYuan(threshold));
        result.setValidTo(coupon.getValidTo());
        result.setUsable(source.isUsable());
        result.setDiscount(Money.toYuan(source.getDiscount()));
        result.setReason(source.getReason());
        result.setTarget(source.getTarget().name());
        return result;
    }
}
