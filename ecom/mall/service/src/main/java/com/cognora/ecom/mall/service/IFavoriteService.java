package com.cognora.ecom.mall.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.mall.domain.entity.Favorite;

public interface IFavoriteService extends IService<Favorite> {

    /**
     * 收藏/取消收藏切换，返回切换后是否处于「已收藏」。
     */
    boolean toggle(String userId, Long productId);

    Page<Favorite> pageByUser(String userId, int page, int size);

    /**
     * 管理端分页：{@code userId} 可为空（查全部用户），仅用于后台核对。
     */
    Page<Favorite> pageQuery(String userId, int page, int size);

    void remove(String userId, Long productId);

    boolean isFavorited(String userId, Long productId);
}
