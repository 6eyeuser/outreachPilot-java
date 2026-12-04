package com.outreachpilot.model;

import java.util.Arrays;
import java.util.List;

/** The one table of allowed transitions. Illegal moves are refused with 409. */
public enum Stage {
    NEW("new", "New", List.of("contacted", "suppressed", "lost")),
    CONTACTED("contacted", "Contacted", List.of("replied", "lost", "suppressed")),
    REPLIED("replied", "Replied", List.of("meeting", "lost", "suppressed", "contacted")),
    MEETING("meeting", "Meeting", List.of("won", "lost", "suppressed")),
    WON("won", "Won", List.of()),
    LOST("lost", "Lost", List.of("contacted")),
    SUPPRESSED("suppressed", "Suppressed", List.of());

    private final String value;
    private final String label;
    private final List<String> next;

    Stage(String value, String label, List<String> next) {
        this.value = value;
        this.label = label;
        this.next = next;
    }

    public String value() {
        return value;
    }

    public String label() {
        return label;
    }

    public List<String> next() {
        return next;
    }

    public static boolean isStage(String value) {
        return Arrays.stream(values()).anyMatch(s -> s.value.equals(value));
    }

    public static boolean canMove(String from, String to) {
        return Arrays.stream(values())
                .filter(s -> s.value.equals(from))
                .findFirst()
                .map(s -> s.next.contains(to))
                .orElse(false);
    }
}
