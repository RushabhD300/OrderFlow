package com.example.ecommerceApplication.controller;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.support.RequestContextUtils;

import com.example.ecommerceApplication.exception.BusinessException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * For the JSP pages: turn expected failures into a flash "error" message and send the user
 * back to the page they came from, instead of showing a stack trace.
 */
@ControllerAdvice(basePackageClasses = WebExceptionHandler.class)
public class WebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(WebExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public String handleBusiness(BusinessException e, HttpServletRequest request) {
        return backWithError(request, e.getMessage());
    }

    @ExceptionHandler(BindException.class)
    public String handleValidation(BindException e, HttpServletRequest request) {
        FieldError error = e.getFieldError();
        String message = error != null ? error.getField() + " " + error.getDefaultMessage() : "Invalid input";
        return backWithError(request, message);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public String handleTypeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        return backWithError(request, "Invalid value for " + e.getName());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public String handleConcurrentUpdate(HttpServletRequest request) {
        return backWithError(request, "Someone else changed this at the same time. Please review and try again.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public String handleConflict(DataIntegrityViolationException e, HttpServletRequest request) {
        log.warn("Data integrity violation on {}: {}", request.getRequestURI(), e.getMostSpecificCause().getMessage());
        return backWithError(request, "That change conflicts with existing data. Please try again.");
    }

    private static String backWithError(HttpServletRequest request, String message) {
        RequestContextUtils.getOutputFlashMap(request).put("error", message);
        return "redirect:" + sameSiteReferer(request);
    }

    // Only follow the Referer back into this application, never to another host
    private static String sameSiteReferer(HttpServletRequest request) {
        String referer = request.getHeader("Referer");
        if (referer != null) {
            try {
                URI uri = URI.create(referer);
                if (request.getServerName().equalsIgnoreCase(uri.getHost()) && uri.getRawPath() != null) {
                    return uri.getRawPath() + (uri.getRawQuery() != null ? "?" + uri.getRawQuery() : "");
                }
            } catch (IllegalArgumentException ignored) {
                // malformed header: fall through to the home page
            }
        }
        return "/";
    }
}
