package dev.bugassist.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Sends emails (OTP codes) when SMTP is configured, and otherwise logs them to
 * the console — so the full verification / 2FA flow works out of the box in
 * development with no mail server. Enable real delivery with
 * {@code bugassist.mail.enabled=true} plus the standard {@code spring.mail.*}
 * settings.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final boolean enabled;
    private final String from;

    public MailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                       @Value("${bugassist.mail.enabled:false}") boolean enabled,
                       @Value("${bugassist.mail.from:no-reply@bugassist.dev}") String from) {
        this.mailSenderProvider = mailSenderProvider;
        this.enabled = enabled;
        this.from = from;
    }

    /** True when we are actually delivering email (so the OTP is NOT echoed to the client). */
    public boolean isRealDelivery() {
        return enabled && mailSenderProvider.getIfAvailable() != null;
    }

    /** Send, or log in dev mode. Never throws — a mail failure must not break auth. */
    public void send(String to, String subject, String body) {
        if (isRealDelivery()) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(from);
                msg.setTo(to);
                msg.setSubject(subject);
                msg.setText(body);
                mailSenderProvider.getObject().send(msg);
                return;
            } catch (Exception e) {
                log.warn("Email send failed ({}), falling back to console.", e.getMessage());
            }
        }
        log.info("\n===== DEV EMAIL (no SMTP configured) =====\nTo: {}\nSubject: {}\n{}\n=========================================", to, subject, body);
    }
}
