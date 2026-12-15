package com.campusflow.auth;

import com.campusflow.audit.AuditService;
import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.crypto.FieldEncryptor;
import com.campusflow.common.crypto.Hashing;
import com.campusflow.common.security.*;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    public record LoginResult(String accessToken, String refreshToken, CurrentUser user, boolean mfaRequired,
                              String mfaChallenge, boolean mustChangePassword) {}

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final PrincipalLoader principals;
    private final JwtTokenService tokens;
    private final RateLimiter rateLimiter;
    private final TotpService totp;
    private final FieldEncryptor encryptor;
    private final CampusFlowProperties props;
    private final TransactionTemplate tx;
    private final AuditService audit;

    public AuthService(JdbcClient jdbc, PasswordEncoder encoder, PrincipalLoader principals, JwtTokenService tokens,
                       RateLimiter rateLimiter, TotpService totp, FieldEncryptor encryptor, CampusFlowProperties props,
                       TransactionTemplate tx, AuditService audit) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.principals = principals;
        this.tokens = tokens;
        this.rateLimiter = rateLimiter;
        this.totp = totp;
        this.encryptor = encryptor;
        this.props = props;
        this.tx = tx;
        this.audit = audit;
    }

    public LoginResult login(String email, String password, String ip, String userAgent) {
        String normalized = email == null ? "" : email.trim().toLowerCase();
        if (!rateLimiter.tryAcquire("login:" + ip, 30, Duration.ofMinutes(5))
                || !rateLimiter.tryAcquire("login-user:" + normalized, 10, Duration.ofMinutes(5))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many sign-in attempts. Try again in a few minutes.");
        }
        // A refused sign-in must still COMMIT its failure counter, lockout and login-history row, so the refusal is
        // returned from the transaction and thrown only after it has committed (throwing inside would roll them back).
        Object outcome = TenantContext.asSystem(() -> tx.execute(s -> {
            try { return doLogin(normalized, password, ip, userAgent); } catch (ApiException refused) { return refused; }
        }));
        if (outcome instanceof ApiException refused) throw refused;
        return (LoginResult) outcome;
    }

    private LoginResult doLogin(String email, String password, String ip, String ua) {
        var row = jdbc.sql("""
                SELECT u.id, u.institution_id, u.password_hash, u.status, u.failed_attempts, u.locked_until, u.mfa_enabled,
                       u.must_change_password, i.status AS inst_status
                FROM app_user u LEFT JOIN institution i ON i.id = u.institution_id
                WHERE lower(u.email) = ?""").param(email).query().listOfRows().stream().findFirst().orElse(null);
        if (row == null) {
            encoder.matches(password, "{bcrypt}$2a$10$7EqJtq98hPqEX7fNZaFWoO5r1mJXz9K8Hk6k0x7Ff2Y2pQ8VZ5r3u"); // timing equalisation
            history(null, null, email, false, "UNKNOWN_USER", ip, ua);
            throw invalid();
        }
        UUID userId = (UUID) row.get("id");
        UUID inst = (UUID) row.get("institution_id");
        OffsetDateTime lockedUntil = com.campusflow.common.util.Times.odt(row.get("locked_until"));
        if (lockedUntil != null && lockedUntil.toInstant().isAfter(Instant.now())) {
            history(userId, inst, email, false, "LOCKED", ip, ua);
            throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "The account is temporarily locked after repeated failed sign-ins.");
        }
        if (!encoder.matches(password, (String) row.get("password_hash"))) {
            int failures = ((Number) row.get("failed_attempts")).intValue() + 1;
            boolean lock = failures >= props.security().maxFailedLogins();
            jdbc.sql("UPDATE app_user SET failed_attempts = ?, locked_until = ? WHERE id = ?")
                    .params(lock ? 0 : failures, lock ? OffsetDateTime.now(ZoneOffset.UTC).plus(props.security().lockoutDuration()) : null, userId).update();
            history(userId, inst, email, false, lock ? "LOCKED_OUT" : "BAD_PASSWORD", ip, ua);
            throw invalid();
        }
        String status = (String) row.get("status");
        if (!"ACTIVE".equals(status)) {
            history(userId, inst, email, false, "STATUS_" + status, ip, ua);
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_" + status, "This account is " + status.toLowerCase() + ". Contact your institution office.");
        }
        if (inst != null && !"ACTIVE".equals(row.get("inst_status"))) {
            history(userId, inst, email, false, "INSTITUTION_INACTIVE", ip, ua);
            throw ApiException.forbidden("The institution account is not active.");
        }
        jdbc.sql("UPDATE app_user SET failed_attempts = 0, locked_until = NULL WHERE id = ?").param(userId).update();

        if (Boolean.TRUE.equals(row.get("mfa_enabled"))) {
            String challenge = Hashing.randomToken(24);
            jdbc.sql("INSERT INTO password_reset_token (institution_id, user_id, token_hash, expires_at) VALUES (?,?,?,?)")
                    .params(inst, userId, "mfa:" + Hashing.sha256Hex(challenge), OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(5)).update();
            history(userId, inst, email, true, "MFA_PENDING", ip, ua);
            return new LoginResult(null, null, null, true, challenge, false);
        }
        return complete(userId, inst, email, ip, ua, Boolean.TRUE.equals(row.get("must_change_password")));
    }

    public LoginResult verifyMfa(String challenge, String code, String ip, String ua) {
        Object outcome = TenantContext.asSystem(() -> tx.execute(s -> {
            try { return verifyMfaInTx(challenge, code, ip, ua); } catch (ApiException refused) { return refused; }
        }));
        if (outcome instanceof ApiException refused) throw refused; // thrown after commit so BAD_MFA history is kept
        return (LoginResult) outcome;
    }

    private LoginResult verifyMfaInTx(String challenge, String code, String ip, String ua) {
        {
            var row = jdbc.sql("""
                    SELECT t.id, t.user_id, u.institution_id, u.email, u.mfa_secret_enc, u.must_change_password
                    FROM password_reset_token t JOIN app_user u ON u.id = t.user_id
                    WHERE t.token_hash = ? AND t.used_at IS NULL AND t.expires_at > now()""")
                    .param("mfa:" + Hashing.sha256Hex(challenge)).query().listOfRows().stream().findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "MFA_EXPIRED", "The verification step expired. Sign in again."));
            String secret = encryptor.decrypt((String) row.get("mfa_secret_enc"));
            if (!totp.verify(secret, code, Instant.now())) {
                history((UUID) row.get("user_id"), (UUID) row.get("institution_id"), (String) row.get("email"), false, "BAD_MFA", ip, ua);
                throw new ApiException(HttpStatus.UNAUTHORIZED, "MFA_INVALID", "The verification code is not valid.");
            }
            jdbc.sql("UPDATE password_reset_token SET used_at = now() WHERE id = ?").param(row.get("id")).update();
            return complete((UUID) row.get("user_id"), (UUID) row.get("institution_id"), (String) row.get("email"), ip, ua,
                    Boolean.TRUE.equals(row.get("must_change_password")));
        }
    }

    private LoginResult complete(UUID userId, UUID inst, String email, String ip, String ua, boolean mustChange) {
        CurrentUser principal = principals.load(userId);
        if (principal.roles().isEmpty()) {
            history(userId, inst, email, false, "NO_ROLES", ip, ua);
            throw ApiException.forbidden("No active portal access is assigned to this account.");
        }
        String refresh = Hashing.randomToken(48);
        jdbc.sql("""
                INSERT INTO user_session (institution_id, user_id, refresh_token_hash, ip_address, user_agent, expires_at)
                VALUES (?,?,?,?,?,?)""")
                .params(inst, userId, Hashing.sha256Hex(refresh), ip, truncate(ua),
                        OffsetDateTime.now(ZoneOffset.UTC).plus(props.security().refreshTokenTtl())).update();
        jdbc.sql("UPDATE app_user SET last_login_at = now() WHERE id = ?").param(userId).update();
        history(userId, inst, email, true, null, ip, ua);
        return new LoginResult(tokens.issue(principal), refresh, principal, false, null, mustChange);
    }

    /** Rotates the refresh token (one-time use) and re-reads permissions so access changes apply promptly. */
    public LoginResult refresh(String refreshToken, String ip, String ua) {
        if (refreshToken == null || refreshToken.isBlank()) throw new ApiException(HttpStatus.UNAUTHORIZED, "NO_SESSION", "Session expired");
        return TenantContext.asSystem(() -> tx.execute(s -> {
            var row = jdbc.sql("""
                    SELECT us.id, us.user_id, u.status FROM user_session us JOIN app_user u ON u.id = us.user_id
                    WHERE us.refresh_token_hash = ? AND us.revoked_at IS NULL AND us.expires_at > now() FOR UPDATE OF us""")
                    .param(Hashing.sha256Hex(refreshToken)).query().listOfRows().stream().findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "NO_SESSION", "Session expired"));
            if (!"ACTIVE".equals(row.get("status"))) {
                jdbc.sql("UPDATE user_session SET revoked_at = now() WHERE id = ?").param(row.get("id")).update();
                throw new ApiException(HttpStatus.UNAUTHORIZED, "NO_SESSION", "Session ended");
            }
            String next = Hashing.randomToken(48);
            jdbc.sql("UPDATE user_session SET refresh_token_hash = ?, last_used_at = now(), ip_address = ? WHERE id = ?")
                    .params(Hashing.sha256Hex(next), ip, row.get("id")).update();
            CurrentUser principal = principals.load((UUID) row.get("user_id"));
            return new LoginResult(tokens.issue(principal), next, principal, false, null, false);
        }));
    }

    public void logout(String refreshToken) {
        if (refreshToken == null) return;
        TenantContext.asSystem(() -> {
            jdbc.sql("UPDATE user_session SET revoked_at = now() WHERE refresh_token_hash = ? AND revoked_at IS NULL")
                    .param(Hashing.sha256Hex(refreshToken)).update();
        });
    }

    public List<Map<String, Object>> sessions(UUID userId) {
        return jdbc.sql("""
                SELECT id, ip_address AS "ip", user_agent AS "userAgent", created_at AS "createdAt", last_used_at AS "lastUsedAt", expires_at AS "expiresAt"
                FROM user_session WHERE user_id = ? AND revoked_at IS NULL AND expires_at > now() ORDER BY last_used_at DESC""")
                .param(userId).query().listOfRows();
    }

    public void revokeSession(UUID userId, UUID sessionId) {
        jdbc.sql("UPDATE user_session SET revoked_at = now() WHERE id = ? AND user_id = ?").params(sessionId, userId).update();
    }

    public void changePassword(UUID userId, String current, String next) {
        PasswordPolicy.validate(next);
        tx.executeWithoutResult(s -> {
            String hash = jdbc.sql("SELECT password_hash FROM app_user WHERE id = ?").param(userId).query(String.class).single();
            if (!encoder.matches(current, hash)) throw ApiException.badRequest("The current password is incorrect");
            jdbc.sql("UPDATE app_user SET password_hash = ?, password_changed_at = now(), must_change_password = false WHERE id = ?")
                    .params(encoder.encode(next), userId).update();
            jdbc.sql("UPDATE user_session SET revoked_at = now() WHERE user_id = ? AND revoked_at IS NULL").param(userId).update();
            audit.record("PASSWORD_CHANGED", "app_user", userId, null, null);
        });
    }

    /** Always answers the same way so the endpoint cannot be used to discover accounts. Returns the token for delivery. */
    public String requestPasswordReset(String email) {
        return TenantContext.asSystem(() -> tx.execute(s -> {
            var row = jdbc.sql("SELECT id, institution_id FROM app_user WHERE lower(email) = ? AND status = 'ACTIVE'")
                    .param(email.trim().toLowerCase()).query().listOfRows().stream().findFirst().orElse(null);
            if (row == null) return null;
            String token = Hashing.randomToken(32);
            jdbc.sql("INSERT INTO password_reset_token (institution_id, user_id, token_hash, expires_at) VALUES (?,?,?,?)")
                    .params(row.get("institution_id"), row.get("id"), Hashing.sha256Hex(token), OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(30)).update();
            return token;
        }));
    }

    public void resetPassword(String token, String newPassword) {
        PasswordPolicy.validate(newPassword);
        TenantContext.asSystem(() -> tx.executeWithoutResult(s -> {
            var row = jdbc.sql("SELECT id, user_id FROM password_reset_token WHERE token_hash = ? AND used_at IS NULL AND expires_at > now()")
                    .param(Hashing.sha256Hex(token)).query().listOfRows().stream().findFirst()
                    .orElseThrow(() -> ApiException.badRequest("The reset link is invalid or has expired"));
            jdbc.sql("UPDATE password_reset_token SET used_at = now() WHERE id = ?").param(row.get("id")).update();
            jdbc.sql("UPDATE app_user SET password_hash = ?, password_changed_at = now(), failed_attempts = 0, locked_until = NULL WHERE id = ?")
                    .params(encoder.encode(newPassword), row.get("user_id")).update();
            jdbc.sql("UPDATE user_session SET revoked_at = now() WHERE user_id = ? AND revoked_at IS NULL").param(row.get("user_id")).update();
        }));
    }

    public Map<String, String> beginMfaEnrolment(CurrentUser user) {
        String secret = totp.newSecret();
        jdbc.sql("UPDATE app_user SET mfa_secret_enc = ?, mfa_enabled = false WHERE id = ?")
                .params(encryptor.encrypt(secret), user.userId()).update();
        return Map.of("secret", secret, "otpauthUri", totp.otpauthUri("CampusFlow", user.email(), secret));
    }

    public void confirmMfaEnrolment(CurrentUser user, String code) {
        String enc = jdbc.sql("SELECT mfa_secret_enc FROM app_user WHERE id = ?").param(user.userId()).query(String.class).single();
        if (enc == null || !totp.verify(encryptor.decrypt(enc), code, Instant.now())) throw ApiException.badRequest("The code is not valid");
        jdbc.sql("UPDATE app_user SET mfa_enabled = true WHERE id = ?").param(user.userId()).update();
        audit.record("MFA_ENABLED", "app_user", user.userId(), null, null);
    }

    private void history(UUID userId, UUID inst, String email, boolean ok, String reason, String ip, String ua) {
        jdbc.sql("INSERT INTO login_history (institution_id, user_id, email, success, reason, ip_address, user_agent) VALUES (?,?,?,?,?,?,?)")
                .params(inst, userId, email, ok, reason, ip, truncate(ua)).update();
    }

    private static String truncate(String s) { return s == null ? null : s.length() > 300 ? s.substring(0, 300) : s; }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "The email or password is incorrect.");
    }
}
