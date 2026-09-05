package elm.common;

/**
 * 分页查询入参。page 默认 1，pageSize 默认 10，pageSize 取值范围 [1, 100]。
 */
public class PageQuery {

    public static final int DEFAULT_PAGE = 1;

    public static final int DEFAULT_PAGE_SIZE = 10;

    public static final int MIN_PAGE_SIZE = 1;

    public static final int MAX_PAGE_SIZE = 100;

    private Integer page;

    private Integer pageSize;

    public PageQuery() {
    }

    public PageQuery(Integer page, Integer pageSize) {
        this.page = page;
        this.pageSize = pageSize;
    }

    /**
     * 补默认值并校验取值范围。
     *
     * @throws elm.common.exception.ParamException 参数越界时抛出
     */
    public void normalize() {
        throw new UnsupportedOperationException("待实现");
    }

    public Integer getPage() {
        return page;
    }

    public void setPage(Integer page) {
        this.page = page;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }
}
