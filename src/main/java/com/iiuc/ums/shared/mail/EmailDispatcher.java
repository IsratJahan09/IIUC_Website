package com.iiuc.ums.shared.mail;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Delivers {@link EmailMessage} events in the background AFTER the database transaction commits,
 * so a slow or failing mail server never blocks or rolls back the user's action.
 */
@Component
public class EmailDispatcher {

    private final MailService mailService;

    public EmailDispatcher(MailService mailService) {
        this.mailService = mailService;
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void onEmail(EmailMessage message) {
        mailService.send(message);
    }
}
