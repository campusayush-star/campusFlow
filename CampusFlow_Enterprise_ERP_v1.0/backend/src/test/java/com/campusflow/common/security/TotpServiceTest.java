package com.campusflow.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TotpServiceTest {
    final TotpService totp = new TotpService();
    // RFC 6238 appendix B SHA-1 seed "12345678901234567890"
    final String rfcSecret = TotpService.base32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    @Test
    void matchesRfc6238Vectors() {
        assertThat(rfcSecret).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(totp.code(rfcSecret, 59 / 30)).isEqualTo("287082");
        assertThat(totp.code(rfcSecret, 1111111109L / 30)).isEqualTo("081804");
        assertThat(totp.code(rfcSecret, 2000000000L / 30)).isEqualTo("279037");
    }

    @Test
    void verifyAllowsOneStepOfClockDriftOnly() {
        Instant now = Instant.ofEpochSecond(1_700_000_000L);
        long step = now.getEpochSecond() / 30;
        assertThat(totp.verify(rfcSecret, totp.code(rfcSecret, step), now)).isTrue();
        assertThat(totp.verify(rfcSecret, totp.code(rfcSecret, step - 1), now)).isTrue();
        assertThat(totp.verify(rfcSecret, totp.code(rfcSecret, step + 3), now)).isFalse();
        assertThat(totp.verify(rfcSecret, "12a456", now)).isFalse();
        assertThat(totp.verify(rfcSecret, null, now)).isFalse();
    }

    @Test
    void newSecretsRoundTripThroughBase32() {
        String s = totp.newSecret();
        assertThat(TotpService.base32(TotpService.unbase32(s))).isEqualTo(s);
        assertThat(totp.otpauthUri("CampusFlow", "user@example.test", s)).startsWith("otpauth://totp/").contains("secret=" + s);
    }
}
