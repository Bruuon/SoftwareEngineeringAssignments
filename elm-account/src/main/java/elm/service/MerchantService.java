package elm.service;

import elm.common.Result;
import elm.dto.MerchantRegisterDTO;
import elm.dto.MerchantResponseDTO;

import java.util.List;

public interface MerchantService {

    /**
     * 商家注册
     */
    Result<Object> register(MerchantRegisterDTO dto);

    /**
     * 获取商家信息（不含密码）
     */
    MerchantResponseDTO getMerchantInfo(Long merchantId);

    /**
     * 管理员审核商家
     *
     * @param merchantId 商家ID
     * @param status     审核状态：1通过 2拒绝
     * @param reason     拒绝原因（可选）
     */
    void auditMerchant(Long merchantId, Integer status, String reason);

    /**
     * 查询全部商家（供管理员审核列表用）
     */
    List<MerchantResponseDTO> listAll();
}