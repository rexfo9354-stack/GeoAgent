package org.mag.agent.gis;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MagSceneWorkflowTest {

    @Test
    void mergesLocateDeviceWithoutMaskedSerial() {
        List<GisSceneCommand> commands = new ArrayList<>();
        MagSceneWorkflow.mergeLc4j(commands, List.of(
            Map.of("command", "LOCATE_DEVICE", "payload", Map.of("deviceId", 12))
        ));
        assertEquals(1, commands.size());
        assertEquals("flyToDevice", commands.get(0).getOp());
        assertEquals(12L, commands.get(0).getDeviceId());
        assertNull(commands.get(0).getSn());
    }

    @Test
    void spatialHitFliesAndHighlights() {
        List<GisSceneCommand> commands = new ArrayList<>();
        MagSceneWorkflow.locateSpatial(commands, List.of(
            Map.of("id", 7, "center", List.of(121.5, 31.2))
        ));
        assertEquals(List.of("flyToSpatial", "highlightSpatial"),
            commands.stream().map(GisSceneCommand::getOp).toList());
        assertEquals(121.5, commands.get(0).getLon());
        assertEquals(7L, commands.get(1).getId());
    }

    @Test
    void mergesTwinCommandsOntoSceneOps() {
        List<GisSceneCommand> commands = new ArrayList<>();
        MagSceneWorkflow.mergeLc4j(commands, List.of(
            Map.of("command", "SELECT_TWIN", "payload", Map.of("deviceId", 4)),
            Map.of("command", "SET_SCENE_CLOCK", "payload", Map.of("sceneTime", 1_700_000_000_000L)),
            Map.of("command", "SET_TWIN_POSE", "payload", Map.of("deviceId", "4", "pose", List.of(121.5, 31.2, 120)))
        ));
        assertEquals(List.of("selectTwin", "setSceneClock", "setTwinPose"),
            commands.stream().map(GisSceneCommand::getOp).toList());
        assertEquals(1_700_000_000_000L, commands.get(1).getSceneTime());
        assertEquals(121.5, commands.get(2).getLon());
        assertEquals(120.0, commands.get(2).getHeight());
        assertEquals(1_700_000_000_000L, commands.get(1).toMap().get("sceneTime"));
    }

    @Test
    void dropsTwinCommandsOutsideTheSceneContract() {
        List<GisSceneCommand> commands = new ArrayList<>();
        MagSceneWorkflow.mergeLc4j(commands, List.of(
            Map.of("command", "SELECT_TWIN", "payload", Map.of()),
            Map.of("command", "SET_SCENE_CLOCK", "payload", Map.of("sceneTime", "now")),
            Map.of("command", "SET_TWIN_POSE", "payload", Map.of("deviceId", 4, "pose", List.of(200.0, 0.0, 0.0)))
        ));
        assertEquals(0, commands.size());
    }
}
