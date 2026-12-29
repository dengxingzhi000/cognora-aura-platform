package com.cognora.platform.system.service.command;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cognora.platform.common.dto.user.UpdateProfileRequest;
import com.cognora.platform.common.dto.user.UpdateUserRequest;
import com.cognora.platform.common.dto.user.UserDTO;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.rest.client.SysAuthServiceClient;
import com.cognora.platform.file.api.FileManageApi;
import com.cognora.platform.file.api.dto.FileMetadataDTO;
import com.cognora.platform.common.security.PermissionChecker;
import com.cognora.platform.common.status.StatusValidator;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.system.cache.UserAuthorizationCacheEvictor;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.event.DataSyncEventPublisher;
import com.cognora.platform.system.mapper.SysUserMapper;
import com.cognora.platform.system.service.query.SysUserQueryService;
import com.cognora.platform.system.service.query.RoleCrossDatabaseQueryService;
import com.cognora.platform.system.service.query.UserCrossDatabaseQueryService;
import com.cognora.platform.system.service.support.PasswordPolicyService;
import com.cognora.platform.system.service.support.UserReadAccessGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SysUserCommandServiceImplTest {

    private static final List<String> CACHE_NAMES = List.of(
            "user", "userInfo", "userDetails",
            "userRoles", "userPermissions", "userRoleCodes", "userPermissionCodes",
            "userRolesWithNames", "userDataScope", "userMaxRoleLevel", "userTemporaryRoles",
            "userMenuTree", "userDeptId", "accessibleDeptIds",
            "role", "roles", "rolePermissions", "roleLevel",
            "permission", "permissionTree", "apiPermissions");

    @Mock private SysUserMapper userMapper;
    @Mock private SysUserQueryService sysUserQueryService;
    @Mock private UserCrossDatabaseQueryService userQueryService;
    @Mock private RoleCrossDatabaseQueryService roleQueryService;
    @Mock private UserRoleCrossDatabaseCommandService userRoleCommandService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private DataSyncEventPublisher dataSyncEventPublisher;
    @Mock private PermissionChecker permissionChecker;
    @Mock private StatusValidator statusValidator;
    @Mock private UserCommandTemplate commandTemplate;
    @Mock private SysAuthServiceClient authServiceClient;
    @Mock private CacheManager cacheManager;
    @Mock private PasswordPolicyService passwordPolicyService;
    @Mock private UserReadAccessGuard userReadAccessGuard;
    @Mock private FileManageApi fileManageApi;

    private final Map<String, Cache> caches = new HashMap<>();
    private SysUserCommandServiceImpl service;

    @BeforeEach
    void setUp() {
        // LambdaUpdateWrapper 需要 MyBatis-Plus 的实体元数据缓存；纯 Mockito 单测没有 Spring 上下文。
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysUser.class);
        caches.clear();
        for (String name : CACHE_NAMES) {
            caches.put(name, mock(Cache.class));
        }
        lenient().when(cacheManager.getCache(anyString()))
                .thenAnswer(invocation -> caches.get(invocation.getArgument(0)));

        UserAuthorizationCacheEvictor evictor = new UserAuthorizationCacheEvictor(cacheManager);
        service = new SysUserCommandServiceImpl(userMapper, sysUserQueryService, userQueryService, roleQueryService,
                userRoleCommandService, passwordEncoder, dataSyncEventPublisher, permissionChecker,
                statusValidator, commandTemplate, authServiceClient, evictor, passwordPolicyService,
                userReadAccessGuard);
        // @DubboReference 字段由 Dubbo 在运行时注入；纯 Mockito 单测直接反射替换。
        ReflectionTestUtils.setField(service, "fileManageApi", fileManageApi);
    }

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void forceLogoutDelegatesToAuthServiceClient() {
        UUID userId = UUID.randomUUID();

        service.forceLogout(userId, "security policy");

        verify(authServiceClient).forceLogout(userId, "security policy");
    }

    @Test
    void disableUserForcesLogoutAfterStatusChange() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        SysUser loaded = new SysUser().setId(userId).setUsername("tester")
                .setTenantId(tenantId).setStatus(1).setVersion(0);
        when(commandTemplate.execute(anyString(), anyString(), eq(userId), any()))
                .thenAnswer(invocation -> {
                    java.util.function.BiConsumer<SysUser, UUID> body = invocation.getArgument(3);
                    body.accept(loaded, null);
                    return loaded;
                });
        when(userMapper.update(any(), any())).thenReturn(1);

        service.disableUser(userId, "policy");

        verify(authServiceClient).forceLogout(eq(userId), eq("policy"));
        verify(userMapper).update(any(), any());
    }

    @Test
    void unlockUserResetsStatusAndAttempts() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        SysUser loaded = new SysUser().setId(userId).setUsername("tester")
                .setTenantId(tenantId).setStatus(2).setVersion(0).setLoginAttempts(5);
        when(commandTemplate.execute(anyString(), anyString(), eq(userId), any()))
                .thenAnswer(invocation -> {
                    java.util.function.BiConsumer<SysUser, UUID> body = invocation.getArgument(3);
                    body.accept(loaded, null);
                    return loaded;
                });
        when(userMapper.update(any(), any())).thenReturn(1);

        service.unlockUser(userId);

        verify(userMapper).update(any(), any());
    }

    @Test
    void updateUserDoesNotAcceptIdentityFieldsFromRequest() {
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(UUID.randomUUID());
        UpdateUserRequest request = new UpdateUserRequest();
        request.setVersion(0);
        when(commandTemplate.execute(eq("UPDATE"), eq("user:update"), eq(userId), any()))
                .thenReturn(new SysUser().setId(userId).setUsername("tester").setVersion(0));

        service.updateUser(userId, request);

        // 目标 id 由路径变量决定；UpdateUserRequest 不包含 id/username/password/status。
        verify(commandTemplate).execute(eq("UPDATE"), eq("user:update"), eq(userId), any());
    }

    @Test
    void changePasswordEvictsUserByTenantKeyAndUserDetailsByUsername() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        authenticate(userId, "tester");

        SysUser user = new SysUser();
        user.setId(userId);
        user.setUsername("tester");
        user.setPassword("encoded-old");

        when(userMapper.selectById(userId)).thenReturn(user);
        when(passwordEncoder.matches("old-pass", "encoded-old")).thenReturn(true);
        when(passwordEncoder.matches("new-pass", "encoded-old")).thenReturn(false);
        when(passwordEncoder.encode("new-pass")).thenReturn("encoded-new");
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        service.changePassword("old-pass", "new-pass");

        // 密码先落库，再失效缓存；断言的是实际传入 evict 的 key 内容。
        InOrder order = inOrder(userMapper, cache("user"), cache("userDetails"));
        order.verify(userMapper).updateById(any(SysUser.class));
        order.verify(cache("user")).evict(tenantId + ":" + userId);
        order.verify(cache("userDetails")).evict(tenantId + ":tester");
    }

    @Test
    void updateUserEvictsUserInfoAndUserDetailsByExactKeys() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        SysUser loaded = new SysUser();
        loaded.setId(userId);
        loaded.setUsername("tester");

        when(commandTemplate.execute(eq("UPDATE"), eq("user:update"), eq(userId), any()))
                .thenReturn(loaded);
        when(userMapper.selectById(userId)).thenReturn(loaded);

        service.updateUser(userId, new UpdateUserRequest());

        verify(cache("user")).evict(tenantId + ":" + userId);
        verify(cache("userInfo")).evict(tenantId + ":" + userId);
        verify(cache("userDetails")).evict(tenantId + ":tester");
    }

    @Test
    void resetPasswordEvictsUserByTenantKeyAndUserDetailsByUsername() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        SysUser user = new SysUser();
        user.setId(userId);
        user.setUsername("tester");
        user.setTenantId(tenantId);

        when(userReadAccessGuard.requireReadable(userId)).thenReturn(user);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-new");
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        service.resetPassword(userId);

        verify(cache("user")).evict(tenantId + ":" + userId);
        verify(cache("userDetails")).evict(tenantId + ":tester");
    }

    @Test
    void grantRolesEvictsAuthorizationCachesWithExactKeys() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        SysUser user = new SysUser();
        user.setId(userId);
        user.setUsername("tester");
        user.setTenantId(tenantId);
        when(userMapper.selectById(userId)).thenReturn(user);

        service.grantRoles(userId, List.of(UUID.randomUUID()));

        assertAuthorizationEvictions(tenantId, userId, "tester");
    }

    @Test
    void revokeRolesEvictsAuthorizationCachesWithExactKeys() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        SysUser user = new SysUser();
        user.setId(userId);
        user.setUsername("tester");
        user.setTenantId(tenantId);
        when(userMapper.selectById(userId)).thenReturn(user);

        service.grantRoles(userId, List.of());

        assertAuthorizationEvictions(tenantId, userId, "tester");
    }

    @Test
    void updateUserDeptChangeEvictsUserDeptAndAccessibleDeptCaches() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID oldDeptId = UUID.randomUUID();
        UUID newDeptId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        SysUser loaded = new SysUser();
        loaded.setId(userId);
        loaded.setUsername("tester");
        loaded.setDeptId(oldDeptId);

        UpdateUserRequest request = new UpdateUserRequest();
        request.setVersion(0);
        request.setDeptId(newDeptId);

        when(commandTemplate.execute(eq("UPDATE"), eq("user:update"), eq(userId), any()))
                .thenReturn(loaded);
        when(userMapper.selectById(userId)).thenReturn(loaded);

        service.updateUser(userId, request);

        verify(cache("user")).evict(tenantId + ":" + userId);
        verify(cache("userInfo")).evict(tenantId + ":" + userId);
        verify(cache("userDetails")).evict(tenantId + ":tester");
        verify(cache("userDeptId")).evict(userId);
        verify(cache("accessibleDeptIds")).clear();
    }

    @Test
    void updateOwnProfileUsesTokenUserAndOnlyWhitelistedFields() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        authenticate(userId, "tester");

        SysUser user = new SysUser()
                .setId(userId)
                .setTenantId(tenantId)
                .setUsername("tester")
                .setPassword("hash")
                .setRealName("旧昵称")
                .setAvatar("old.png")
                .setPhone("13800000000")
                .setEmail("old@example.com")
                .setTimezone("UTC");
        when(userMapper.selectById(userId)).thenReturn(user);
        when(sysUserQueryService.getUserById(userId)).thenReturn(new UserDTO());

        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setRealName("新昵称");
        request.setTimezone("Asia/Shanghai");

        service.updateOwnProfile(request);

        // 目标用户只来自 SecurityContext，请求体没有 userId/id 可供篡改。
        verify(userMapper).selectById(userId);
        assertEquals("新昵称", user.getRealName());
        assertEquals("Asia/Shanghai", user.getTimezone());
        // 白名单外的字段必须保持不变。
        assertEquals("old.png", user.getAvatar());
        assertEquals("13800000000", user.getPhone());
        assertEquals("old@example.com", user.getEmail());
        assertEquals("tester", user.getUsername());
        assertEquals("hash", user.getPassword());
        verify(userMapper).updateById(user);
        verify(sysUserQueryService).getUserById(userId);
    }

    @Test
    void updateOwnAvatarStoresFileAndPersistsPublicPath() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        authenticate(userId, "tester");

        SysUser user = new SysUser()
                .setId(userId)
                .setTenantId(tenantId)
                .setUsername("tester");
        when(userMapper.selectById(userId)).thenReturn(user);

        FileMetadataDTO file = new FileMetadataDTO();
        file.setId("file-1");
        when(fileManageApi.upload(any(byte[].class), eq("avatar.png"), eq("image/png"),
                eq(tenantId.toString()), eq("AVATAR"), eq(userId.toString()))).thenReturn(file);
        when(userMapper.updateById(user)).thenReturn(1);
        when(sysUserQueryService.getUserById(userId)).thenReturn(new UserDTO());

        service.updateOwnAvatar(pngBytes(), "cat.png", "image/png");

        // 客户端拿到的不是预签名地址（30 分钟过期），而是可匿名读取的稳定路径。
        assertEquals("/scm-file/api/public/files/file-1/avatar?tenantId=" + tenantId,
                user.getAvatar());
        verify(userMapper).updateById(user);
        verify(sysUserQueryService).getUserById(userId);
    }

    @Test
    void updateOwnAvatarRejectsNonImageUploads() {
        assertThrows(BusinessException.class,
                () -> service.updateOwnAvatar("not an image".getBytes(), "note.txt", "text/plain"));
        verifyNoInteractions(fileManageApi);
    }

    @Test
    void updateOwnAvatarRejectsFilesWhoseBytesDoNotMatchTheExtension() {
        assertThrows(BusinessException.class,
                () -> service.updateOwnAvatar("not a png".getBytes(), "fake.png", "image/png"));
        verifyNoInteractions(fileManageApi);
    }

    private static byte[] pngBytes() {
        return new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
    }

    @Test
    void commandInterfaceExposesNoReadQueries() {
        // 读方法挂到写侧接口会破坏 CQRS 分侧：控制器读接口只调读侧服务，写侧接口只放写方法。
        for (Method method : SysUserCommandService.class.getMethods()) {
            assertFalse(Collection.class.isAssignableFrom(method.getReturnType()),
                    method.getName() + " 返回集合，应放到读侧服务");
        }
    }

    private void assertAuthorizationEvictions(UUID tenantId, UUID userId, String username) {
        verify(cache("user")).evict(tenantId + ":" + userId);
        verify(cache("userInfo")).evict(tenantId + ":" + userId);
        verify(cache("userDetails")).evict(tenantId + ":" + username);
        verify(cache("userRoles")).evict(userId);
        verify(cache("userRoleCodes")).evict(userId);
        verify(cache("userPermissionCodes")).evict(userId);
        verify(cache("userRolesWithNames")).evict(userId);
        verify(cache("userMaxRoleLevel")).evict(userId);
        verify(cache("userMenuTree")).evict(userId);
        // userDataScope 的三种键格式都必须失效：String 枚举、Integer 码值、KEY_GEN。
        verify(cache("userDataScope")).evict(userId);
        verify(cache("userDataScope")).evict("scope:" + userId);
        verify(cache("userDataScope")).evict(tenantId + ":" + userId);
        // userTemporaryRoles 的两套键格式都必须失效。
        verify(cache("userTemporaryRoles")).evict(userId);
        verify(cache("userTemporaryRoles")).evict(tenantId + ":" + userId);
        // 复合键只能整体清理。
        verify(cache("userPermissions")).clear();
        verify(cache("accessibleDeptIds")).clear();
    }

    private Cache cache(String name) {
        return caches.get(name);
    }

    private static void authenticate(UUID userId, String username) {
        SecurityUser principal = SecurityUser.builder()
                .userId(userId)
                .username(username)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }
}
