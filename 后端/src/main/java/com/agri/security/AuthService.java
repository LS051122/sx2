package com.agri.security;

import com.agri.common.ApiException;
import com.agri.mapper.AgriStore;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;

@Service
public class AuthService {
    private static final int CAPTCHA_SECONDS = 120;
    private static final int TOKEN_SECONDS = 7200;
    private static final String ISSUER = "smart-agri";
    private final AgriStore db;
    private final SecretKey jwtKey;
    private final SecureRandom random = new SecureRandom();
    private final Pbkdf2PasswordEncoder passwords = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final String dummyHash = passwords.encode(UUID.randomUUID().toString());

    public AuthService(AgriStore db, @Value("${app.auth.jwt-secret}") String secret) {
        this.db = db;
        this.jwtKey = secret.isBlank() ? Jwts.SIG.HS256.key().build()
                : Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public record LoginInput(@NotBlank @Size(max = 32) String username,
                             @NotBlank @Size(min = 8, max = 64) String password,
                             @NotBlank @Size(max = 64) String captchaId,
                             @NotBlank @Size(max = 6) String captchaCode) {}

    public record PasswordInput(@NotBlank @Size(min = 8, max = 64) String oldPassword,
                                @NotBlank @Size(min = 8, max = 64) String newPassword) {}

    public record Captcha(String captchaId, String imageBase64, int expiresIn) {}
    public record LoginResult(String token, int expiresIn, Actor userInfo) {}
    public record Session(String id, Actor actor) {}

    public Captcha captcha() {
        String id = UUID.randomUUID().toString();
        String answer = String.format(Locale.ROOT, "%04d", random.nextInt(10000));
        String image = CaptchaImage.render(answer, random);
        long now = Instant.now().getEpochSecond();
        db.write("DELETE FROM agri_captcha WHERE expires_at<=:now", args("now", now));
        db.write("INSERT INTO agri_captcha(id,answer,expires_at) VALUES(:id,:answer,:expires)",
                args("id", id, "answer", answer, "expires", now + CAPTCHA_SECONDS));
        return new Captcha(id, image, CAPTCHA_SECONDS);
    }

    public void consumeCaptcha(LoginInput input) {
        Map<String, Object> parameters = args("id", input.captchaId(), "now", Instant.now().getEpochSecond());
        String answer = db.values("SELECT answer FROM agri_captcha WHERE id=:id AND expires_at>:now",
                parameters, String.class).stream().findFirst().orElse(null);
        int consumed = db.write("DELETE FROM agri_captcha WHERE id=:id AND expires_at>:now", parameters);
        if (consumed != 1 || !input.captchaCode().equals(answer)) {
            throw ApiException.unauthorized();
        }
    }

    @Transactional
    public LoginResult login(LoginInput input) {
        Map<String, Object> user = db.optional("""
                SELECT id,password_hash,enabled FROM agri_user WHERE LOWER(username)=:name FOR UPDATE
                """, args("name", input.username().toLowerCase(Locale.ROOT))).orElse(Map.of());
        boolean valid = passwords.matches(input.password(), (String) user.getOrDefault("passwordHash", dummyHash));
        if (!valid || !Boolean.TRUE.equals(user.get("enabled"))) {
            throw ApiException.unauthorized();
        }
        long id = ((Number) user.get("id")).longValue();
        Instant now = Instant.now();
        Instant expires = now.plusSeconds(TOKEN_SECONDS);
        String jti = UUID.randomUUID().toString();
        db.write("DELETE FROM agri_session WHERE user_id=:user AND expires_at<=:now",
                args("user", id, "now", now.getEpochSecond()));
        db.write("INSERT INTO agri_session(jti,user_id,expires_at) VALUES(:jti,:user,:expires)",
                args("jti", jti, "user", id, "expires", expires.getEpochSecond()));
        String token = Jwts.builder().issuer(ISSUER).subject(Long.toString(id)).id(jti)
                .issuedAt(Date.from(now)).expiration(Date.from(expires)).signWith(jwtKey).compact();
        return new LoginResult(token, TOKEN_SECONDS, actor(id));
    }

    public Session authenticate(String token) {
        if (token.isBlank() || token.length() > 4096) {
            throw ApiException.unauthorized();
        }
        try {
            Claims claims = Jwts.parser().verifyWith(jwtKey).requireIssuer(ISSUER).build()
                    .parseSignedClaims(token).getPayload();
            long user = Long.parseLong(claims.getSubject());
            long sessions = db.count("""
                    SELECT COUNT(*) FROM agri_session WHERE jti=:id AND user_id=:user AND expires_at>:now
                    """, args("id", claims.getId(), "user", user, "now", Instant.now().getEpochSecond()));
            if (sessions != 1) {
                throw ApiException.unauthorized();
            }
            return new Session(claims.getId(), actor(user));
        } catch (JwtException | IllegalArgumentException ex) {
            throw ApiException.unauthorized();
        }
    }

    public Actor actor(long id) {
        Map<String, Object> user = db.optional("""
                SELECT u.username,u.real_name,r.id AS role_id,r.code FROM agri_user u
                JOIN agri_role r ON r.id=u.role_id WHERE u.id=:id AND u.enabled=TRUE
                """, args("id", id)).orElseThrow(ApiException::unauthorized);
        return new Actor(id, (String) user.get("username"), (String) user.get("realName"),
                RoleCode.valueOf((String) user.get("code")), plotIds(id), permissionCodes((Number) user.get("roleId")));
    }

    public List<Long> plotIds(long id) {
        return db.values("""
                SELECT plot_id FROM agri_user_plot WHERE user_id=:id
                UNION SELECT id FROM agri_plot WHERE farmer_id=:id ORDER BY 1
                """, args("id", id), Long.class);
    }

    public List<String> permissionCodes(Number id) {
        return db.values("SELECT permission_code FROM agri_role_permission WHERE role_id=:id ORDER BY permission_code",
                args("id", id), String.class);
    }

    public void logout(String jti) {
        db.write("DELETE FROM agri_session WHERE jti=:id", args("id", jti));
    }

    @Transactional
    public void changePassword(Actor actor, PasswordInput input) {
        String hash = db.values("SELECT password_hash FROM agri_user WHERE id=:id FOR UPDATE",
                args("id", actor.id()), String.class).stream().findFirst().orElseThrow(ApiException::unauthorized);
        if (!passwords.matches(input.oldPassword(), hash)) {
            throw ApiException.unauthorized();
        }
        db.write("UPDATE agri_user SET password_hash=:hash WHERE id=:id",
                args("id", actor.id(), "hash", hash(input.newPassword())));
        revoke(actor.id());
        db.audit(actor.id(), "auth:password", "user", actor.id());
    }

    public void revoke(long user) {
        db.write("DELETE FROM agri_session WHERE user_id=:id", args("id", user));
    }

    public String hash(String password) {
        return passwords.encode(password);
    }
}
