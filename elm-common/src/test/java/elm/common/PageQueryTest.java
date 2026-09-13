package elm.common;

import elm.common.exception.ParamException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("分页入参 PageQuery")
class PageQueryTest {

    @Test
    @DisplayName("未传分页参数时补默认值 page=1、pageSize=10")
    void normalize_appliesDefaults() {
        PageQuery query = new PageQuery(null, null);

        query.normalize();

        assertEquals(PageQuery.DEFAULT_PAGE, query.getPage());
        assertEquals(PageQuery.DEFAULT_PAGE_SIZE, query.getPageSize());
    }

    @Test
    @DisplayName("pageSize 下越界：1 通过，0 拒绝")
    void normalize_rejectsSizeBelowMin() {
        assertDoesNotThrow(() -> new PageQuery(1, PageQuery.MIN_PAGE_SIZE).normalize(),
                "pageSize 等于下限时应当通过");

        ParamException ex = assertThrows(ParamException.class,
                () -> new PageQuery(1, 0).normalize(),
                "pageSize 为 0 时应抛出参数异常，而不是让它落到数据库层");
        assertEquals(true, ex.getMessage().contains("pageSize"),
                "异常信息应指明是哪个参数出错，实际为：" + ex.getMessage());
    }

    @Test
    @DisplayName("page 下越界：1 通过，0 拒绝")
    void normalize_rejectsPageBelowMin() {
        assertDoesNotThrow(() -> new PageQuery(PageQuery.MIN_PAGE, 10).normalize(),
                "page 等于下限时应当通过");

        ParamException ex = assertThrows(ParamException.class,
                () -> new PageQuery(0, 10).normalize(),
                "page 为 0 时应抛出参数异常，MyBatis-Plus 拿到 current=0 会返回空页而不是报错");
        assertEquals(true, ex.getMessage().contains("page"),
                "异常信息应指明是哪个参数出错，实际为：" + ex.getMessage());
    }

    @Test
    @DisplayName("pageSize 上越界：100 通过，101 拒绝")
    void normalize_rejectsSizeAboveMax() {
        assertDoesNotThrow(() -> new PageQuery(1, PageQuery.MAX_PAGE_SIZE).normalize(),
                "pageSize 等于上限时应当通过");

        assertThrows(ParamException.class,
                () -> new PageQuery(1, PageQuery.MAX_PAGE_SIZE + 1).normalize(),
                "pageSize 超过上限时应抛出参数异常，防止一次拉全表");
    }
}
