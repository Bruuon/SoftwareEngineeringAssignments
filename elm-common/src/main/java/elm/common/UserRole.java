package elm.common;

/**
 * 登录身份类型。平台有三类主体，越权校验依赖它区分。
 *
 * 对应 SRS 的执行者分析：顾客与商家都是公开注册的账号主体，
 * 平台管理员由平台方直接分配、不开放注册。
 */
public enum UserRole {

    /** 顾客（需求侧用户） */
    CUSTOMER,

    /** 商家（供给侧经营主体） */
    MERCHANT,

    /** 平台管理员 */
    ADMIN
}
