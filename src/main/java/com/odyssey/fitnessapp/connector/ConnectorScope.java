package com.odyssey.fitnessapp.connector;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** What an AI app may be allowed to do. There is deliberately no scope for changing or deleting. */
public enum ConnectorScope {
    /** Workouts, records, routines, splits, the exercise library. Part of every connection. */
    TRAINING_READ("training:read"),
    /** New routines and splits; never changes the existing ones. */
    PLANS_WRITE("plans:write"),
    /** Daily nutrition totals and targets, body weight. Off unless the user ticks it. */
    NUTRITION_READ("nutrition:read");

    private final String value;

    ConnectorScope(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    /** Values that aren't ours (e.g. offline_access) are ignored. */
    static Set<ConnectorScope> parse(Collection<String> values) {
        Set<ConnectorScope> scopes = EnumSet.noneOf(ConnectorScope.class);
        Arrays.stream(values()).filter(s -> values.contains(s.value)).forEach(scopes::add);
        return scopes;
    }

    static String join(Collection<ConnectorScope> scopes) {
        return scopes.stream().sorted().map(ConnectorScope::value).collect(Collectors.joining(" "));
    }
}
