import { describe, expect, it } from 'vitest';
import { authorizeTwin, buildTwin, sceneInstant, twinLine } from './twinScene';

describe('twinScene', () => {
  it('钉住的时刻同时覆盖回放和直播', () => {
    expect(sceneInstant({ liveMs: 1, replayMs: 2, pinnedMs: 3, replaying: true })).toBe(3);
    expect(sceneInstant({ liveMs: 1, replayMs: 2, pinnedMs: null, replaying: true })).toBe(2);
    expect(sceneInstant({ liveMs: 1, replayMs: 2, replaying: false })).toBe(1);
  });

  it('范围外的设备不能收成可查询孪生', () => {
    expect(authorizeTwin(4, [1, 2])).toBe(false);
    const twin = buildTwin({
      deviceId: 4,
      sn: 'UAV-4',
      model: '磁测无人机',
      capabilities: '{"sensors":["磁通门"],"payload":"光泵"}',
      calibLabel: '标定 c1',
      scopedIds: [1]
    });
    expect(twin.allowed).toBe(false);
    expect(twinLine(twin)).toContain('不在当前数据范围');
  });

  it('范围内的设备带上传感器、载荷和标定', () => {
    const twin = buildTwin({
      deviceId: 2,
      sn: 'UAV-2',
      model: '磁测无人机',
      capabilities: { sensors: ['磁通门'], payload: '光泵' },
      calibLabel: '标定 c1 · 残差 1.20 nT',
      pose: { lon: 121.5, lat: 31.2, alt: 80 },
      scopedIds: [2]
    });
    const line = twinLine(twin);
    expect(line).toContain('磁通门');
    expect(line).toContain('光泵');
    expect(line).toContain('标定 c1');
    expect(line).toContain('121.50000');
  });
});
