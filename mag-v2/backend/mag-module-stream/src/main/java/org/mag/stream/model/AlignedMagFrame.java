package org.mag.stream.model;

import java.time.LocalDateTime;

/**
 * 磁测帧与最近 GNSS 位置对齐后的结果。
 *
 * @param gnssDeltaMs GNSS 时刻减去磁测时刻（毫秒）；无匹配位置时为 null
 */
public record AlignedMagFrame(
    Long id,
    Long deviceId,
    Long taskId,
    LocalDateTime ts,
    Double magX,
    Double magY,
    Double magZ,
    Integer quality,
    Double lat,
    Double lon,
    Double alt,
    Integer fix,
    Long gnssDeltaMs
) {
}
