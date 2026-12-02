package elm.common;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UserContext 测试")
class UserContextTest {

    @Test
    @DisplayName("设置和获取当前用户")
    void setAndGetCurrentUser() {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(1L);
        loginUser.setRole(UserRole.CUSTOMER); // USER → CUSTOMER

        UserContext.setCurrentUser(loginUser);
        assertEquals(loginUser, UserContext.getCurrentUser());
        assertEquals(1L, UserContext.getCurrentId());

        UserContext.remove();
        assertNull(UserContext.getCurrentUser());
        assertNull(UserContext.getCurrentId());
    }

    @Test
    @DisplayName("未登录时获取当前用户返回 null")
    void getCurrentUserWhenNotSet() {
        UserContext.remove();
        assertNull(UserContext.getCurrentUser());
        assertNull(UserContext.getCurrentId());
    }

    @Test
    @DisplayName("删除后获取当前用户返回 null")
    void removeClearsCurrentUser() {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(1L);
        loginUser.setRole(UserRole.CUSTOMER); // USER → CUSTOMER

        UserContext.setCurrentUser(loginUser);
        assertNotNull(UserContext.getCurrentUser());

        UserContext.remove();
        assertNull(UserContext.getCurrentUser());
    }

    @Test
    @DisplayName("多次设置覆盖前一个用户")
    void setCurrentUserOverwrites() {
        LoginUser user1 = new LoginUser();
        user1.setId(1L);
        user1.setRole(UserRole.CUSTOMER); // USER → CUSTOMER

        LoginUser user2 = new LoginUser();
        user2.setId(2L);
        user2.setRole(UserRole.MERCHANT); // 保持不变

        UserContext.setCurrentUser(user1);
        assertEquals(1L, UserContext.getCurrentId());

        UserContext.setCurrentUser(user2);
        assertEquals(2L, UserContext.getCurrentId());

        UserContext.remove();
    }
}
