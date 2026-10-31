package org.mag.stream.domain.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** {@code mag_raw} 查询行（磁测帧）。 */
@Data
public class MagRawRow {

    private Long id;
    private Long deviceId;
    private Long taskId;
    private LocalDateTime ts;
    private Double magX;
    private Double magY;
    private Double magZ;
    private Integer quality;
}
