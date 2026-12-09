package com.iiuc.ums.shared.web;

import com.iiuc.ums.shared.exception.BusinessException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * Runs an action for a POST-redirect-GET handler and turns the outcome into a flash message:
 * the returned text becomes a green success message, a BusinessException a red error message.
 */
public final class Flash {

    private Flash() {
    }

    public static boolean attempt(RedirectAttributes redirect, Supplier<String> action) {
        try {
            redirect.addFlashAttribute("successMessage", action.get());
            return true;
        } catch (BusinessException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
            return false;
        }
    }
}
