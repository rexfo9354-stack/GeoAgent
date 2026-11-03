package org.mag.knsvc.web;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** k 集合的裁剪规则：默认 {1,3,5}、去重排序、不超过 topK、且必然包含 topK */
class MagEvalControllerKsTest {

    @Test
    void defaultsTo1And3And5() {
        assertArrayEquals(new int[]{1, 3, 5}, MagEvalController.resolveKs(null, null));
        assertArrayEquals(new int[]{1, 3, 5}, MagEvalController.resolveKs(null, 5));
    }

    @Test
    void clipsToTopKAndAlwaysIncludesIt() {
        // topK=2 → 3/5 被裁掉，2 自动补上
        assertArrayEquals(new int[]{1, 2}, MagEvalController.resolveKs(null, 2));
        // 显式要 10 但 topK=5 → 10 丢弃
        assertArrayEquals(new int[]{1, 3, 5}, MagEvalController.resolveKs(List.of(1, 3, 10), 5));
        // topK 很大时补上 topK 本身
        assertArrayEquals(new int[]{1, 3, 5, 10}, MagEvalController.resolveKs(null, 10));
    }

    @Test
    void dedupesAndSorts() {
        assertArrayEquals(new int[]{1, 2, 4}, MagEvalController.resolveKs(List.of(4, 2, 1, 2), 4));
    }

    @Test
    void ignoresInvalidK() {
        // 显式指定了 ks 就按指定的来，只滤掉非法值（0 / 负数 / 超出 topK）
        assertArrayEquals(new int[]{3}, MagEvalController.resolveKs(List.of(0, -1, 3), 3));
        // 全部非法时仍保证有 topK 这一个采样点，不会返回空数组
        assertArrayEquals(new int[]{4}, MagEvalController.resolveKs(List.of(0, -1, 99), 4));
    }
}
