package elm.common;

/**
 * 登录身份类型。平台有用户端与商家端两套身份，越权校验依赖它区分。
 */
public enum UserRole {

    /** 普通用户（下单方） */
    USER,

    /** 商家（开店方） */
    MERCHANT
}
