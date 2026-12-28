package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.realtime.LiveMetrics;
import com.cognora.ecom.live.service.ILiveModerationService;
import com.cognora.platform.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;

/**
 * 弹幕治理实现。敏感词拦截是 fail-closed 的（内存匹配，不依赖外部服务）。
 */
@RequiredArgsConstructor
@Slf4j
@Service
public class LiveModerationServiceImpl implements ILiveModerationService {

    private final LiveProperties properties;
    private final LiveMetrics metrics;

    @Override
    public String sanitize(String content) {
        if (content == null) {
            return "";
        }
        StringBuilder cleaned = new StringBuilder(content.length());
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (!Character.isISOControl(ch)) {
                cleaned.append(ch);
            }
        }
        return cleaned.toString().trim();
    }

    @Override
    public void validate(String content) {
        if (!StringUtils.hasText(content)) {
            throw new IllegalArgumentException("content is required");
        }
        int maxLength = properties.getModeration().getMaxMessageLength();
        if (content.length() > maxLength) {
            throw new IllegalArgumentException("content must not exceed " + maxLength + " characters");
        }
        List<String> blockedWords = properties.getModeration().getBlockedWords();
        if (blockedWords == null || blockedWords.isEmpty()) {
            return;
        }
        String normalized = content.toLowerCase(Locale.ROOT);
        for (String word : blockedWords) {
            if (!StringUtils.hasText(word)) {
                continue;
            }
            String normalizedWord = word.trim().toLowerCase(Locale.ROOT);
            if (!normalizedWord.isEmpty() && normalized.contains(normalizedWord)) {
                metrics.moderationBlocked();
                throw new BusinessException(400, HttpStatus.BAD_REQUEST, "MESSAGE_BLOCKED");
            }
        }
    }
}
