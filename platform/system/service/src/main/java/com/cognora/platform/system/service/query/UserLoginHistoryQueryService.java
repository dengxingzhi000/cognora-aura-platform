package com.cognora.platform.system.service.query;

import com.cognora.platform.common.data.rw.annotation.Slave;
import com.cognora.platform.common.domain.PageResult;
import com.cognora.platform.common.dto.user.LoginHistoryDTO;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.response.ResultCode;
import com.cognora.platform.common.tenant.TenantValidationUtil;
import com.cognora.platform.system.mapper.UserLoginHistoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 用户登录历史查询服务。
 *
 * <p>查询 {@code db_audit.sys_audit_log} 中的登录/登出审计记录。默认最近 30 天，
 * 单次最大 180 天，通过限制 {@code create_time} 范围触发分区裁剪、避免全分区扫描；
 * 租户隔离由 {@code TenantValidationUtil} 与 Mapper 共同保证。</p>
 */
@Service
@RequiredArgsConstructor
public class UserLoginHistoryQueryService {

    private static final int DEFAULT_DAYS = 30;
    private static final int MAX_DAYS = 180;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final UserLoginHistoryMapper loginHistoryMapper;

    /**
     * 分页查询指定用户的登录历史。
     *
     * @param userId        目标用户 ID
     * @param startTime     开始时间（含）；为空时取 {@code endTime - 30 天}
     * @param endTime       结束时间（不含）；为空时取当前时间
     * @param operationType 操作类型（LOGIN / LOGIN_FAILURE / LOGOUT）；为空时不按类型过滤
     * @param page          页码，从 1 开始，无效值回退为 1
     * @param size          每页条数，上限 100，无效值回退为 20
     * @return 登录历史分页结果
     * @throws BusinessException 开始时间晚于结束时间，或查询跨度超过 {@value #MAX_DAYS} 天
     */
    @Slave
    public PageResult<LoginHistoryDTO> query(UUID userId,
                                             LocalDateTime startTime,
                                             LocalDateTime endTime,
                                             String operationType,
                                             Integer page,
                                             Integer size) {
        UUID tenantId = TenantValidationUtil.getRequiredTenantId();

        LocalDateTime end = endTime != null ? endTime : LocalDateTime.now();
        LocalDateTime start = startTime != null ? startTime : end.minusDays(DEFAULT_DAYS);
        validateTimeRange(start, end);

        int pageNum = page != null && page > 0 ? page : 1;
        int pageSize = size != null && size > 0 ? Math.min(size, MAX_PAGE_SIZE) : DEFAULT_PAGE_SIZE;
        String operation = StringUtils.hasText(operationType) ? operationType : null;

        if (userId == null) {
            return PageResult.<LoginHistoryDTO>builder()
                    .total(0L)
                    .pageNum((long) pageNum)
                    .pageSize((long) pageSize)
                    .pages(0L)
                    .records(Collections.emptyList())
                    .build();
        }

        long total = loginHistoryMapper.count(tenantId, userId, start, end, operation);
        List<LoginHistoryDTO> records = loginHistoryMapper.selectPage(
                tenantId, userId, start, end, operation,
                (long) (pageNum - 1) * pageSize, pageSize);

        return PageResult.<LoginHistoryDTO>builder()
                .total(total)
                .pageNum((long) pageNum)
                .pageSize((long) pageSize)
                .pages(total > 0 ? Math.ceilDiv(total, (long) pageSize) : 0L)
                .records(records != null ? records : Collections.emptyList())
                .build();
    }

    private static void validateTimeRange(LocalDateTime start, LocalDateTime end) {
        if (start.isAfter(end)) {
            throw new BusinessException(ResultCode.VALIDATION_FAILED.getCode(),
                    "开始时间不能晚于结束时间");
        }
        // 使用 Duration 比较而非 toDays()：后者会截断不足一天的余数，
        // 导致「180 天 + 23 小时」绕过 180 天上限。
        if (Duration.between(start, end).compareTo(Duration.ofDays(MAX_DAYS)) > 0) {
            throw new BusinessException(ResultCode.VALIDATION_FAILED.getCode(),
                    "查询时间范围不能超过" + MAX_DAYS + "天");
        }
    }
}
