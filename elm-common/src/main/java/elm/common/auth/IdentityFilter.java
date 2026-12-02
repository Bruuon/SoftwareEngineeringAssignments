package elm.common.auth;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.common.LoginUser;
import elm.common.Result;
import elm.common.UserContext;
import elm.common.UserRole;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@Component
public class IdentityFilter extends OncePerRequestFilter {
    private final ObjectMapper mapper;

    public IdentityFilter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String id = request.getHeader(IdentityHeaders.USER_ID);
        String role = request.getHeader(IdentityHeaders.USER_ROLE);
        try {
            if (id != null && role != null) {
                UserContext.setCurrentUser(new LoginUser(Long.valueOf(id), UserRole.valueOf(role)));
            }
        } catch (IllegalArgumentException invalidIdentity) {
            unauthorized(response);
            return;
        }
        try {
            if (path.startsWith("/api/v1/")
                    && UserContext.getCurrentUser() == null
                    && !PublicEndpoints.allows(request.getMethod(), path)) {
                unauthorized(response);
                return;
            }
            chain.doFilter(request, response);
        } finally {
            UserContext.remove();
        }
    }

    private void unauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(response.getOutputStream(), Result.error("未登录"));
    }
}
