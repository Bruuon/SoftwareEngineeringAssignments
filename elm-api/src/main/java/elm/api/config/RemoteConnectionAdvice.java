package elm.api.config;

import elm.common.Result;

import feign.RetryableException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class RemoteConnectionAdvice {
    private static final Logger LOG = LoggerFactory.getLogger(RemoteConnectionAdvice.class);

    @ExceptionHandler(RetryableException.class)
    public ResponseEntity<Result<Object>> connectionFailed(RetryableException ex) {
        LOG.warn("服务间请求未收到响应", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Result.error("下游服务暂时不可用"));
    }
}
