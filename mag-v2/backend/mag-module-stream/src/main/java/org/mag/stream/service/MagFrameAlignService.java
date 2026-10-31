package org.mag.stream.service;

import lombok.RequiredArgsConstructor;
import org.mag.stream.domain.entity.ImuGnssRow;
import org.mag.stream.domain.entity.MagRawRow;
import org.mag.stream.domain.mapper.MagFrameMapper;
import org.mag.stream.model.AlignedMagFrame;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 磁测帧 ↔ GNSS 位置时间对齐：每个磁测帧取时间差最小的 GNSS 位置，超出容差则不匹配。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagFrameAlignService {

    private final MagFrameMapper frameMapper;

    public List<AlignedMagFrame> align(Long deviceId, LocalDateTime from, LocalDateTime to,
                                       long toleranceMs, int limit) {
        List<MagRawRow> mags = frameMapper.selectMagRaw(deviceId, from, to, limit);
        if (mags.isEmpty()) {
            return List.of();
        }
        Duration tol = Duration.ofMillis(toleranceMs);
        List<ImuGnssRow> gnss = frameMapper.selectImuGnssWindow(deviceId, from.minus(tol), to.plus(tol));
        List<AlignedMagFrame> out = new ArrayList<>(mags.size());
        for (MagRawRow m : mags) {
            ImuGnssRow pos = nearest(gnss, m.getTs(), toleranceMs);
            out.add(new AlignedMagFrame(
                m.getId(), m.getDeviceId(), m.getTaskId(), m.getTs(),
                m.getMagX(), m.getMagY(), m.getMagZ(), m.getQuality(),
                pos == null ? null : pos.getLat(),
                pos == null ? null : pos.getLon(),
                pos == null ? null : pos.getAlt(),
                pos == null ? null : pos.getFix(),
                pos == null ? null : Duration.between(m.getTs(), pos.getTs()).toMillis()));
        }
        return out;
    }

    /** 在按 ts 升序的列表中二分查找与 t 时间差最小的一条；超出容差返回 null。 */
    static ImuGnssRow nearest(List<ImuGnssRow> sorted, LocalDateTime t, long toleranceMs) {
        if (sorted.isEmpty()) {
            return null;
        }
        int lo = 0;
        int hi = sorted.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sorted.get(mid).getTs().isBefore(t)) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        ImuGnssRow best = null;
        long bestAbs = Long.MAX_VALUE;
        for (int i = lo - 1; i <= lo; i++) {
            if (i < 0 || i >= sorted.size()) {
                continue;
            }
            ImuGnssRow candidate = sorted.get(i);
            long abs = Math.abs(Duration.between(t, candidate.getTs()).toMillis());
            if (abs < bestAbs) {
                bestAbs = abs;
                best = candidate;
            }
        }
        return bestAbs <= toleranceMs ? best : null;
    }
}
