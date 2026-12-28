package com.cognora.ecom.live.service;

/**
 * 弹幕内容治理：控制字符清理与校验（空内容、长度、敏感词）。
 */
public interface ILiveModerationService {

    /**
     * 剥除 ISO 控制字符并 trim；null 返回空串。
     */
    String sanitize(String content);

    /**
     * 校验内容：空/纯空白、超长、命中敏感词（大小写不敏感）时抛出异常。
     */
    void validate(String content);
}
