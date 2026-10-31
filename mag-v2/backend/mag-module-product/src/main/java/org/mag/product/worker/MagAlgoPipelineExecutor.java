package org.mag.product.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.product.entity.MagAlgoTask;
import org.mag.product.entity.MagAlgoTaskShard;
import org.mag.product.entity.MagProdJob;
import org.mag.product.mapper.MagAlgoTaskMapper;
import org.mag.product.mapper.MagAlgoTaskShardMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 真实算法流水线（替换纯 sleep 演示）：
 * <ol>
 *   <li>为 prod_job 落一条 {@code algo_task} + 四阶段 shard</li>
 *   <li>逐阶段推进 shard/task 进度，并回调更新 prod_job</li>
 *   <li>若配置了 {@code mag.product.algo.endpoint}，每阶段 POST 外部算法服务</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagAlgoPipelineExecutor implements MagProdJobExecutor {

    private static final String[] STAGES = {"preprocess", "solve", "qc", "product"};

    private final MagAlgoTaskMapper algoTaskMapper;
    private final MagAlgoTaskShardMapper algoTaskShardMapper;
    private final RestTemplate magRestTemplate;
    private final ObjectMapper objectMapper;

    @Value("${mag.product.algo.endpoint:}")
    private String algoEndpoint;

    @Value("${mag.product.algo.timeout-step-ms:50}")
    private long localStepMs;

    @Override
    public void execute(MagProdJob job, ProgressCallback callback) throws Exception {
        MagAlgoTask task = ensureAlgoTask(job);
        for (int i = 0; i < STAGES.length; i++) {
            String stage = STAGES[i];
            MagAlgoTaskShard shard = ensureShard(task.getId(), stage, job);
            shard.setStatus("RUNNING");
            algoTaskShardMapper.updateById(shard);

            runStage(job, task, stage);

            shard.setStatus("SUCCESS");
            shard.setOutputPath("algo://" + task.getId() + "/" + stage);
            algoTaskShardMapper.updateById(shard);

            int progress = Math.min(100, (i + 1) * 100 / STAGES.length);
            task.setProgress(progress);
            task.setShardDone(i + 1);
            task.setStatus(progress >= 100 ? "SUCCEEDED" : "RUNNING");
            task.setUpdatedAt(LocalDateTime.now());
            algoTaskMapper.updateById(task);

            callback.onStage(stage, progress);
        }
        task.setStatus("SUCCEEDED");
        task.setProgress(100);
        task.setResultKey("algo-task-" + task.getId());
        task.setUpdatedAt(LocalDateTime.now());
        algoTaskMapper.updateById(task);
        log.info("algo_task {} SUCCEEDED for prod_job {}", task.getId(), job.getId());
    }

    private MagAlgoTask ensureAlgoTask(MagProdJob job) throws Exception {
        MagAlgoTask existing = algoTaskMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagAlgoTask>()
                .eq(MagAlgoTask::getProdJobId, job.getId())
                .orderByDesc(MagAlgoTask::getId)
                .last("LIMIT 1"));
        if (existing != null && !"FAILED".equals(existing.getStatus()) && !"SUCCEEDED".equals(existing.getStatus())) {
            existing.setStatus("RUNNING");
            existing.setUpdatedAt(LocalDateTime.now());
            algoTaskMapper.updateById(existing);
            return existing;
        }
        MagAlgoTask task = new MagAlgoTask();
        task.setTenantId(job.getTenantId() != null ? job.getTenantId() : 1L);
        task.setTaskType(resolveTaskType(job));
        task.setProdJobId(job.getId());
        task.setMissionId(job.getMissionId());
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sourceBatch", job.getSourceBatch());
        params.put("magMapId", job.getMagMapId());
        params.put("nodeId", job.getNodeId());
        task.setParams(objectMapper.writeValueAsString(params));
        task.setPriority(job.getPriority() != null ? job.getPriority() : 5);
        task.setStatus("RUNNING");
        task.setProgress(0);
        task.setShardTotal(STAGES.length);
        task.setShardDone(0);
        task.setRetryCount(job.getRetryCount() != null ? job.getRetryCount() : 0);
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        algoTaskMapper.insert(task);
        return task;
    }

    private MagAlgoTaskShard ensureShard(Long taskId, String stage, MagProdJob job) {
        MagAlgoTaskShard shard = algoTaskShardMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagAlgoTaskShard>()
                .eq(MagAlgoTaskShard::getTaskId, taskId)
                .eq(MagAlgoTaskShard::getShardKey, stage)
                .last("LIMIT 1"));
        if (shard != null) {
            return shard;
        }
        shard = new MagAlgoTaskShard();
        shard.setTenantId(job.getTenantId() != null ? job.getTenantId() : 1L);
        shard.setTaskId(taskId);
        shard.setShardKey(stage);
        shard.setStatus("PENDING");
        shard.setInputPath("prod-job://" + job.getId() + "/" + stage);
        shard.setRetryCount(0);
        algoTaskShardMapper.insert(shard);
        return shard;
    }

    private void runStage(MagProdJob job, MagAlgoTask task, String stage) throws Exception {
        if (algoEndpoint != null && !algoEndpoint.isBlank()) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("prodJobId", job.getId());
            body.put("algoTaskId", task.getId());
            body.put("stage", stage);
            body.put("missionId", job.getMissionId());
            body.put("sourceBatch", job.getSourceBatch());
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            ResponseEntity<String> resp = magRestTemplate.postForEntity(
                algoEndpoint.trim(), new HttpEntity<>(body, headers), String.class);
            if (!resp.getStatusCode().is2xxSuccessful()) {
                throw new IllegalStateException("algo endpoint HTTP " + resp.getStatusCode().value()
                    + " stage=" + stage);
            }
            log.info("algo endpoint ok job={} stage={} status={}", job.getId(), stage, resp.getStatusCode().value());
        } else if (localStepMs > 0) {
            // 无外部服务时：本地流水线仍写 algo_task/shard（真实表驱动），短暂停顿模拟算子耗时
            Thread.sleep(localStepMs);
        }
    }

    private static String resolveTaskType(MagProdJob job) {
        if (job.getSourceBatch() != null && job.getSourceBatch().toLowerCase().contains("recheck")) {
            return "recheck_compare";
        }
        if (job.getMagMapId() != null) {
            return "map_build";
        }
        return "quality_eval";
    }
}
