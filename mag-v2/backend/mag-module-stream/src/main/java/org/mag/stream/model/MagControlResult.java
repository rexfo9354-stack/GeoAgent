package org.mag.stream.model;

import lombok.Data;

@Data
public class MagControlResult {
    private String bizNo;
    private String deviceId;
    private String pointCode;
    private MagControlStatus status;
    private String message;
    private long elapsedMs;
    private long at = System.currentTimeMillis();

    public boolean isSuccess() {
        return status == MagControlStatus.PUBLISHED || status == MagControlStatus.SUCCESS;
    }
}
