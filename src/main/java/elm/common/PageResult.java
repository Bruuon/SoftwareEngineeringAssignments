package elm.common;

import java.util.List;

/**
 * 通用分页结果。
 *
 * @param <T> 当前页记录类型
 */
public class PageResult<T> {

    private List<T> records;

    private Long total;

    private Integer page;

    private Integer pageSize;

    public PageResult() {
    }

    public PageResult(
            List<T> records,
            Long total,
            Integer page,
            Integer pageSize) {
        this.records = records;
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
    }

    public List<T> getRecords() {
        return records;
    }

    public void setRecords(List<T> records) {
        this.records = records;
    }

    public Long getTotal() {
        return total;
    }

    public void setTotal(Long total) {
        this.total = total;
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