package org.mag.product.worker;

import org.mag.product.entity.MagProdJob;

/**
 * 产品作业算法执行器：由 {@link MagProdJobWorker} 认领后调用。
 */
public interface MagProdJobExecutor {

    @FunctionalInterface
    interface ProgressCallback {
        void onStage(String stage, int progress) throws Exception;
    }

    /**
     * 执行算法流水线；通过 callback 回写 prod_job stage/progress（仍 RUNNING）。
     */
    void execute(MagProdJob job, ProgressCallback callback) throws Exception;
}
