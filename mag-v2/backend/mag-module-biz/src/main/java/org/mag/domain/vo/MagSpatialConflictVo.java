package org.mag.domain.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class MagSpatialConflictVo {

    private Boolean hasConflict;
    private List<MagSpatialConflictItemVo> conflicts = new ArrayList<>();
}
