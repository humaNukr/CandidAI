package ua.edu.ukma.candidai.notification.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import ua.edu.ukma.candidai.notification.config.NotificationProperties;

import java.nio.charset.StandardCharsets;

@Component
@Slf4j
public class SmtpEmailTransport implements EmailTransport {

    private final JavaMailSender mailSender;
    private final NotificationProperties properties;

    @Autowired
    public SmtpEmailTransport(
            // Optional injection lets the app start in dev/test profiles without an SMTP bean.
            @Autowired(required = false) JavaMailSender mailSender,
            NotificationProperties properties
    ) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void sendEmail(String to, String subject, String htmlContent) {
        // Simulate delivery in logs when mail is disabled so local dev needs no SMTP server.
        if (!properties.mail().enabled()) {
            log.info("[EMAIL-DEV] Mail is disabled (notification.mail.enabled=false). "
                    + "Simulated email to: {} | Subject: {}", to, subject);
            return;
        }

        // Skip silently instead of crashing when mail is enabled without a configured JavaMailSender.
        if (mailSender == null) {
            log.warn("JavaMailSender is not configured. Email to {} could not be sent.", to);
            return;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name()
            );
            if (mailSender instanceof JavaMailSenderImpl senderImpl
                    && senderImpl.getUsername() != null
                    && !senderImpl.getUsername().isBlank()) {
                helper.setFrom(senderImpl.getUsername());
            }
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);
            mailSender.send(mimeMessage);
            log.debug("Sent MIME email to {}", to);
        } catch (MessagingException e) {
            // Translate checked MessagingException to unchecked MailSendException for uniform dispatcher handling.
            throw new MailSendException("Failed to construct or send email to " + to, e);
        }
    }
}
