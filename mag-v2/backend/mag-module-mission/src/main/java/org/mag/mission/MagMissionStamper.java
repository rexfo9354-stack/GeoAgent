package org.mag.mission;

import org.mag.common.core.StringUtils;
import org.mag.mission.entity.MagMission;
import org.mag.security.MagOperatorContext;

/**
 * 任务域操作人落位（原 MagOperatorContext.stamp(MagMission) 的任务侧实现）。
 * 新建任务时写入部门与创建人，已有值不覆盖。
 *
 * @author mag-v2
 */
public final class MagMissionStamper {

    private MagMissionStamper() {
    }

    /** 新建任务时写入部门与创建人，已有值不覆盖。 */
    public static void stamp(MagMission mission) {
        if (mission.getDeptId() == null) {
            mission.setDeptId(MagOperatorContext.currentDeptId());
        }
        if (StringUtils.isBlank(mission.getCreatedBy())) {
            mission.setCreatedBy(MagOperatorContext.current());
        }
    }
}
