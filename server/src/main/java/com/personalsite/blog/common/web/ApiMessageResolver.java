package com.personalsite.blog.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Resolves i18n messages. Chinese is the default; English and Japanese resources are reserved
 * and selected only when the client explicitly asks for them via Accept-Language.
 */
@Component
public class ApiMessageResolver {

    private final MessageSource messageSource;

    public ApiMessageResolver(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public String resolve(String messageKey, HttpServletRequest request) {
        Locale locale = resolveLocale(request);
        return messageSource.getMessage(messageKey, null, messageKey, locale);
    }

    private static Locale resolveLocale(HttpServletRequest request) {
        if (request == null) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        String header = request.getHeader(HttpHeaders.ACCEPT_LANGUAGE);
        if (header == null || header.isBlank()) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        for (String part : header.split(",")) {
            String tag = part.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
            if (tag.isEmpty() || "*".equals(tag)) {
                continue;
            }
            if (tag.startsWith("zh")) {
                return Locale.SIMPLIFIED_CHINESE;
            }
            if (tag.startsWith("en")) {
                return Locale.ENGLISH;
            }
            if (tag.startsWith("ja")) {
                return Locale.JAPANESE;
            }
        }
        return Locale.SIMPLIFIED_CHINESE;
    }
}
