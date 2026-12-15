package com.campusflow.auth;

import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.security.Auth;
import com.campusflow.common.security.CurrentUser;
import com.campusflow.common.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    static final String REFRESH_COOKIE = "cf_refresh";

    private final AuthService auth;
    private final CampusFlowProperties props;

    public AuthController(AuthService auth, CampusFlowProperties props) {
        this.auth = auth;
        this.props = props;
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record MfaRequest(@NotBlank String challenge, @NotBlank String code) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {}
    public record ResetRequest(@NotBlank @Email String email) {}
    public record ResetConfirm(@NotBlank String token, @NotBlank String newPassword) {}

    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody LoginRequest body, HttpServletRequest req, HttpServletResponse res) {
        var result = auth.login(body.email(), body.password(), req.getRemoteAddr(), req.getHeader("User-Agent"));
        return respond(result, res);
    }

    @PostMapping("/mfa/verify")
    public Map<String, Object> mfa(@Valid @RequestBody MfaRequest body, HttpServletRequest req, HttpServletResponse res) {
        return respond(auth.verifyMfa(body.challenge(), body.code(), req.getRemoteAddr(), req.getHeader("User-Agent")), res);
    }

    /** Requires the X-Requested-With header as an additional CSRF barrier for the cookie-authenticated call. */
    @PostMapping("/refresh")
    public Map<String, Object> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refresh,
                                       @RequestHeader(name = "X-Requested-With", required = false) String xrw,
                                       HttpServletRequest req, HttpServletResponse res) {
        if (!"CampusFlow".equals(xrw)) throw new ApiException(HttpStatus.FORBIDDEN, "CSRF", "Missing request header");
        return respond(auth.refresh(refresh, req.getRemoteAddr(), req.getHeader("User-Agent")), res);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refresh, HttpServletResponse res) {
        auth.logout(refresh);
        res.addHeader(HttpHeaders.SET_COOKIE, cookie("", 0).toString());
        return Map.of("ok", true);
    }

    @GetMapping("/me")
    public Map<String, Object> me() { return userView(Auth.user()); }

    @GetMapping("/sessions")
    public List<Map<String, Object>> sessions() { return auth.sessions(Auth.user().userId()); }

    @DeleteMapping("/sessions/{id}")
    public Map<String, Object> revoke(@PathVariable UUID id) {
        auth.revokeSession(Auth.user().userId(), id);
        return Map.of("ok", true);
    }

    @PostMapping("/password")
    public Map<String, Object> change(@Valid @RequestBody ChangePasswordRequest body) {
        auth.changePassword(Auth.user().userId(), body.currentPassword(), body.newPassword());
        return Map.of("ok", true);
    }

    @PostMapping("/password-reset/request")
    public Map<String, Object> resetRequest(@Valid @RequestBody ResetRequest body) {
        String token = auth.requestPasswordReset(body.email());
        if (token != null) {
            // Delivered through the notification outbox in production; logged only in demo mode.
            if (props.demo().enabled()) log.info("Demo password reset token for {}: {}", body.email(), token);
        }
        return Map.of("ok", true, "message", "If the account exists, reset instructions have been sent.");
    }

    @PostMapping("/password-reset/confirm")
    public Map<String, Object> resetConfirm(@Valid @RequestBody ResetConfirm body) {
        auth.resetPassword(body.token(), body.newPassword());
        return Map.of("ok", true);
    }

    @PostMapping("/mfa/enrol")
    public Map<String, String> enrol() { return auth.beginMfaEnrolment(Auth.user()); }

    @PostMapping("/mfa/confirm")
    public Map<String, Object> confirm(@RequestBody Map<String, String> body) {
        auth.confirmMfaEnrolment(Auth.user(), body.get("code"));
        return Map.of("ok", true);
    }

    private Map<String, Object> respond(AuthService.LoginResult r, HttpServletResponse res) {
        if (r.mfaRequired()) return Map.of("mfaRequired", true, "challenge", r.mfaChallenge());
        res.addHeader(HttpHeaders.SET_COOKIE, cookie(r.refreshToken(), props.security().refreshTokenTtl().toSeconds()).toString());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("accessToken", r.accessToken());
        out.put("expiresIn", props.security().accessTokenTtl().toSeconds());
        out.put("mustChangePassword", r.mustChangePassword());
        out.put("user", userView(r.user()));
        return out;
    }

    private ResponseCookie cookie(String value, long maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value).httpOnly(true).secure(props.security().secureCookies())
                .sameSite("Strict").path("/api/v1/auth").maxAge(maxAge).build();
    }

    static Map<String, Object> userView(CurrentUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.userId());
        m.put("institutionId", u.institutionId());
        m.put("email", u.email());
        m.put("fullName", u.fullName());
        m.put("roles", u.roles());
        m.put("portal", u.portal());
        m.put("permissions", u.permissions());
        m.put("employeeId", u.employeeId());
        m.put("studentId", u.studentId());
        m.put("guardianId", u.guardianId());
        m.put("campusIds", u.campusIds());
        return m;
    }
}
