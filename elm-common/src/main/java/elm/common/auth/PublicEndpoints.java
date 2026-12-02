package elm.common.auth;

import java.util.Set;

public final class PublicEndpoints {
    private static final Set<String> REGISTRATION_AND_LOGIN =
            Set.of("/api/v1/users", "/api/v1/merchants", "/api/v1/auth/login");

    private PublicEndpoints() {}

    public static boolean allows(String method, String path) {
        if (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return "POST".equals(method) && REGISTRATION_AND_LOGIN.contains(path);
    }
}
