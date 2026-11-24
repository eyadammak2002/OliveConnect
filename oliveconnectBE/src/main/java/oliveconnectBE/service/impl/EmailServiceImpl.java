package oliveconnectBE.service.impl;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import oliveconnectBE.service.interfaces.EmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

@Service
public class EmailServiceImpl implements EmailService {

    private final JavaMailSender mailSender;
    private final String senderAddress;
    private final String smtpPassword;

    public EmailServiceImpl(JavaMailSender mailSender,
                            @Value("${spring.mail.username}") String senderAddress,
                            @Value("${spring.mail.password}") String smtpPassword) {
        this.mailSender = mailSender;
        this.senderAddress = senderAddress;
        this.smtpPassword = smtpPassword;
    }

    @Override
    public void sendInvitation(String recipient, String fullName, String invitationUrl) {
        if (senderAddress.isBlank() || smtpPassword.isBlank()) {
            throw new MailSendException("MAIL_USERNAME et MAIL_PASSWORD doivent être configurés pour Gmail SMTP");
        }

        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(senderAddress);
            helper.setTo(recipient);
            helper.setSubject("Invitation à rejoindre OliveConnect");

            String plainText = """
                    Bonjour %s,

                    Vous avez été invité(e) à rejoindre OliveConnect.
                    Choisissez votre mot de passe dans les prochaines 24 heures en ouvrant ce lien :

                    %s

                    Si vous n'attendiez pas cette invitation, vous pouvez ignorer ce message.
                    """.formatted(fullName, invitationUrl);
            String htmlText = """
                    <p>Bonjour %s,</p>
                    <p>Vous avez été invité(e) à rejoindre OliveConnect.</p>
                    <p>Choisissez votre mot de passe dans les prochaines 24 heures :</p>
                    <p><a href="%s">Accepter l'invitation</a></p>
                    <p>Si vous n'attendiez pas cette invitation, vous pouvez ignorer ce message.</p>
                    """.formatted(HtmlUtils.htmlEscape(fullName), HtmlUtils.htmlEscape(invitationUrl));
            helper.setText(plainText, htmlText);
        } catch (MessagingException ex) {
            throw new MailSendException("Impossible de préparer l'e-mail d'invitation", ex);
        }
        mailSender.send(message);
    }
}
