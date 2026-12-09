package com.iiuc.ums.shared.config;

import org.springframework.stereotype.Component;

import java.time.Year;

/**
 * Makes branding and contact details available to every Thymeleaf template,
 * including error pages, as {@code ${branding.name}}, {@code ${branding.email}} and so on (see BrandingAdvice).
 */
@Component("branding")
public class Branding {

    public static final String FALLBACK_LOGO = "/images/logo-placeholder.svg";

    private final AppProperties properties;

    public Branding(AppProperties properties) {
        this.properties = properties;
    }

    public String getName() {
        return properties.name();
    }

    public String getShortName() {
        return properties.shortName();
    }

    public String getSystemName() {
        return properties.systemName();
    }

    public String getMotto() {
        return properties.motto();
    }

    public String getLogoUrl() {
        return properties.logoUrl();
    }

    public String getFallbackLogo() {
        return FALLBACK_LOGO;
    }

    public String getAddress() {
        return properties.contact().address();
    }

    public String getPhone() {
        return properties.contact().phone();
    }

    public String getPhoneLink() {
        return properties.contact().phoneLink();
    }

    public String getEmail() {
        return properties.contact().email();
    }

    public String getAcademicEmail() {
        return properties.contact().academicEmail();
    }

    public String getWebsite() {
        return properties.contact().website();
    }

    public String getMapUrl() {
        return properties.contact().mapUrl();
    }

    /** Whether students are activated (and get their ID) immediately at registration. */
    public boolean isStudentAutoApprove() {
        return properties.registration().studentAutoApprove();
    }

    public int getCurrentYear() {
        return Year.now().getValue();
    }
}
