package org.mag.agentsvc.gis;

/**
 * 受控 GIS 场景命令白名单。
 * Agent 只能输出本枚举内的命令；命令由前端桥接器二次校验后执行，禁止直接操作 Cesium/OpenLayers 对象或注入脚本。
 */
public enum GisSceneCommandType {

    LOCATE_DEVICE("定位设备"),
    LOCATE_MISSION("定位任务"),
    SET_MAP_LAYER("显隐地图图层"),
    SWITCH_BASEMAP("切换底图"),
    SET_MAP_VIEW("设置地图视图（中心/缩放/范围）"),
    QUERY_SPATIAL_OBJECT("查询空间对象"),
    CLEAR_SELECTION("清除选择"),
    SELECT_TWIN("选中授权范围内的孪生对象"),
    SET_SCENE_CLOCK("钉住直播与回放共用的场景时刻"),
    SET_TWIN_POSE("把三维预览位姿写回场景，不下发飞行指令");

    private final String description;

    GisSceneCommandType(String description) {
        this.description = description;
    }

    /** 命令的中文说明，供 catalog 文档与前端展示 */
    public String description() {
        return description;
    }
}
