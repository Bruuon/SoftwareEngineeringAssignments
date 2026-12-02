package elm.account.controller;

import elm.account.dto.MerchantRegisterDTO;
import elm.account.service.MerchantService;
import elm.common.Result;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MerchantController {

    private final MerchantService merchantService;

    /** 商家注册 POST /api/v1/merchants → 201 Created */
    @PostMapping("/merchants")
    public ResponseEntity<Result<Object>> register(@RequestBody MerchantRegisterDTO dto) {
        String message = merchantService.register(dto).getMessage();
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.success(null, message));
    }
}
