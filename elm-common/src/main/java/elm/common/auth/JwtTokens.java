package elm.common.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import elm.common.LoginUser;
import elm.common.UserRole;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

public final class JwtTokens {
    public static final String COOKIE_NAME = "ELM_AUTH";
    private static final String ISSUER = "elm-account-service";

    private final MACSigner signer;
    private final MACVerifier verifier;
    private final Clock clock;
    private final Duration lifetime;

    public JwtTokens(String secret, Clock clock, Duration lifetime) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        try {
            this.signer = new MACSigner(key);
            this.verifier = new MACVerifier(key);
        } catch (JOSEException ex) {
            throw new IllegalArgumentException("JWT 签名密钥至少需要 32 字节", ex);
        }
        this.clock = clock;
        this.lifetime = lifetime;
    }

    public String issue(LoginUser user) {
        Instant now = clock.instant();
        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(ISSUER)
                        .subject(user.getId().toString())
                        .claim("role", user.getRole().name())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plus(lifetime)))
                        .build();
        SignedJWT token =
                new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(),
                        claims);
        try {
            token.sign(signer);
            return token.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("无法签发登录凭证", ex);
        }
    }

    public Optional<LoginUser> verify(String encoded) {
        try {
            SignedJWT token = SignedJWT.parse(encoded);
            if (!JWSAlgorithm.HS256.equals(token.getHeader().getAlgorithm())
                    || !token.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet claims = token.getJWTClaimsSet();
            Date expiry = claims.getExpirationTime();
            if (!ISSUER.equals(claims.getIssuer())
                    || expiry == null
                    || !expiry.toInstant().isAfter(clock.instant())) {
                return Optional.empty();
            }
            String role = claims.getStringClaim("role");
            if (role == null) {
                return Optional.empty();
            }
            return Optional.of(
                    new LoginUser(Long.valueOf(claims.getSubject()), UserRole.valueOf(role)));
        } catch (ParseException | JOSEException | IllegalArgumentException invalidToken) {
            return Optional.empty();
        }
    }
}
