package com.cognora.platform.system.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

/** Internal account binding operations for platform-auth. */
public interface SocialAccountDubboService {
    Account bind(UUID tenantId, String provider, String subject, String verifiedEmail,
                 String name, String picture, boolean autoProvision);

    Account findActive(UUID tenantId, String provider, String subject, UUID expectedUserId);

    enum Status { ACTIVE, EMAIL_REQUIRED, NOT_REGISTERED, AMBIGUOUS, ALREADY_BOUND, INACTIVE }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    class Account implements Serializable {
        private Status status;
        private UUID userId;
        private String username;
    }
}
