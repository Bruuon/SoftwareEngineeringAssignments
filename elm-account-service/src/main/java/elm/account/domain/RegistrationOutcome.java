package elm.account.domain;

public enum RegistrationOutcome {
    SUBMITTED("注册成功，等待管理员审核"),
    RESUBMITTED("重新提交成功，等待管理员审核");

    private final String message;

    RegistrationOutcome(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
