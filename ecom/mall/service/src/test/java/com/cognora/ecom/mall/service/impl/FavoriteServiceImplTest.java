package com.cognora.ecom.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.mall.domain.entity.Favorite;
import com.cognora.ecom.mall.mapper.FavoriteMapper;
import com.cognora.ecom.mall.service.impl.FavoriteServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FavoriteServiceImplTest {

    @Mock private FavoriteMapper favoriteMapper;

    private FavoriteServiceImpl favoriteService;

    @BeforeEach
    void setUp() {
        favoriteService = new FavoriteServiceImpl();
        ReflectionTestUtils.setField(favoriteService, "baseMapper", favoriteMapper);
    }

    @Test
    void toggleRemovesExistingFavorite() {
        Favorite existing = new Favorite().setId(1L).setUserId("user-1").setProductId(101L);
        when(favoriteMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(existing);

        boolean favorited = favoriteService.toggle("user-1", 101L);

        assertFalse(favorited);
        verify(favoriteMapper).deleteById(1L);
        verify(favoriteMapper, never()).insert(any(Favorite.class));
    }

    @Test
    void toggleAddsFavoriteWhenAbsent() {
        when(favoriteMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(null);
        when(favoriteMapper.insert(any(Favorite.class))).thenReturn(1);

        boolean favorited = favoriteService.toggle("user-1", 101L);

        assertTrue(favorited);
        verify(favoriteMapper).insert(any(Favorite.class));
    }

    @Test
    void isFavoritedReflectsCount() {
        when(favoriteMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        assertTrue(favoriteService.isFavorited("user-1", 101L));
    }

    @Test
    void adminPageQueryRejectsInvalidPage() {
        assertThrows(IllegalArgumentException.class,
                () -> favoriteService.pageQuery(null, 0, 20));
    }

    @Test
    void adminPageQueryRejectsOversizedPageSize() {
        assertThrows(IllegalArgumentException.class,
                () -> favoriteService.pageQuery(null, 1, 101));
    }
}
