package com.cognora.platform.common.log.service;

import com.cognora.platform.common.log.dto.AuditLogRecord;
import com.cognora.platform.common.log.util.LogUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

/**
 * Fallback audit sink: the only other implementation lives inside scm-audit's own service module,
 * so services that audit logins (scm-auth) could not start. This records the events through the
 * application log; a persistent implementation can replace it by simply declaring another
 * {@link ISysAuditLogService} bean.
 *
 * <p>Every value that originates outside the process goes through {@link LogUtils#sanitizeForLog}:
 * audit events carry request URIs, user agents and operation descriptions, so an unescaped
 * newline would let a caller forge an extra log line.
 */
@Slf4j
public class LoggingSysAuditLogService implements ISysAuditLogService {

    @Override
    public void record(AuditLogRecord record) {
        log.info("audit operation type={} desc={} user={} id={} uri={} status={} risk={} timeMs={}",
                LogUtils.sanitizeForLog(record.getOperationType()),
                LogUtils.sanitizeForLog(record.getOperationDesc()),
                LogUtils.sanitizeForLog(record.getUsername()),
                LogUtils.sanitizeForLog(record.getUserId()),
                LogUtils.sanitizeForLog(record.getRequestUri()),
                record.getStatus(),
                record.getRiskLevel(),
                record.getExecuteTime());
    }

    @Override
    public void recordLogin(UUID userId, String username, String ipAddress, boolean success, String remark) {
        log.info("audit login user={} id={} ip={} success={} remark={}",
                LogUtils.sanitizeForLog(username),
                LogUtils.sanitizeForLog(userId),
                LogUtils.sanitizeForLog(ipAddress),
                success,
                LogUtils.sanitizeForLog(remark));
    }

    @Override
    public void recordLoginFailure(String username, String ipAddress, String reason) {
        log.warn("audit login failure user={} ip={} reason={}",
                LogUtils.sanitizeForLog(username),
                LogUtils.sanitizeForLog(ipAddress),
                LogUtils.sanitizeForLog(reason));
    }

    @Override
    public void recordLogout(UUID userId, String remark) {
        log.info("audit logout id={} remark={}",
                LogUtils.sanitizeForLog(userId),
                LogUtils.sanitizeForLog(remark));
    }

    @Override
    public void recordSecurityEvent(String eventType, Integer riskLevel, UUID userId, String username,
                                    String ipAddress, String resource, boolean success, String details) {
        log.info("audit security event={} risk={} user={} id={} ip={} resource={} success={} details={}",
                LogUtils.sanitizeForLog(eventType),
                riskLevel,
                LogUtils.sanitizeForLog(username),
                LogUtils.sanitizeForLog(userId),
                LogUtils.sanitizeForLog(ipAddress),
                LogUtils.sanitizeForLog(resource),
                success,
                LogUtils.sanitizeForLog(details));
    }
}
