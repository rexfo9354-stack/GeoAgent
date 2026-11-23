package org.mag.agent.gis;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GisSceneCommandParserTest {

    private final GisSceneCommandParser parser = new GisSceneCommandParser();

    @Test
    void parsesTheThreeTwinQuestions() {
        List<GisSceneCommand> select = parser.parse("选中设备 4 的孪生");
        assertEquals(List.of("selectTwin"), select.stream().map(GisSceneCommand::getOp).toList());
        assertEquals(4L, select.get(0).getDeviceId());

        List<GisSceneCommand> clock = parser.parse("把场景时钟钉在 1700000000000 毫秒");
        assertEquals(List.of("setSceneClock"), clock.stream().map(GisSceneCommand::getOp).toList());
        assertEquals(1_700_000_000_000L, clock.get(0).getSceneTime());

        List<GisSceneCommand> pose = parser.parse("把设备 4 的孪生预览位姿改成东经 121.5、北纬 31.2、高度 120 米");
        assertEquals(List.of("setTwinPose"), pose.stream().map(GisSceneCommand::getOp).toList());
        assertEquals(4L, pose.get(0).getDeviceId());
        assertEquals(121.5, pose.get(0).getLon());
        assertEquals(31.2, pose.get(0).getLat());
        assertEquals(120.0, pose.get(0).getHeight());
    }

    @Test
    void rejectsAPoseOutsideTheGlobe() {
        assertTrue(parser.parse("把设备 4 的预览位姿改成 200.0, 0.0, 10").isEmpty());
    }
}
