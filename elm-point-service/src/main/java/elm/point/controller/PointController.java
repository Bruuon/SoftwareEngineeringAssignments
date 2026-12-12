package elm.point.controller;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.Result;
import elm.point.service.PointLedgerService;
import elm.point.vo.PointBalanceVO;
import elm.point.vo.PointTransactionVO;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/points")
@RequiredArgsConstructor
public class PointController {

    private final PointLedgerService ledger;

    @GetMapping("/balance")
    public Result<PointBalanceVO> balance() {
        return Result.success(ledger.balanceMine());
    }

    @GetMapping("/transactions")
    public Result<PageResult<PointTransactionVO>> transactions(PageQuery query) {
        return Result.success(ledger.listMine(query));
    }
}
