package elm.api.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.auth.IdentityHeaders;
import elm.common.exception.BusinessException;
import elm.common.exception.DependencyUnavailableException;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import feign.FeignException;
import feign.RequestInterceptor;
import feign.Response;
import feign.Retryer;
import feign.codec.ErrorDecoder;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.InputStream;

@Configuration
public class FeignConfiguration {
    @Bean
    RequestInterceptor forwardIdentity() {
        return request -> {
            LoginUser user = UserContext.getCurrentUser();
            if (user != null) {
                request.header(IdentityHeaders.USER_ID, user.getId().toString());
                request.header(IdentityHeaders.USER_ROLE, user.getRole().name());
            }
        };
    }

    @Bean
    Retryer feignRetryer() {
        // 扣库存和核销发生超时时，调用方无法判断远端是否已经执行，由全局事务负责回滚。
        return Retryer.NEVER_RETRY;
    }

    @Bean
    ErrorDecoder errorDecoder(ObjectMapper mapper) {
        return (method, response) -> decode(mapper, method, response);
    }

    private Exception decode(ObjectMapper mapper, String method, Response response) {
        if (response.status() >= 500 || response.body() == null) {
            return unavailable(method, FeignException.errorStatus(method, response));
        }
        try (InputStream body = response.body().asInputStream()) {
            JsonNode result = mapper.readTree(body);
            if (result == null || !result.path("msg").isTextual()) {
                return unavailable(method, null);
            }
            String message = result.get("msg").asText();
            return switch (response.status()) {
                case 400 -> new ParamException(message);
                case 403 -> new ForbiddenException(message);
                case 404 -> new NotFoundException(message);
                case 409 -> new BusinessException(message);
                default -> unavailable(method, null);
            };
        } catch (IOException ex) {
            return unavailable(method, ex);
        }
    }

    private DependencyUnavailableException unavailable(String method, Throwable cause) {
        return new DependencyUnavailableException("下游服务暂时不可用（" + method + "）", cause);
    }
}
