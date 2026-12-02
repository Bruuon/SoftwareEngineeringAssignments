package elm.api.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.Result;
import elm.common.exception.BusinessException;
import elm.common.exception.DependencyUnavailableException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import feign.Request;
import feign.Response;
import feign.codec.ErrorDecoder;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

class FeignConfigurationTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final ErrorDecoder decoder = new FeignConfiguration().errorDecoder(mapper);

    @Test
    void businessErrorsRetainTheirMeaningAndMessage() throws Exception {
        Map<Integer, Class<?>> types =
                Map.of(
                        400, ParamException.class,
                        403, ForbiddenException.class,
                        404, NotFoundException.class,
                        409, BusinessException.class);
        String json = mapper.writeValueAsString(Result.error("原业务提示"));
        for (var entry : types.entrySet()) {
            Exception error = decode(entry.getKey(), json);
            assertInstanceOf(entry.getValue(), error);
            assertEquals("原业务提示", error.getMessage());
        }
    }

    @Test
    void unavailableServicesAndMalformedRepliesFailTheOperation() {
        assertInstanceOf(DependencyUnavailableException.class, decode(503, "unavailable"));
        assertInstanceOf(DependencyUnavailableException.class, decode(409, "<html></html>"));
    }

    private Exception decode(int status, String body) {
        Request request =
                Request.create(
                        Request.HttpMethod.POST,
                        "http://elm-shop-service/internal",
                        Map.of(),
                        null,
                        StandardCharsets.UTF_8,
                        null);
        Response response =
                Response.builder()
                        .request(request)
                        .status(status)
                        .body(body, StandardCharsets.UTF_8)
                        .build();
        return decoder.decode("ShopClient#deductStock", response);
    }
}
