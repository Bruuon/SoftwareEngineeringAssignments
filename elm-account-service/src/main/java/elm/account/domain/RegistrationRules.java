package elm.account.domain;

import elm.common.exception.ParamException;

import java.util.regex.Pattern;

public final class RegistrationRules {

    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_PASSWORD_LENGTH = 20;

    private RegistrationRules() {}

    public static void requirePassword(String password) {
        if (password == null
                || password.length() < MIN_PASSWORD_LENGTH
                || password.length() > MAX_PASSWORD_LENGTH) {
            throw new ParamException("密码长度必须在6-20位之间");
        }
    }

    public static String requirePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new ParamException("手机号不能为空");
        }
        String normalized = phone.trim();
        if (!PHONE.matcher(normalized).matches()) {
            throw new ParamException("手机号格式不正确，应为 11 位手机号");
        }
        return normalized;
    }
}
