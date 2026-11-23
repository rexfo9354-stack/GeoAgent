import { describe, expect, it } from 'vitest';
import { expandSceneCommands } from './agentSceneCommands';

describe('expandSceneCommands', () => {
  it('turns a device locate command into a fly by device id', () => {
    const ops = expandSceneCommands([{ command: 'LOCATE_DEVICE', payload: { deviceId: 12 } }]);
    expect(ops).toEqual([{ op: 'flyToDevice', deviceId: 12, lon: undefined, lat: undefined, height: 800 }]);
  });

  it('highlights a spatial object and keeps an existing op command', () => {
    const ops = expandSceneCommands([
      { command: 'QUERY_SPATIAL_OBJECT', payload: { objectId: 7 } },
      { op: 'switchView', view: 'dual' }
    ]);
    expect(ops.map((op) => op.op)).toEqual(['flyToSpatial', 'highlightSpatial', 'switchView']);
    expect(ops[1].id).toBe(7);
    expect(ops[2].view).toBe('dual');
  });

  it('selects a twin, pins the clock, and writes a scene pose', () => {
    const ops = expandSceneCommands([
      { command: 'SELECT_TWIN', payload: { deviceId: 4 } },
      { command: 'SET_SCENE_CLOCK', payload: { sceneTime: 1_700_000_000_000 } },
      { command: 'SET_TWIN_POSE', payload: { deviceId: 4, pose: [121.5, 31.2, 120] } }
    ]);
    expect(ops.map((op) => op.op)).toEqual(['selectTwin', 'setSceneClock', 'setTwinPose']);
    expect(ops[2]).toMatchObject({ deviceId: 4, lon: 121.5, lat: 31.2, height: 120 });
  });

  it('drops unknown commands', () => {
    expect(expandSceneCommands([{ command: 'DROP_TABLE', payload: { deviceId: 1 } }])).toEqual([]);
  });
});
