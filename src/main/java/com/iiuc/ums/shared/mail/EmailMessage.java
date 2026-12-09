package com.iiuc.ums.shared.mail;

import java.util.Map;

/**
 * An email to send. Published as a Spring event and delivered after the surrounding
 * transaction commits (see EmailDispatcher). Never log the variables: they may hold an OTP.
 *
 * @param template name of a template in templates/email/ (without .html)
 */
public record EmailMessage(String to, String subject, String template, Map<String, Object> variables) {

    public EmailMessage {
        variables = variables == null ? Map.of() : Map.copyOf(variables);
    }

    @Override
    public String toString() {
        return "EmailMessage{subject=" + subject + ", template=" + template + "}"; // no recipient data, no variables
    }
}
