package com.cognora.platform.agent.task;

import java.util.Set;

/**
 * Agent kinds stored in the task center and understood by the runtimes.
 */
public final class AgentTaskTypes {

    public static final String ENTERPRISE = "ENTERPRISE";
    public static final String WORKFLOW = "WORKFLOW";
    public static final String BROWSER = "BROWSER";

    public static final Set<String> ALL = Set.of(ENTERPRISE, WORKFLOW, BROWSER);

    private AgentTaskTypes() {
    }
}
