package com.campusflow.common.security;

import com.campusflow.common.CampusFlowProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class JwtTokenService {

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final CampusFlowProperties props;

    public JwtTokenService(CampusFlowProperties props) {
        this.props = props;
        byte[] secret = props.security().jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException("campusflow.security.jwt-secret must be at least 32 bytes");
        }
        SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder d = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        d.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.security().issuer()));
        this.decoder = d;
    }

    public JwtDecoder decoder() { return decoder; }

    public String issue(CurrentUser u) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(props.security().issuer())
                .subject(u.userId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.security().accessTokenTtl()))
                .id(UUID.randomUUID().toString())
                .claim("email", u.email())
                .claim("name", u.fullName())
                .claim("roles", u.roles())
                .claim("perms", u.permissions().entrySet().stream().map(e -> e.getKey() + ":" + e.getValue().name()).sorted().toList())
                .claim("campuses", u.campusIds().stream().map(UUID::toString).toList())
                .claim("portal", u.portal());
        if (u.institutionId() != null) claims.claim("inst", u.institutionId().toString());
        if (u.employeeId() != null) claims.claim("emp", u.employeeId().toString());
        if (u.studentId() != null) claims.claim("stu", u.studentId().toString());
        if (u.guardianId() != null) claims.claim("grd", u.guardianId().toString());
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    public CampusFlowAuthentication toAuthentication(Jwt jwt) {
        Map<String, AccessScope> perms = new LinkedHashMap<>();
        List<String> raw = Optional.ofNullable(jwt.getClaimAsStringList("perms")).orElse(List.of());
        for (String p : raw) {
            int idx = p.lastIndexOf(':');
            perms.put(p.substring(0, idx), AccessScope.valueOf(p.substring(idx + 1)));
        }
        CurrentUser user = new CurrentUser(
                UUID.fromString(jwt.getSubject()),
                uuid(jwt.getClaimAsString("inst")),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"),
                Optional.ofNullable(jwt.getClaimAsStringList("roles")).orElse(List.of()),
                Collections.unmodifiableMap(perms),
                Optional.ofNullable(jwt.getClaimAsStringList("campuses")).orElse(List.of()).stream().map(UUID::fromString).collect(Collectors.toUnmodifiableSet()),
                uuid(jwt.getClaimAsString("emp")),
                uuid(jwt.getClaimAsString("stu")),
                uuid(jwt.getClaimAsString("grd")),
                jwt.getClaimAsString("portal"));
        var authorities = perms.keySet().stream().map(SimpleGrantedAuthority::new).collect(Collectors.toList());
        user.roles().forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
        return new CampusFlowAuthentication(user, jwt, authorities);
    }

    private static UUID uuid(String v) { return v == null ? null : UUID.fromString(v); }
}
