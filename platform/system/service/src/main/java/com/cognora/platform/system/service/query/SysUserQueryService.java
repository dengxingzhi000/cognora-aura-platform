package com.cognora.platform.system.service.query;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.platform.common.dto.user.UserDTO;
import com.cognora.platform.common.dto.user.UserDetailDTO;
import com.cognora.platform.common.dto.user.UserInfo;
import com.cognora.platform.common.dto.user.UserQueryRequest;
import com.cognora.platform.common.dto.user.UserSessionDTO;
import com.cognora.platform.common.dto.user.UserSummaryDTO;
import com.cognora.platform.common.web.domain.SecurityUser;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Query-side service for {@link com.cognora.platform.system.domain.entity.SysUser}.
 *
 * <p>All methods are read-only. Implementations must be annotated with
 * {@link com.cognora.platform.common.data.rw.annotation.Slave}.</p>
 */
public interface SysUserQueryService {

    Page<UserSummaryDTO> listUsers(UserQueryRequest request);

    SecurityUser getUserByUsername(String username);

    UserDTO getUserById(UUID id);

    UserDetailDTO getUserDetail(UUID id);

    UserInfo getUserInfo(UUID userId);

    List<Map<String, Object>> getUserTemporaryRoles(UUID userId);

    /**
     * 查询用户的有效会话列表。
     *
     * <p>会话由认证服务（platform-auth）持有，本服务只做数据范围校验与转发；
     * 撤销会话属于写操作，留在命令侧。</p>
     *
     * @param id 用户 ID
     * @return 有效会话列表
     */
    List<UserSessionDTO> listUserSessions(UUID id);

    boolean canAccessDept(UUID userId, UUID deptId);

    Integer getUserDataScope(UUID userId);

    Map<String, Object> getUserStatistics(UUID userId);
}
