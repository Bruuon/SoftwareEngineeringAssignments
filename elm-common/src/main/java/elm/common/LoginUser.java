package elm.common;

/**
 * 当前登录身份，存入 Session 与 BaseContext。
 */
public class LoginUser {

    private Long id;

    private UserRole role;

    public LoginUser() {
    }

    public LoginUser(Long id, UserRole role) {
        this.id = id;
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public UserRole getRole() {
        return role;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }
}
