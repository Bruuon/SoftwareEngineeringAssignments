package elm.shop.domain;

/** 分类、商品与店铺审核用到的数据库取值。 */
public final class CatalogStatus {
    public static final int APPROVAL_PENDING = 0;
    public static final int APPROVAL_REJECTED = 2;
    public static final int PLATFORM_DISABLED = 0;
    public static final int ON_SALE = 1;
    public static final int OFF_SALE = 0;
    public static final int ACTIVE = 0;
    public static final int DELETED = 1;
    public static final int DISH_CATEGORY = 1;
    public static final int SETMEAL_CATEGORY = 2;

    private CatalogStatus() {}
}
