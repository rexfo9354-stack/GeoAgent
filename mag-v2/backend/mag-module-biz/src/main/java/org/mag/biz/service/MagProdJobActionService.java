package org.mag.biz.service;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.exception.ServiceException;
import org.mag.domain.entity.MagProdJob;
import org.mag.domain.mapper.MagProdJobMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 生产作业动作（移植旧栈 org.dromara.mag.service.MagProdJobActionService，行为逐字对齐）。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class MagProdJobActionService {

    private static final Set<String> RETRY_FROM = Set.of("FAILED", "ABORTED");
    private static final Set<String> ABORT_FROM = Set.of("RUNNING", "SCHEDULED", "QUEUED", "RETRYING");

    private final MagProdJobMapper prodJobMapper;

    @Transactional(rollbackFor = Exception.class)
    public MagProdJob retry(Long id) {
        MagProdJob job = requireJob(id);
        if (!RETRY_FROM.contains(job.getStatus())) {
            throw new ServiceException("任务 " + id + " 当前状态「" + job.getStatus() + "」不允许重试");
        }
        job.setStatus("RETRYING");
        job.setProgress(0);
        job.setRetryCount(job.getRetryCount() != null ? job.getRetryCount() + 1 : 1);
        job.setErrorMsg(null);
        job.setUpdatedAt(LocalDateTime.now());
        prodJobMapper.updateById(job);
        return job;
    }

    @Transactional(rollbackFor = Exception.class)
    public MagProdJob abort(Long id) {
        MagProdJob job = requireJob(id);
        if (!ABORT_FROM.contains(job.getStatus())) {
            throw new ServiceException("任务 " + id + " 当前状态「" + job.getStatus() + "」不允许终止");
        }
        job.setStatus("ABORTED");
        job.setErrorMsg("管理员终止");
        job.setUpdatedAt(LocalDateTime.now());
        prodJobMapper.updateById(job);
        return job;
    }

    private MagProdJob requireJob(Long id) {
        MagProdJob job = prodJobMapper.selectById(id);
        if (job == null) {
            throw new ServiceException("生产任务不存在: " + id);
        }
        return job;
    }
}
