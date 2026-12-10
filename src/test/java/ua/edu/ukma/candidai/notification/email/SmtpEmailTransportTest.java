package ua.edu.ukma.candidai.notification.email;

import jakarta.mail.Address;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import ua.edu.ukma.candidai.notification.config.NotificationProperties;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.DEFAULT_EMAIL;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.DEFAULT_HTML_CONTENT;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.DEFAULT_SUBJECT;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.expectedEmailSendErrorMessage;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.sampleDisabledMailProperties;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.sampleMessagingException;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.sampleMimeMessage;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.sampleNotificationProperties;
import static ua.edu.ukma.candidai.notification.NotificationTestResources.sampleTelegramProperties;

@ExtendWith(MockitoExtension.class)
class SmtpEmailTransportTest {

    @Mock
    private JavaMailSender mailSender;

    private SmtpEmailTransport transport;

    @BeforeEach
    void setUp() {
        transport = new SmtpEmailTransport(mailSender, sampleNotificationProperties());
    }

    @Test
    @DisplayName("sendEmail should construct and send MimeMessage successfully")
    void givenRecipientAndContent_sendEmail_shouldConstructAndSendMimeMessage() {
        MimeMessage mimeMessage = sampleMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        transport.sendEmail(DEFAULT_EMAIL, DEFAULT_SUBJECT, DEFAULT_HTML_CONTENT);

        verify(mailSender).send(mimeMessage);
    }

    @Test
    @DisplayName("sendEmail should wrap MessagingException into MailSendException")
    void givenMessagingException_sendEmail_shouldWrapIntoMailSendException() throws Exception {
        MimeMessage mimeMessage = mock(MimeMessage.class);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(sampleMessagingException())
                .when(mimeMessage).setSubject(DEFAULT_SUBJECT, StandardCharsets.UTF_8.name());

        assertThatThrownBy(() -> transport.sendEmail(DEFAULT_EMAIL, DEFAULT_SUBJECT, DEFAULT_HTML_CONTENT))
                .isInstanceOf(MailSendException.class)
                .hasMessageContaining(expectedEmailSendErrorMessage(DEFAULT_EMAIL))
                .hasCauseInstanceOf(MessagingException.class);
    }

    @Test
    @DisplayName("sendEmail should simulate sending and not call mailSender when mail is disabled")
    void givenMailDisabled_sendEmail_shouldSimulateAndNotCallMailSender() {
        NotificationProperties disabledProperties = new NotificationProperties(
                sampleDisabledMailProperties(),
                sampleTelegramProperties()
        );
        SmtpEmailTransport disabledTransport = new SmtpEmailTransport(mailSender, disabledProperties);

        disabledTransport.sendEmail(DEFAULT_EMAIL, DEFAULT_SUBJECT, DEFAULT_HTML_CONTENT);

        verifyNoInteractions(mailSender);
    }

    @Test
    @DisplayName("sendEmail should set From header to configured SMTP username when JavaMailSenderImpl has username")
    void givenConfiguredUsername_sendEmail_shouldSetFromAddress() throws Exception {
        JavaMailSenderImpl realSender = spy(new JavaMailSenderImpl());
        realSender.setUsername(DEFAULT_EMAIL);
        MimeMessage mimeMessage = sampleMimeMessage();
        when(realSender.createMimeMessage()).thenReturn(mimeMessage);
        doNothing().when(realSender).send(mimeMessage);
        SmtpEmailTransport configuredTransport = new SmtpEmailTransport(realSender, sampleNotificationProperties());

        configuredTransport.sendEmail("recipient@example.com", DEFAULT_SUBJECT, DEFAULT_HTML_CONTENT);

        assertThat(mimeMessage.getFrom())
                .extracting(Address::toString)
                .containsExactly(DEFAULT_EMAIL);
        verify(realSender).send(mimeMessage);
    }
}
