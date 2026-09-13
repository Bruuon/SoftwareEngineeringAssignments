package elm.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BaseContext 测试")
class BaseContextTest {

    @Test
    @DisplayName("设置和获取当前用户")
    void setAndGetCurrentUser() {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(1L);
        loginUser.setRole(UserRole.CUSTOMER);  // USER → CUSTOMER

        BaseContext.setCurrentUser(loginUser);
        assertEquals(loginUser, BaseContext.getCurrentUser());
        assertEquals(1L, BaseContext.getCurrentId());

        BaseContext.remove();
        assertNull(BaseContext.getCurrentUser());
        assertNull(BaseContext.getCurrentId());
    }

    @Test
    @DisplayName("未登录时获取当前用户返回 null")
    void getCurrentUserWhenNotSet() {
        BaseContext.remove();
        assertNull(BaseContext.getCurrentUser());
        assertNull(BaseContext.getCurrentId());
    }

    @Test
    @DisplayName("删除后获取当前用户返回 null")
    void removeClearsCurrentUser() {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(1L);
        loginUser.setRole(UserRole.CUSTOMER);  // USER → CUSTOMER

        BaseContext.setCurrentUser(loginUser);
        assertNotNull(BaseContext.getCurrentUser());

        BaseContext.remove();
        assertNull(BaseContext.getCurrentUser());
    }

    @Test
    @DisplayName("多次设置覆盖前一个用户")
    void setCurrentUserOverwrites() {
        LoginUser user1 = new LoginUser();
        user1.setId(1L);
        user1.setRole(UserRole.CUSTOMER);  // USER → CUSTOMER

        LoginUser user2 = new LoginUser();
        user2.setId(2L);
        user2.setRole(UserRole.MERCHANT);  // 保持不变

        BaseContext.setCurrentUser(user1);
        assertEquals(1L, BaseContext.getCurrentId());

        BaseContext.setCurrentUser(user2);
        assertEquals(2L, BaseContext.getCurrentId());

        BaseContext.remove();
    }
}