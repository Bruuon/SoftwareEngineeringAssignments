package elm.point.controller;

import elm.common.PageQuery;
import elm.common.PageResult;
import elm.common.Result;
import elm.point.service.PointLedgerService;
import elm.point.service.PointSignInService;
import elm.point.vo.PointBalanceVO;
import elm.point.vo.PointTransactionVO;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/points")
@RequiredArgsConstructor
public class PointController {

    private final PointLedgerService ledger;
    private final PointSignInService signIns;

    @GetMapping("/sign-in")
    public Result<PointSignInService.Status> signInStatus() {
        return Result.success(signIns.status());
    }

    @PostMapping("/sign-in")
    public Result<PointSignInService.Status> signIn() {
        return Result.success(signIns.signIn());
    }

    @GetMapping("/balance")
    public Result<PointBalanceVO> balance() {
        return Result.success(ledger.balanceMine());
    }

    @GetMapping("/transactions")
    public Result<PageResult<PointTransactionVO>> transactions(PageQuery query) {
        return Result.success(ledger.listMine(query));
    }
}
