package elm.common.auth;

import static org.assertj.core.api.Assertions.*;

import elm.common.LoginUser;
import elm.common.UserRole;

import org.junit.jupiter.api.Test;

import java.time.*;

class WalletLoginTokenTest {
    private static final String SECRET = "01234567890123456789012345678901";
    private final Clock issued = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);

    @Test
    void tokensRetainCustomerAndMerchantIdentityUntilExpiry() {
        JwtTokens tokens = new JwtTokens(SECRET, issued, Duration.ofMinutes(10));
        for (UserRole role : UserRole.values()) {
            String raw = tokens.issue(new LoginUser(7L, role));
            LoginUser user = tokens.verify(raw).orElseThrow();
            assertThat(user.getId()).isEqualTo(7L);
            assertThat(user.getRole()).isEqualTo(role);
            JwtTokens expired =
                    new JwtTokens(
                            SECRET,
                            Clock.offset(issued, Duration.ofMinutes(10)),
                            Duration.ofMinutes(10));
            assertThat(expired.verify(raw)).isEmpty();
        }
    }

    @Test
    void invalidSignatureMalformedCookieAndShortSigningKeyAreRejected() {
        JwtTokens issuer = new JwtTokens(SECRET, issued, Duration.ofDays(1));
        JwtTokens other = new JwtTokens(SECRET + "different", issued, Duration.ofDays(1));
        assertThat(other.verify(issuer.issue(new LoginUser(1L, UserRole.ADMIN)))).isEmpty();
        assertThat(issuer.verify("invalid")).isEmpty();
        assertThatThrownBy(() -> new JwtTokens("short", issued, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
