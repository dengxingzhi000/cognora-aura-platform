package com.cognora.platform.agent.task;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Task-center statuses and the runtime vocabulary they normalize from.
 */
public final class AgentTaskStatuses {

    public static final String RUNNING = "RUNNING";
    public static final String PENDING = "PENDING";
    public static final String WAITING_APPROVAL = "WAITING_APPROVAL";
    public static final String APPROVED = "APPROVED";
    public static final String COMPLETED = "COMPLETED";
    public static final String FAILED = "FAILED";
    public static final String CANCELLED = "CANCELLED";

    public static final Set<String> ALL = Set.of(
            RUNNING, PENDING, WAITING_APPROVAL, APPROVED, COMPLETED, FAILED, CANCELLED);

    /** Statuses the browser runtime can report through its task API. */
    public static final Set<String> BROWSER = Set.of(
            PENDING, RUNNING, WAITING_APPROVAL, COMPLETED, FAILED, CANCELLED);

    /** Non-terminal enterprise statuses worth refreshing from the runtime on read. */
    public static final List<String> REFRESHABLE_ENTERPRISE = List.of(RUNNING, WAITING_APPROVAL, APPROVED);

    private AgentTaskStatuses() {
    }

    /**
     * Maps the runtimes' vocabulary onto the task-center status set. An unknown value becomes
     * FAILED instead of being stored verbatim.
     */
    public static String normalize(String value) {
        String status = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        return switch (status) {
            case "DONE", "SUCCEEDED", "OK" -> COMPLETED;
            case "PAUSED", "AWAITING_APPROVAL" -> WAITING_APPROVAL;
            case "QUEUED" -> PENDING;
            default -> ALL.contains(status) ? status : FAILED;
        };
    }
}
