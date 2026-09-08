package elm.controller;

import elm.common.Result;
import elm.dto.MerchantRegisterDTO;
import elm.service.MerchantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MerchantController {

    @Autowired
    private MerchantService merchantService;

    /**
     * 商家注册
     * POST /api/v1/merchants → 201 Created
     */
    @PostMapping("/merchants")
    public ResponseEntity<Result<Object>> register(@RequestBody MerchantRegisterDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(merchantService.register(dto));
    }
}