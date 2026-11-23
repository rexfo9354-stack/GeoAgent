import { describe, expect, it } from 'vitest';
import { GIS_COMMAND_TYPES, GIS_PAYLOAD_KEYS, parseGisSceneCommand } from './gisSceneCommandSchema';

describe('GIS 场景命令白名单（前端独立校验）', () => {
  it('白名单包含全部受控命令与 payload 字段', () => {
    expect(GIS_COMMAND_TYPES).toContain('SET_MAP_LAYER');
    expect(GIS_COMMAND_TYPES).toContain('CLEAR_SELECTION');
    expect(GIS_COMMAND_TYPES).toContain('SELECT_TWIN');
    expect(GIS_COMMAND_TYPES).toContain('SET_SCENE_CLOCK');
    expect(GIS_COMMAND_TYPES).toContain('SET_TWIN_POSE');
    expect(GIS_COMMAND_TYPES).toHaveLength(10);
    expect(GIS_PAYLOAD_KEYS).toContain('bbox');
    expect(GIS_PAYLOAD_KEYS).toContain('sceneTime');
    expect(GIS_PAYLOAD_KEYS).toContain('pose');
  });

  it('拒绝未知命令', () => {
    const result = parseGisSceneCommand({ command: 'DROP_TABLE', payload: {} });
    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(result.reason).toContain('未知命令');
    }
  });

  it('拒绝未授权 payload 键', () => {
    const result = parseGisSceneCommand({
      command: 'SET_MAP_LAYER',
      payload: { layerId: 'track', eval: 'alert(1)' }
    });
    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(result.reason).toContain('未授权字段');
    }
  });

  it('拒绝类型不符：visible / center / bbox / 空 ID', () => {
    expect(parseGisSceneCommand({ command: 'SET_MAP_LAYER', payload: { layerId: 'x', visible: 'true' } }).ok).toBe(
      false
    );
    expect(parseGisSceneCommand({ command: 'SET_MAP_VIEW', payload: { center: [121.47] } }).ok).toBe(false);
    expect(parseGisSceneCommand({ command: 'SET_MAP_VIEW', payload: { bbox: [120, 30, '122', 32] } }).ok).toBe(
      false
    );
    expect(parseGisSceneCommand({ command: 'LOCATE_DEVICE', payload: { deviceId: null } }).ok).toBe(false);
    // payload 不是对象
    expect(parseGisSceneCommand({ command: 'SET_MAP_VIEW', payload: ['x'] }).ok).toBe(false);
  });

  it('拒绝越界 zoom', () => {
    expect(parseGisSceneCommand({ command: 'SET_MAP_VIEW', payload: { zoom: -1 } }).ok).toBe(false);
    expect(parseGisSceneCommand({ command: 'SET_MAP_VIEW', payload: { zoom: 29 } }).ok).toBe(false);
    expect(parseGisSceneCommand({ command: 'SET_MAP_VIEW', payload: { zoom: '12' } }).ok).toBe(false);
  });

  it('接受合法命令并保留白名单字段', () => {
    const result = parseGisSceneCommand({
      command: 'SET_MAP_VIEW',
      payload: { center: [121.47, 31.23], zoom: 12 }
    });
    expect(result.ok).toBe(true);
    if (result.ok) {
      expect(result.value.command).toBe('SET_MAP_VIEW');
      expect(result.value.payload).toEqual({ center: [121.47, 31.23], zoom: 12 });
    }

    // 无 payload 的命令（如 CLEAR_SELECTION）合法
    expect(parseGisSceneCommand({ command: 'CLEAR_SELECTION' }).ok).toBe(true);
    expect(parseGisSceneCommand({ command: 'LOCATE_DEVICE', payload: { deviceId: 12 } }).ok).toBe(true);
    expect(
      parseGisSceneCommand({
        command: 'QUERY_SPATIAL_OBJECT',
        payload: { objectId: 'sp-1', bbox: [120, 30, 121, 31] }
      }).ok
    ).toBe(true);
  });
});
