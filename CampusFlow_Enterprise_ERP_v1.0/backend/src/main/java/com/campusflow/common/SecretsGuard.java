package com.campusflow.common;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/** Refuses to run the production profile with development secrets or demo mode. */
@Component
public class SecretsGuard {
    private final CampusFlowProperties props;
    private final Environment env;

    public SecretsGuard(CampusFlowProperties props, Environment env) {
        this.props = props;
        this.env = env;
        check();
    }

    void check() {
        if (!env.acceptsProfiles(Profiles.of("prod"))) return;
        StringBuilder problems = new StringBuilder();
        if (props.security().jwtSecret().startsWith("dev-only")) problems.append("CF_JWT_SECRET ");
        if (props.security().dataEncryptionKey().equals("ZGV2LW9ubHktZGF0YS1rZXktMzItYnl0ZXMtbG9uZyE=")) problems.append("CF_DATA_ENCRYPTION_KEY ");
        if (props.storage().urlSigningSecret().startsWith("dev-only")) problems.append("CF_URL_SIGNING_SECRET ");
        if (props.demo().enabled()) problems.append("CF_DEMO_MODE=true ");
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Refusing to start the prod profile with development settings: " + problems);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void ready() { /* constructor performs the check before the web server accepts traffic */ }
}
