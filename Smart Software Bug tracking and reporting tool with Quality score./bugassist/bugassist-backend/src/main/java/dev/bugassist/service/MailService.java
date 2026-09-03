package dev.bugassist.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

// Optional (stretch): email notifications - also the delivery arm of my Extra OTP/2FA.
// sends OTP emails when SMTP's configured, otherwise just logs them to console so
// verification/2FA still works locally with no mail server set up. handy - I can test
// the whole flow on my laptop with no real mail server.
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

    // true if we're actually sending real emails - used to decide whether to echo the OTP back
    public boolean isRealDelivery() {
        return enabled && mailSenderProvider.getIfAvailable() != null;
    }

    // sends the email, or just logs it in dev - never throws since auth shouldn't break over this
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
