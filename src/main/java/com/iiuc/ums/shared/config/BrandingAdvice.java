package com.iiuc.ums.shared.config;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Exposes {@link Branding} to every Thymeleaf view (error pages included) as {@code ${branding.name}} and so on.
 *
 * <p>Thymeleaf 3.1 does not allow bean references ({@code ${@branding.x}}) inside th:href, th:src and
 * link expressions, so templates read the value from the model instead.
 */
@ControllerAdvice
public class BrandingAdvice {

    private final Branding branding;

    public BrandingAdvice(Branding branding) {
        this.branding = branding;
    }

    @ModelAttribute("branding")
    public Branding branding() {
        return branding;
    }
}
