package com.cognora.platform.agent.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OpsActionRequest(
        @NotBlank @Pattern(regexp = "START|STOP|RESTART|DEPLOY_IMAGE|ROLLBACK") String action,
        @Pattern(regexp = "minimal|agent") String profile,
        @Size(max = 32) List<@Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String> services,
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String service,
        @Pattern(regexp = "[A-Za-z0-9._/:@-]{1,512}") String image,
        boolean apply
) {
}
