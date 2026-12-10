package com.iiuc.ums.shared.exception;

import com.iiuc.ums.shared.config.Branding;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;

/**
 * Turns expected application exceptions into friendly pages.
 * Anything unexpected is rendered by Spring Boot as templates/error/500.html, without stack traces.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private final Branding branding;

    public GlobalExceptionHandler(Branding branding) {
        this.branding = branding;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ModelAndView notFound(ResourceNotFoundException ex, HttpServletResponse response) {
        response.setStatus(HttpStatus.NOT_FOUND.value());
        return withBranding(new ModelAndView("error/404"));
    }

    @ExceptionHandler(BusinessException.class)
    public ModelAndView business(BusinessException ex, HttpServletResponse response) {
        response.setStatus(HttpStatus.BAD_REQUEST.value());
        ModelAndView mav = new ModelAndView("error");
        mav.addObject("status", HttpStatus.BAD_REQUEST.value());
        mav.addObject("message", ex.getMessage());
        return withBranding(mav);
    }

    /** Upload larger than spring.servlet.multipart.max-file-size (UMS_MAX_UPLOAD_MB). */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ModelAndView tooLarge(MaxUploadSizeExceededException ex, HttpServletResponse response) {
        response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
        ModelAndView mav = new ModelAndView("error");
        mav.addObject("status", HttpStatus.PAYLOAD_TOO_LARGE.value());
        mav.addObject("message", "The file is too large. Please upload a smaller file (photos up to 2 MB, documents up to 10 MB).");
        return withBranding(mav);
    }

    private ModelAndView withBranding(ModelAndView modelAndView) {
        modelAndView.addObject("branding", branding);
        return modelAndView;
    }
}
