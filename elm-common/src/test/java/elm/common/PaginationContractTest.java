package elm.common;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.exception.ParamException;

import org.junit.jupiter.api.Test;

import java.util.List;

class PaginationContractTest {
    @Test
    void walletLedgerPageCanRoundTripAcrossServiceBoundaries() throws Exception {
        ObjectMapper json = new ObjectMapper();
        PageResult<String> original = new PageResult<>(List.of("冻结中"), 15L, 2, 10);
        String encoded = json.writeValueAsString(original);
        PageResult<String> copy =
                json.readValue(encoded, new TypeReference<PageResult<String>>() {});
        assertThat(copy.getRecords()).containsExactly("冻结中");
        assertThat(copy.getTotal()).isEqualTo(15L);
        assertThat(copy.getPage()).isEqualTo(2);
        assertThat(copy.getPageSize()).isEqualTo(10);
    }

    @Test
    void rejectsOversizedOrInvalidRequests() {
        PageQuery query = new PageQuery();
        query.setPage(2);
        query.setPageSize(101);
        assertThatThrownBy(query::normalize).isInstanceOf(ParamException.class);
        query.setPage(0);
        query.setPageSize(10);
        assertThatThrownBy(query::normalize).isInstanceOf(ParamException.class);
    }
}
