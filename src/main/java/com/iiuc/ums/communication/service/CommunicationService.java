package com.iiuc.ums.communication.service;

import com.iiuc.ums.communication.dto.CalendarForm;
import com.iiuc.ums.communication.dto.ContactForm;
import com.iiuc.ums.communication.dto.NoticeForm;
import com.iiuc.ums.communication.dto.TicketForm;
import com.iiuc.ums.communication.entity.CalendarEvent;
import com.iiuc.ums.communication.entity.ContactMessage;
import com.iiuc.ums.communication.entity.Notice;
import com.iiuc.ums.communication.entity.NoticeAudience;
import com.iiuc.ums.communication.entity.SupportTicket;
import com.iiuc.ums.communication.entity.TicketMessage;
import com.iiuc.ums.communication.entity.TicketStatus;
import com.iiuc.ums.communication.repository.CalendarEventRepository;
import com.iiuc.ums.communication.repository.ContactMessageRepository;
import com.iiuc.ums.communication.repository.NoticeRepository;
import com.iiuc.ums.communication.repository.SupportTicketRepository;
import com.iiuc.ums.communication.repository.TicketMessageRepository;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.security.RateLimiter;
import com.iiuc.ums.shared.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * University notices, academic calendar, support tickets, the public contact form and the
 * staff / instructor directory.
 */
@Service
@Transactional(readOnly = true)
public class CommunicationService {

    public static final List<String> TICKET_CATEGORIES = List.of("Academic", "Registration", "Finance", "Account / login",
            "Technical", "Other");

    private final NoticeRepository notices;
    private final CalendarEventRepository calendar;
    private final SupportTicketRepository tickets;
    private final TicketMessageRepository ticketMessages;
    private final ContactMessageRepository contactMessages;
    private final UserRepository users;
    private final NotificationService notifications;
    private final RateLimiter rateLimiter;
    private final AuditService audit;
    private final Clock clock;

    public CommunicationService(NoticeRepository notices, CalendarEventRepository calendar, SupportTicketRepository tickets,
                                TicketMessageRepository ticketMessages, ContactMessageRepository contactMessages,
                                UserRepository users, NotificationService notifications, RateLimiter rateLimiter,
                                AuditService audit, Clock clock) {
        this.notices = notices;
        this.calendar = calendar;
        this.tickets = tickets;
        this.ticketMessages = ticketMessages;
        this.contactMessages = contactMessages;
        this.users = users;
        this.notifications = notifications;
        this.rateLimiter = rateLimiter;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ notices

    /** Audiences a role may see: everyone sees PUBLIC and ALL, plus their own role. */
    public static Set<NoticeAudience> audiencesFor(Role role) {
        EnumSet<NoticeAudience> set = EnumSet.of(NoticeAudience.PUBLIC, NoticeAudience.ALL);
        switch (role) {
            case STUDENT -> set.add(NoticeAudience.STUDENT);
            case INSTRUCTOR -> set.add(NoticeAudience.INSTRUCTOR);
            case STAFF -> set.add(NoticeAudience.STAFF);
            case ADMIN -> set.addAll(EnumSet.allOf(NoticeAudience.class));
        }
        return set;
    }

    public List<Notice> latestNoticesFor(Role role) {
        return notices.findTop5ByPublishedTrueAndAudienceInOrderByCreatedAtDesc(audiencesFor(role));
    }

    public List<Notice> noticesFor(Role role) {
        return notices.findByPublishedTrueAndAudienceInOrderByCreatedAtDesc(audiencesFor(role));
    }

    public List<Notice> publicNotices() {
        return notices.findTop5ByPublishedTrueAndAudienceInOrderByCreatedAtDesc(Set.of(NoticeAudience.PUBLIC));
    }

    public List<Notice> allNotices() {
        return notices.findAllByOrderByCreatedAtDesc();
    }

    public Notice notice(Long id) {
        return notices.findById(id).orElseThrow(() -> new ResourceNotFoundException("Notice not found"));
    }

    @Transactional
    public Notice saveNotice(Long id, NoticeForm f, Long adminId) {
        Notice n = id == null ? new Notice() : notice(id);
        boolean wasPublished = n.isPublished();
        n.setTitle(f.getTitle().trim());
        n.setBody(f.getBody().trim());
        n.setCategory(f.getCategory().trim());
        n.setAudience(f.getAudience());
        n.setPublished(f.isPublished());
        if (id == null) {
            n.setPostedBy(adminId);
        }
        Notice saved = notices.save(n);
        audit.record(id == null ? "CREATE_NOTICE" : "UPDATE_NOTICE", "NOTICE", saved.getId(), saved.getTitle());
        if (saved.isPublished() && !wasPublished) {
            notifyAudience(saved);
        }
        return saved;
    }

    @Transactional
    public void deleteNotice(Long id) {
        Notice n = notice(id);
        notices.delete(n);
        audit.record("DELETE_NOTICE", "NOTICE", id, n.getTitle());
    }

    private void notifyAudience(Notice n) {
        List<User> recipients = switch (n.getAudience()) {
            case STUDENT -> users.findByRoleAndStatus(Role.STUDENT, AccountStatus.ACTIVE);
            case INSTRUCTOR -> users.findByRoleAndStatus(Role.INSTRUCTOR, AccountStatus.ACTIVE);
            case STAFF -> users.findByRoleAndStatus(Role.STAFF, AccountStatus.ACTIVE);
            case PUBLIC, ALL -> users.findByRoleInAndStatusOrderByFullNameAsc(
                    EnumSet.of(Role.STUDENT, Role.INSTRUCTOR, Role.STAFF), AccountStatus.ACTIVE);
        };
        notifications.notifyAll(recipients.stream().map(User::getId).toList(), "Announcement: " + n.getTitle(), n.getCategory(), "/notices");
    }

    // ------------------------------------------------------------------ academic calendar

    public List<CalendarEvent> calendar() {
        return calendar.findAllByOrderByStartDateAsc();
    }

    public List<CalendarEvent> upcomingEvents() {
        return calendar.findTop5ByEndDateGreaterThanEqualOrderByStartDateAsc(LocalDate.now(clock));
    }

    @Transactional
    public void saveEvent(Long id, CalendarForm f) {
        if (f.getEndDate().isBefore(f.getStartDate())) {
            throw new BusinessException("The end date cannot be before the start date.");
        }
        CalendarEvent e = id == null ? new CalendarEvent()
                : calendar.findById(id).orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        e.setTitle(f.getTitle().trim());
        e.setStartDate(f.getStartDate());
        e.setEndDate(f.getEndDate());
        e.setCategory(f.getCategory().trim());
        e.setDescription(f.getDescription() == null || f.getDescription().isBlank() ? null : f.getDescription().trim());
        calendar.save(e);
        audit.record(id == null ? "CREATE_EVENT" : "UPDATE_EVENT", "CALENDAR", e.getId(), e.getTitle());
    }

    @Transactional
    public void deleteEvent(Long id) {
        CalendarEvent e = calendar.findById(id).orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        calendar.delete(e);
        audit.record("DELETE_EVENT", "CALENDAR", id, e.getTitle());
    }

    // ------------------------------------------------------------------ support tickets

    public static boolean isSupportStaff(UserPrincipal user) {
        return user.getRole() == Role.ADMIN || user.getRole() == Role.STAFF;
    }

    public List<SupportTicket> ticketsOf(Long userId) {
        return tickets.findByCreatedByIdOrderByUpdatedAtDesc(userId);
    }

    public List<SupportTicket> openTickets() {
        return tickets.findByStatusInOrderByUpdatedAtDesc(EnumSet.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS));
    }

    public List<SupportTicket> allTickets() {
        return tickets.findAllByOrderByUpdatedAtDesc();
    }

    public long openTicketCount() {
        return tickets.countByStatusIn(EnumSet.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS));
    }

    /** The ticket, if the user created it or is support staff. */
    public SupportTicket ticket(Long id, UserPrincipal user) {
        return tickets.findById(id)
                .filter(t -> isSupportStaff(user) || t.getCreatedBy().getId().equals(user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found"));
    }

    public List<TicketMessage> messagesOf(Long ticketId) {
        return ticketMessages.findByTicketIdOrderByCreatedAtAsc(ticketId);
    }

    @Transactional
    public SupportTicket openTicket(UserPrincipal user, TicketForm f) {
        if (!TICKET_CATEGORIES.contains(f.getCategory())) {
            throw new BusinessException("Choose a category.");
        }
        User creator = users.findById(user.getId()).orElseThrow();
        SupportTicket t = new SupportTicket();
        t.setTicketNo("T-" + System.currentTimeMillis() % 100_000_000);
        t.setCreatedBy(creator);
        t.setCategory(f.getCategory());
        t.setSubject(f.getSubject().trim());
        t.setStatus(TicketStatus.OPEN);
        SupportTicket saved = tickets.save(t);
        saved.setTicketNo("T-" + String.format("%06d", saved.getId()));
        addMessage(saved, creator, f.getMessage());
        audit.record("OPEN_TICKET", "TICKET", saved.getId(), saved.getSubject());
        notifications.notifyAll(users.findByRoleInAndStatusOrderByFullNameAsc(EnumSet.of(Role.STAFF, Role.ADMIN), AccountStatus.ACTIVE)
                        .stream().map(User::getId).toList(),
                "New support request " + saved.getTicketNo(), saved.getSubject(), "/support/" + saved.getId());
        return saved;
    }

    @Transactional
    public void reply(Long ticketId, UserPrincipal user, String body) {
        if (body == null || body.isBlank() || body.length() > 4000) {
            throw new BusinessException("Write a message (up to 4000 characters).");
        }
        SupportTicket t = ticket(ticketId, user);
        if (t.getStatus() == TicketStatus.CLOSED) {
            throw new BusinessException("This ticket is closed. Please open a new one.");
        }
        User author = users.findById(user.getId()).orElseThrow();
        addMessage(t, author, body);
        if (isSupportStaff(user) && !t.getCreatedBy().getId().equals(user.getId())) {
            if (t.getStatus() == TicketStatus.OPEN) {
                t.setStatus(TicketStatus.IN_PROGRESS);
            }
            if (t.getAssignedTo() == null) {
                t.setAssignedTo(author);
            }
            notifications.notify(t.getCreatedBy().getId(), "Reply to " + t.getTicketNo(), t.getSubject(), "/support/" + t.getId());
        } else if (t.getStatus() == TicketStatus.RESOLVED) {
            t.setStatus(TicketStatus.OPEN); // the requester answered again
        }
    }

    @Transactional
    public void changeStatus(Long ticketId, UserPrincipal user, TicketStatus status) {
        SupportTicket t = ticket(ticketId, user);
        boolean owner = t.getCreatedBy().getId().equals(user.getId());
        if (!isSupportStaff(user) && !(owner && status == TicketStatus.CLOSED)) {
            throw new BusinessException("You can only close your own ticket.");
        }
        t.setStatus(status);
        audit.record("TICKET_" + status.name(), "TICKET", ticketId, null);
        if (!owner) {
            notifications.notify(t.getCreatedBy().getId(), t.getTicketNo() + " is now " + status.name().replace('_', ' ').toLowerCase(),
                    t.getSubject(), "/support/" + t.getId());
        }
    }

    private void addMessage(SupportTicket t, User author, String body) {
        TicketMessage m = new TicketMessage();
        m.setTicket(t);
        m.setAuthor(author);
        m.setBody(body.trim());
        ticketMessages.save(m);
    }

    // ------------------------------------------------------------------ public contact form

    /** Returns false when the sender's IP has sent too many messages (5 per hour). */
    @Transactional
    public boolean submitContact(ContactForm f, String clientIp) {
        if (!rateLimiter.tryAcquire("contact-ip:" + clientIp, 5, Duration.ofHours(1))) {
            return false;
        }
        ContactMessage m = new ContactMessage();
        m.setName(f.getName().trim());
        m.setEmail(f.getEmail().trim());
        m.setSubject(f.getSubject().trim());
        m.setMessage(f.getMessage().trim());
        contactMessages.save(m);
        return true;
    }

    public List<ContactMessage> contactMessages() {
        return contactMessages.findAllByOrderByHandledAscCreatedAtDesc();
    }

    public long unhandledContactCount() {
        return contactMessages.countByHandledFalse();
    }

    @Transactional
    public void markContactHandled(Long id) {
        ContactMessage m = contactMessages.findById(id).orElseThrow(() -> new ResourceNotFoundException("Message not found"));
        m.setHandled(true);
        audit.record("HANDLE_CONTACT_MESSAGE", "CONTACT", id, null);
    }

    // ------------------------------------------------------------------ directory

    /** Active instructors and staff (name, designation, department, email) - visible to signed-in users. */
    public List<User> directory() {
        return users.findByRoleInAndStatusOrderByFullNameAsc(EnumSet.of(Role.INSTRUCTOR, Role.STAFF), AccountStatus.ACTIVE);
    }
}
