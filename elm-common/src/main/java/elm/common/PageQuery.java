package elm.common;

import elm.common.exception.ParamException;

/**
 * 分页查询入参。page 默认 1，pageSize 默认 10，pageSize 取值范围 [1, 100]。
 */
public class PageQuery {

    public static final int DEFAULT_PAGE = 1;

    public static final int MIN_PAGE = 1;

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
     * 越界在这里就拦掉，不要让它落到数据库层——pageSize 过大等于一次拉全表。
     *
     * @throws elm.common.exception.ParamException 参数越界时抛出
     */
    public void normalize() {
        if (page == null) {
            page = DEFAULT_PAGE;
        }
        if (pageSize == null) {
            pageSize = DEFAULT_PAGE_SIZE;
        }
        if (page < MIN_PAGE) {
            throw new ParamException("page 必须大于等于 " + MIN_PAGE + "，实际为 " + page);
        }
        if (pageSize < MIN_PAGE_SIZE || pageSize > MAX_PAGE_SIZE) {
            throw new ParamException("pageSize 必须在 " + MIN_PAGE_SIZE + " 到 " + MAX_PAGE_SIZE
                    + " 之间，实际为 " + pageSize);
        }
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
