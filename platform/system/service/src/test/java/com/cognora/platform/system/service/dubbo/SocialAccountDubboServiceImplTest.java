package com.cognora.platform.system.service.dubbo;

import com.cognora.platform.system.api.SocialAccountDubboService.Status;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.mapper.SocialAccountMapper;
import com.cognora.platform.system.mapper.SysUserOauthMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SocialAccountDubboServiceImplTest {
    private final UUID tenant = UUID.randomUUID();
    private final SocialAccountMapper accounts = mock(SocialAccountMapper.class);
    private final SysUserOauthMapper bindings = mock(SysUserOauthMapper.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final SocialAccountDubboServiceImpl service = new SocialAccountDubboServiceImpl(accounts, bindings, passwords);

    @Test
    void rejectsAmbiguousEmailWithoutBindingOrProvisioning() {
        when(accounts.lockByEmail(tenant, "person@gmail.com")).thenReturn(List.of(user(), user()));
        assertThat(service.bind(tenant, "google", "sub", "Person@gmail.com", null, null, true).getStatus())
                .isEqualTo(Status.AMBIGUOUS);
        verifyNoInteractions(bindings, passwords);
    }

    @Test
    void rejectsUnregisteredUserWhenProvisioningIsDisabled() {
        assertThat(service.bind(tenant, "google", "sub", "person@gmail.com", null, null, false).getStatus())
                .isEqualTo(Status.NOT_REGISTERED);
        verifyNoInteractions(bindings, passwords);
    }

    @Test
    void recognizesAnExistingAppleSubjectWithoutAnEmailAndRechecksLocksAtExchange() {
        SysUser user = user();
        when(accounts.findBoundUser(tenant, "apple", "sub")).thenReturn(user);
        assertThat(service.bind(tenant, "apple", "sub", null, null, null, false).getUserId()).isEqualTo(user.getId());
        user.setLockedUntil(LocalDateTime.now().plusMinutes(5));
        assertThat(service.findActive(tenant, "apple", "sub", user.getId()).getStatus()).isEqualTo(Status.INACTIVE);
    }

    private static SysUser user() {
        SysUser user = new SysUser();
        user.setId(UUID.randomUUID());
        user.setUsername("person");
        user.setStatus(1);
        return user;
    }
}
