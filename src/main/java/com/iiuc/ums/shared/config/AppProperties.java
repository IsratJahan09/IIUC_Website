package com.iiuc.ums.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed view of the {@code app.*} block in application.yml.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String name,
        String shortName,
        String systemName,
        String motto,
        String logoUrl,
        Contact contact,
        Security security,
        Setup setup,
        Registration registration,
        StudentId studentId,
        String baseUrl,
        Mail mail,
        Otp otp,
        Storage storage) {

    public AppProperties {
        name = defaultIfBlank(name, "International Islamic University Chittagong");
        shortName = defaultIfBlank(shortName, "IIUC");
        systemName = defaultIfBlank(systemName, "University Management System");
        motto = defaultIfBlank(motto, "");
        logoUrl = defaultIfBlank(logoUrl, "/images/iiuc-logo.png");
        if (contact == null) {
            contact = new Contact(null, null, null, null, null, null, null);
        }
        if (security == null) {
            security = new Security(null, 14);
        }
        if (setup == null) {
            setup = new Setup(null);
        }
        if (registration == null) {
            registration = new Registration(false);
        }
        if (studentId == null) {
            studentId = new StudentId("S");
        }
        baseUrl = defaultIfBlank(baseUrl, "http://localhost:8080");
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        if (mail == null) {
            mail = new Mail(null);
        }
        if (otp == null) {
            otp = new Otp(null);
        }
        if (storage == null) {
            storage = new Storage(null);
        }
    }

    /** Public contact details shown on the homepage, contact page and footer. */
    public record Contact(
            String address,
            String phone,
            String phoneLink,
            String email,
            String academicEmail,
            String website,
            String mapUrl) {
    }

    /**
     * @param rememberMeKey  secret for remember-me tokens (env UMS_REMEMBER_ME_KEY)
     * @param rememberMeDays how long a remember-me login stays valid
     */
    public record Security(String rememberMeKey, int rememberMeDays) {
        public Security {
            if (rememberMeDays <= 0) {
                rememberMeDays = 14;
            }
        }
    }

    /** @param token one-time setup token for creating the first administrator (env UMS_SETUP_TOKEN) */
    public record Setup(String token) {
    }

    /** @param studentAutoApprove true = students are active immediately; false = admin approval first */
    public record Registration(boolean studentAutoApprove) {
    }

    /** @param prefix first characters of every student ID, e.g. "S" in S2600001 */
    public record StudentId(String prefix) {
        public StudentId {
            prefix = defaultIfBlank(prefix, "S");
        }
    }

    /** @param from sender shown in emails, e.g. "IIUC UMS &lt;no-reply@iiuc.ac.bd&gt;" */
    public record Mail(String from) {
        public Mail {
            from = defaultIfBlank(from, "IIUC UMS <no-reply@localhost>");
        }
    }

    /** @param secret key for hashing OTPs and verification tokens (env UMS_OTP_SECRET) */
    public record Otp(String secret) {
    }

    /** @param uploadDir folder for uploaded files, outside the web root */
    public record Storage(String uploadDir) {
        public Storage {
            uploadDir = defaultIfBlank(uploadDir, "./uploads");
        }
    }

    static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
