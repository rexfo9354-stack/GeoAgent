package org.mag.knsvc.service;

import java.util.List;

/**
 * 检索评测的指标计算（纯函数，便于单测）。
 *
 * <p>相关文档用「在本次结果列表里的排名（0-based）」表示，{@code -1} 表示未进入本次 topK。
 * 多正例（一份问题对应多份文档）时，recall@k 才有别于 hit@k —— 这也是 V7 加数组标注的原因。</p>
 */
public final class EvalMetrics {

    private EvalMetrics() {}

    /**
     * Recall@k：命中前 k 条的相关文档数 / 相关文档总数。
     *
     * @param ranks          每个相关文档的排名（0-based，-1=未进 topK）
     * @param relevantTotal  相关文档总数（一般等于 ranks.size()）
     */
    public static double recallAtK(List<Integer> ranks, int relevantTotal, int k) {
        if (relevantTotal <= 0 || k <= 0) {
            return 0d;
        }
        int hit = 0;
        for (Integer r : ranks) {
            if (r != null && r >= 0 && r < k) {
                hit++;
            }
        }
        return (double) hit / relevantTotal;
    }

    /** MRR 的单题分量：第一个相关文档的倒数排名；未命中记 0 */
    public static double reciprocalRank(List<Integer> ranks) {
        int best = Integer.MAX_VALUE;
        for (Integer r : ranks) {
            if (r != null && r >= 0 && r < best) {
                best = r;
            }
        }
        return best == Integer.MAX_VALUE ? 0d : 1d / (best + 1);
    }

    /**
     * nDCG@k（二值相关性）：DCG = Σ 1/log2(rank+2)，IDCG 按 min(相关数, k) 个理想位置计算。
     * 相比 recall，它对"相关文档排得靠前"给更多分。
     */
    public static double ndcgAtK(List<Integer> ranks, int relevantTotal, int k) {
        if (relevantTotal <= 0 || k <= 0) {
            return 0d;
        }
        double dcg = 0d;
        for (Integer r : ranks) {
            if (r != null && r >= 0 && r < k) {
                dcg += 1d / (Math.log(r + 2) / Math.log(2));
            }
        }
        double idcg = 0d;
        int ideal = Math.min(relevantTotal, k);
        for (int i = 0; i < ideal; i++) {
            idcg += 1d / (Math.log(i + 2) / Math.log(2));
        }
        return idcg == 0d ? 0d : dcg / idcg;
    }

    /** 平均（空集合返回 0，避免 NaN 进 JSON） */
    public static double mean(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return 0d;
        }
        double sum = 0d;
        for (Double v : values) {
            sum += v == null ? 0d : v;
        }
        return sum / values.size();
    }
}
