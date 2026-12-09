package com.iiuc.ums.shared.mail;

import com.iiuc.ums.shared.config.AppProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.Locale;

/**
 * Sends HTML emails rendered from templates/email/*.html through Spring Mail (e.g. Gmail SMTP).
 * When MAIL_HOST is not configured, emails are skipped with a log line that contains neither
 * the full address nor the content (OTPs are never logged).
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final SpringTemplateEngine templateEngine;
    private final AppProperties properties;
    private final Environment environment;

    public MailService(ObjectProvider<JavaMailSender> mailSender, SpringTemplateEngine templateEngine,
                       AppProperties properties, Environment environment) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.properties = properties;
        this.environment = environment;
    }

    public boolean isEnabled() {
        String host = environment.getProperty("spring.mail.host");
        return host != null && !host.isBlank() && mailSender.getIfAvailable() != null;
    }

    public void send(EmailMessage message) {
        if (!isEnabled()) {
            log.info("Email sending disabled (MAIL_HOST not set): skipped '{}' to {}", message.subject(),
                    mask(message.to()));
            return;
        }
        try {
            JavaMailSender sender = mailSender.getObject();
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
            helper.setFrom(properties.mail().from());
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            Context context = new Context(Locale.ENGLISH);
            context.setVariables(message.variables());
            context.setVariable("baseUrl", properties.baseUrl());
            context.setVariable("universityName", properties.name());
            context.setVariable("subject", message.subject());
            helper.setText(templateEngine.process("email/" + message.template(), context), true);
            sender.send(mime);
        } catch (MessagingException | MailException ex) {
            log.warn("Could not send email '{}' to {}: {}", message.subject(), mask(message.to()), ex.getMessage());
        }
    }

    /** "rahim@iiuc.ac.bd" -> "r***@iiuc.ac.bd" */
    static String mask(String email) {
        if (email == null || !email.contains("@")) {
            return "***";
        }
        int at = email.indexOf('@');
        return email.charAt(0) + "***" + email.substring(at);
    }
}
