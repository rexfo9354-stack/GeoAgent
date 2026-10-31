package org.mag.stream.domain.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** {@code imu_gnss} 查询行（GNSS 位置）。 */
@Data
public class ImuGnssRow {

    private LocalDateTime ts;
    private Double lat;
    private Double lon;
    private Double alt;
    private Integer fix;
}
