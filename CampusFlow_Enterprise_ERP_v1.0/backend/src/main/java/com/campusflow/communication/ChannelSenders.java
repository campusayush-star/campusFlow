package com.campusflow.communication;

import com.campusflow.common.CampusFlowProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Channel adapters. Email uses SMTP (Mailpit in local Docker = sandbox inbox).
 * SMS, WhatsApp and push are MOCK adapters: they record the message and do
 * not reach any phone. Replace them with provider adapters (e.g. WhatsApp
 * Cloud API, an SMS gateway, FCM) once credentials are configured - see
 * docs/integrations/README.md.
 */
@Configuration
public class ChannelSenders {
    private static final Logger log = LoggerFactory.getLogger(ChannelSenders.class);

    @Bean
    ChannelSender emailSender(ObjectProvider<JavaMailSender> mail, CampusFlowProperties props) {
        return new ChannelSender() {
            public String channel() { return "EMAIL"; }
            public boolean isSandbox() { return !props.mail().enabled(); }
            public String send(Outgoing m) {
                if (!props.mail().enabled() || mail.getIfAvailable() == null) {
                    log.info("[email:log-only] to={} subject={}", m.to(), m.subject());
                    return "LOGGED-" + m.id();
                }
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(props.mail().from());
                msg.setTo(m.to());
                msg.setSubject(m.subject());
                msg.setText(m.body());
                mail.getObject().send(msg);
                return "SMTP-" + m.id();
            }
        };
    }

    @Bean ChannelSender smsSender() { return mock("SMS"); }
    @Bean ChannelSender whatsappSender() { return mock("WHATSAPP"); }
    @Bean ChannelSender pushSender() { return mock("PUSH"); }

    @Bean
    ChannelSender inAppSender() {
        return new ChannelSender() {
            public String channel() { return "IN_APP"; }
            public boolean isSandbox() { return false; }
            public String send(Outgoing m) { return "INAPP-" + m.id(); }   // stored row is the in-app inbox
        };
    }

    private static ChannelSender mock(String channel) {
        return new ChannelSender() {
            public String channel() { return channel; }
            public boolean isSandbox() { return true; }
            public String send(Outgoing m) {
                if (m.to() != null && m.to().endsWith("0000")) throw new IllegalStateException("Mock provider rejected the number (test failure path)");
                log.info("[{}:mock] to={} body={}", channel.toLowerCase(), m.to(), m.body());
                return "MOCK-" + channel + "-" + m.id();
            }
        };
    }
}
