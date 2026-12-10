package com.odyssey.fitnessapp.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Who may create an account. The server is reachable from the internet and every account can
 * spend money (AI meal scans) and disk (progress photos), so sign-up is closed unless the email is
 * listed in {@code app.auth.registration-allowlist} (comma-separated, case-insensitive).
 * {@code *} opens it to everyone (local development and tests only); empty closes it completely.
 */
@Component
public class RegistrationPolicy {

    private static final String OPEN = "*";

    private final boolean open;
    private final Set<String> allowed;

    public RegistrationPolicy(@Value("${app.auth.registration-allowlist:}") String allowlist) {
        Set<String> entries = Arrays.stream(allowlist.split(","))
                .map(RegistrationPolicy::normalize)
                .filter(entry -> !entry.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        this.open = entries.contains(OPEN);
        this.allowed = entries;
    }

    public boolean mayRegister(String email) {
        return open || allowed.contains(normalize(email));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
