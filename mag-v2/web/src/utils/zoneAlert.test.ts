import { describe, expect, it } from 'vitest';
import { zoneAlertsAt, type ZoneAlertInput } from './zoneAlert';

const box: ZoneAlertInput = {
  id: 1,
  name: '拒止区',
  objType: 'em_sensitive_zone',
  altitudeMin: 40,
  altitudeMax: 120,
  geometry: {
    type: 'Polygon',
    coordinates: [
      [
        [121.0, 31.0],
        [121.01, 31.0],
        [121.01, 31.01],
        [121.0, 31.01],
        [121.0, 31.0]
      ]
    ]
  }
};

const control: ZoneAlertInput = {
  ...box,
  id: 2,
  name: '管制空域',
  objType: 'restricted_zone'
};

const corridor: ZoneAlertInput = {
  id: 3,
  name: '巡检管廊',
  objType: 'airway_corridor',
  altitudeMin: 40,
  altitudeMax: 120,
  widthM: 40,
  geometry: {
    type: 'LineString',
    coordinates: [
      [121.0, 31.0],
      [121.02, 31.0]
    ]
  }
};

const building: ZoneAlertInput = {
  id: 4,
  name: '白膜 B1',
  objType: 'building',
  altitudeMin: 0,
  altitudeMax: 30,
  geometry: {
    type: 'Polygon',
    coordinates: [
      [
        [121.2, 31.2],
        [121.201, 31.2],
        [121.201, 31.201],
        [121.2, 31.201],
        [121.2, 31.2]
      ]
    ]
  }
};

describe('zoneAlertsAt', () => {
  it('飞进电磁敏感区时给出矩形盒', () => {
    const hits = zoneAlertsAt({ lon: 121.005, lat: 31.005, alt: 80 }, [box]);
    expect(hits).toHaveLength(1);
    expect(hits[0].kind).toBe('em');
    expect(hits[0].indices.length).toBe(36);
    expect(hits[0].positions.length).toBe(72);
  });

  it('高度不在区内不算碰到', () => {
    expect(zoneAlertsAt({ lon: 121.005, lat: 31.005, alt: 400 }, [box, control])).toEqual([]);
  });

  it('贴着管控区边界算碰到，远离不算', () => {
    const edge = zoneAlertsAt({ lon: 121.01, lat: 31.005, alt: 80 }, [control]);
    expect(edge.map((h) => h.kind)).toEqual(['control']);
    expect(zoneAlertsAt({ lon: 121.05, lat: 31.005, alt: 80 }, [control])).toEqual([]);
  });

  it('进入管廊宽度内才画走廊矩形', () => {
    const inside = zoneAlertsAt({ lon: 121.01, lat: 31.0001, alt: 90 }, [corridor]);
    expect(inside).toHaveLength(1);
    expect(inside[0].kind).toBe('corridor');
    expect(inside[0].indices.length).toBe(36);
    expect(zoneAlertsAt({ lon: 121.01, lat: 31.01, alt: 90 }, [corridor])).toEqual([]);
  });

  it('碰到建筑才返回建筑盒，航线和其他类型忽略', () => {
    const route: ZoneAlertInput = {
      id: 9,
      objType: 'operation_route',
      geometry: { type: 'LineString', coordinates: [[121.2, 31.2], [121.21, 31.2]] }
    };
    expect(zoneAlertsAt({ lon: 121.2005, lat: 31.2005, alt: 20 }, [building, route])).toHaveLength(1);
    expect(zoneAlertsAt({ lon: 121.2005, lat: 31.2005, alt: 20 }, [building])[0].kind).toBe('building');
    expect(zoneAlertsAt({ lon: 121.0, lat: 31.0, alt: 20 }, [building])).toEqual([]);
  });
});
