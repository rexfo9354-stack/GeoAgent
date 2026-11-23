import { describe, expect, it } from 'vitest';
import { coastFix, describeScene, pickCalib, pickMapProduct, visitedCellOverlays } from './globeBindings';

describe('globeBindings', () => {
  it('场景时刻落在生效区间内时选该版磁图', () => {
    const at = Date.parse('2026-06-01T00:00:00');
    const picked = pickMapProduct(
      [
        { id: 1, status: 'CURRENT', name: '旧' },
        {
          id: 2,
          name: '夏',
          version: 'v2',
          validFrom: '2026-05-01 00:00:00',
          validTo: '2026-07-01 00:00:00'
        }
      ],
      at
    );
    expect(picked?.id).toBe(2);
  });

  it('没有生效区间时退回 CURRENT', () => {
    const picked = pickMapProduct(
      [
        { id: 3, status: 'GRAY' },
        { id: 4, status: 'CURRENT' }
      ],
      Date.now()
    );
    expect(picked?.id).toBe(4);
  });

  it('拒绝已驳回的标定', () => {
    const at = Date.parse('2026-06-01T00:00:00');
    const picked = pickCalib(
      [
        { id: 1, deviceId: 9, status: 'REJECTED', rejectReason: '残差大', validFrom: '2026-01-01 00:00:00' },
        { id: 2, deviceId: 9, status: 'CURRENT', residualRms: 1.2, validFrom: '2026-05-01 00:00:00' },
        { id: 3, deviceId: 8, status: 'CURRENT', validFrom: '2026-05-01 00:00:00' }
      ],
      9,
      at
    );
    expect(picked?.id).toBe(2);
  });

  it('向北 10 m/s、丢失 10 秒时纬度增加且标成推估', () => {
    const fix = coastFix({
      lon: 121.5,
      lat: 31.2,
      headingDeg: 0,
      speedMs: 10,
      fixMs: 0,
      nowMs: 10_000
    });
    expect(fix.estimated).toBe(true);
    expect(fix.stalled).toBe(false);
    expect(fix.lat).toBeCloseTo(31.2 + 100 / 111320, 8);
    expect(fix.lon).toBeCloseTo(121.5, 6);
  });

  it('超过 20 秒不再外推', () => {
    const fix = coastFix({
      lon: 121.5,
      lat: 31.2,
      headingDeg: 90,
      speedMs: 10,
      fixMs: 0,
      nowMs: 25_000
    });
    expect(fix.stalled).toBe(true);
    expect(fix.estimated).toBe(false);
    expect(fix.lat).toBe(31.2);
  });

  it('实测点按格去重', () => {
    const cells = visitedCellOverlays(
      [
        { lon: 121.5, lat: 31.2 },
        { lon: 121.50001, lat: 31.20001 },
        { lon: 121.51, lat: 31.21 }
      ],
      121.5,
      31.2,
      50
    );
    expect(cells.length).toBe(2);
    expect(cells[0].objType).toBe('coverage_live');
  });

  it('色面为 ΔF 时写明主场已扣、日变未接', () => {
    const facts = describeScene({
      product: { name: '浦东', version: 'v3', status: 'CURRENT', uncertaintyM: 12, driftParams: '{"model":"linear","rate":"0.2"}' },
      grid: {
        originLon: 121.5,
        originLat: 31.2,
        cols: 2,
        rows: 2,
        cellM: 50,
        values: [1, 1, 1, 1],
        field: 'deltaF',
        unit: 'nT',
        crs: 'EPSG:4326',
        rampId: 'delta-surface',
        magFrame: 'IGRF-14'
      },
      calib: { id: 2, residualRms: 1.25, version: 'c1' },
      kp: { latestKp: 6, stormWindow: true },
      sigmaCount: 3,
      sigmaSkipped: 1,
      liveCells: 4,
      diurnalStations: 0,
      fix: null,
      scope: '租户 A'
    });
    expect(facts.product).toContain('v3');
    expect(facts.uncertainty).toContain('12');
    expect(facts.drift).toContain('linear');
    expect(facts.frames).toContain('IGRF-14');
    expect(facts.field).toContain('主场已扣 IGRF');
    expect(facts.field).toContain('日变改正未接入');
    expect(facts.kpStorm).toBe(true);
    expect(facts.scope).toBe('租户 A');
  });
});
