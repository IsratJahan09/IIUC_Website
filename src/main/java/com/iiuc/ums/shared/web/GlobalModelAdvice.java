package com.iiuc.ums.shared.web;

import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.shared.security.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Adds the unread-notification count (bell badge) to every page of a signed-in user. */
@ControllerAdvice
public class GlobalModelAdvice {

    private final NotificationService notifications;

    public GlobalModelAdvice(NotificationService notifications) {
        this.notifications = notifications;
    }

    @ModelAttribute("unreadNotifications")
    public long unreadNotifications() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal user) {
            return notifications.unreadCount(user.getId());
        }
        return 0;
    }
}
