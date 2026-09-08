package elm.service;

import elm.common.Result;
import elm.dto.MerchantRegisterDTO;
import elm.dto.MerchantResponseDTO;

public interface MerchantService {

    /**
     * 商家注册
     */
    Result<Object> register(MerchantRegisterDTO dto);

    /**
     * 获取商家信息（不含密码）
     */
    MerchantResponseDTO getMerchantInfo(Long merchantId);
}