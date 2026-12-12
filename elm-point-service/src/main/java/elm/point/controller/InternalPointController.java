package elm.point.controller;

import elm.api.client.PointClient;
import elm.api.dto.PointDeduction;
import elm.api.dto.PointDeductionResult;
import elm.api.dto.PointOrderRefund;
import elm.point.service.PointDeductionService;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InternalPointController implements PointClient {

    private final PointDeductionService deductions;

    @Override
    public PointDeductionResult deduct(PointDeduction request) {
        return deductions.deduct(request);
    }

    @Override
    public void refund(PointOrderRefund request) {
        deductions.refund(request.orderNo());
    }
}
