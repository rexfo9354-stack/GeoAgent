package org.mag.stream.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.device.api.DeviceLookup;
import org.mag.device.api.DeviceRef;
import org.mag.stream.domain.entity.MagTransferJob;
import org.mag.stream.domain.mapper.MagTransferJobMapper;
import org.mag.stream.support.GatewayAccessGuard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/mag/stream/transfer")
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class MagStreamTransferController {

    private final MagTransferJobMapper transferJobMapper;
    /** 阶段0（C2）：按 SN 换设备改为设备域查询接口，不再 import 设备 Mapper */
    private final DeviceLookup deviceQueryService;

    @Value("${mag.stream.ingest-key:${mag.stream.gateway-key:}}")
    private String gatewayKey;

    @Value("${mag.stream.ingest-allowed-ips:127.0.0.1,::1}")
    private String allowedIps;

    @PostMapping("/progress")
    public R<Void> progress(@RequestHeader(value = "X-Mag-Gateway-Key", required = false) String key,
                            @RequestBody TransferProgress body,
                            HttpServletRequest request) {
        if (!GatewayAccessGuard.ipAllowed(allowedIps, request.getRemoteAddr())) {
            return R.fail("source ip not allowed");
        }
        if (!StringUtils.hasText(gatewayKey) || !gatewayKey.equals(key)) {
            return R.fail("invalid gateway key");
        }
        // schema 补强（旧栈同形代码为死路径：transfer_job.device_id NOT NULL FK→device，
        // 旧部署 404 从未行使；新侧必须解析 SN→device.id 方可落库）
        DeviceRef device = StringUtils.hasText(body.getDeviceId())
            ? deviceQueryService.findBySn(body.getDeviceId()).orElse(null)
            : null;
        if (device == null) {
            return R.fail("device not found: " + body.getDeviceId());
        }
        MagTransferJob job = transferJobMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagTransferJob>()
            .eq(MagTransferJob::getJobCode, body.getJobCode())
            .last("LIMIT 1"));
        if (job == null) {
            job = new MagTransferJob();
            job.setJobCode(body.getJobCode());
            job.setTransferType(body.getTransferType() != null ? body.getTransferType() : "chunk_upload");
            job.setStatus("transferring");
            job.setCreatedAt(LocalDateTime.now());
            job.setStartedAt(LocalDateTime.now());
        }
        job.setDeviceId(device.id());
        job.setTotalChunks(body.getTotalChunks());
        job.setDoneChunks(body.getDoneChunks());
        job.setTotalBytes(body.getTotalBytes());
        job.setDoneBytes(body.getDoneBytes());
        job.setProgress(body.getProgress());
        if (body.isCompleted()) {
            job.setStatus("completed");
            job.setFinishedAt(LocalDateTime.now());
            job.setProgress(100);
        } else if (body.getProgress() != null && body.getProgress() >= 100) {
            job.setStatus("completed");
            job.setFinishedAt(LocalDateTime.now());
        } else {
            job.setStatus("transferring");
        }
        if (job.getId() == null) {
            transferJobMapper.insert(job);
        } else {
            transferJobMapper.updateById(job);
        }
        return R.ok();
    }

    @Data
    public static class TransferProgress {
        private String jobCode;
        private String deviceId;
        private String transferType;
        private Integer totalChunks;
        private Integer doneChunks;
        private Long totalBytes;
        private Long doneBytes;
        private Integer progress;
        private boolean completed;
    }
}
