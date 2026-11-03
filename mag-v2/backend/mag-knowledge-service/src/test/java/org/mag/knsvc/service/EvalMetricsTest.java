package org.mag.knsvc.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 指标定义就是"评测的可信度"本身，这里把边界钉死：
 * 多正例的 recall@k 必须与 hit@k 区分开，未命中的 -1 不能算作命中。
 */
class EvalMetricsTest {

    private static final double EPS = 1e-6;

    @Test
    void recallAtKUsesAllRelevantDocs() {
        // 3 篇相关文档分别排在第 1、3、8 位（0-based: 0,2,7）
        List<Integer> ranks = List.of(0, 2, 7);
        assertEquals(1d / 3, EvalMetrics.recallAtK(ranks, 3, 1), EPS);
        assertEquals(2d / 3, EvalMetrics.recallAtK(ranks, 3, 3), EPS);
        assertEquals(2d / 3, EvalMetrics.recallAtK(ranks, 3, 5), EPS);
        // k=8 时第 8 位（下标 7）才进来
        assertEquals(1d, EvalMetrics.recallAtK(ranks, 3, 8), EPS);
    }

    @Test
    void recallDegradesToHitForSingleRelevantDoc() {
        assertEquals(0d, EvalMetrics.recallAtK(List.of(2), 1, 1), EPS);
        assertEquals(1d, EvalMetrics.recallAtK(List.of(2), 1, 3), EPS);
        // 未命中（-1）在任何 k 下都不算召回
        assertEquals(0d, EvalMetrics.recallAtK(List.of(-1), 1, 10), EPS);
    }

    @Test
    void reciprocalRankTakesFirstRelevant() {
        assertEquals(1d, EvalMetrics.reciprocalRank(List.of(0, 4)), EPS);
        assertEquals(0.5d, EvalMetrics.reciprocalRank(List.of(1, 4)), EPS);
        assertEquals(0d, EvalMetrics.reciprocalRank(List.of(-1, -1)), EPS);
    }

    @Test
    void ndcgRewardsRankingRelevantHigher() {
        // 同一个相关集合，排在前面得分更高
        double front = EvalMetrics.ndcgAtK(List.of(0), 1, 5);
        double back = EvalMetrics.ndcgAtK(List.of(2), 1, 5);
        assertEquals(1d, front, EPS);
        assertEquals(1d / (Math.log(4) / Math.log(2)), back, EPS);
        // 排在 k 之外记 0
        assertEquals(0d, EvalMetrics.ndcgAtK(List.of(5), 1, 5), EPS);
    }

    @Test
    void ndcgIsNormalizedByIdealOrdering() {
        // 2 篇相关都在前 2 位 = 理想排序 = 1.0
        assertEquals(1d, EvalMetrics.ndcgAtK(List.of(0, 1), 2, 5), EPS);
        // 相关文档超过 k 时，IDCG 只按 k 个理想位置算，不应把分数压低
        assertEquals(1d, EvalMetrics.ndcgAtK(List.of(0, 1), 9, 2), EPS);
    }

    @Test
    void meanHandlesEmptyAndNull() {
        assertEquals(0d, EvalMetrics.mean(List.of()), EPS);
        // null 当 0 计，不引入 NaN
        assertEquals(0.5d, EvalMetrics.mean(java.util.Arrays.asList(1d, null, 0.5d)), EPS);
    }
}
