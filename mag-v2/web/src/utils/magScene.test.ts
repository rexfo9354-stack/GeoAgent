import { describe, expect, it } from 'vitest';
import {
  alignDeltaT,
  buildSurfaceMesh,
  buildTrackMarkers,
  colorAt,
  decimateIndexed,
  gridFromSamples,
  gridIndexAt,
  parseHomeRing,
  parseRouteVertices,
  parseSurfaceGrid,
  sampleColor,
  ALTITUDE_STOPS
} from './magScene';

describe('magScene', () => {
  it('高度色标两端是青和红', () => {
    expect(colorAt(ALTITUDE_STOPS, 0)).toEqual([0, 212, 255]);
    expect(colorAt(ALTITUDE_STOPS, 1)).toEqual([248, 81, 73]);
    expect(sampleColor(null, 0, 10, ALTITUDE_STOPS)).toEqual([140, 148, 158]);
  });

  it('抽稀保留首尾', () => {
    const idx = decimateIndexed(10, 4);
    expect(idx[0]).toBe(0);
    expect(idx[idx.length - 1]).toBe(9);
    expect(idx.length).toBeLessThanOrEqual(4);
  });

  it('没有半径时不生成 Home', () => {
    expect(parseHomeRing(JSON.stringify({ home: { lon: 121.4, lat: 31.2 } }))).toBeNull();
    expect(parseHomeRing(JSON.stringify({ home: { lon: 121.4, lat: 31.2, radiusM: 40 } }))).toEqual({
      lon: 121.4,
      lat: 31.2,
      radiusM: 40
    });
  });

  it('航线只取顶点，不加密', () => {
    const verts = parseRouteVertices(
      JSON.stringify({
        type: 'LineString',
        coordinates: [
          [121, 31],
          [121.1, 31.1]
        ]
      })
    );
    expect(verts).toHaveLength(2);
    const markers = buildTrackMarkers(verts, [{ id: 9, waypointIndex: 1, lon: 121.2, lat: 31.2, altitude: 50 }], 80);
    expect(markers[1].lon).toBe(121.2);
    expect(markers[1].alt).toBe(50);
  });

  it('超出容差的磁测不涂成 0', () => {
    const deltas = alignDeltaT(
      [{ ts: '2026-01-01T00:00:00Z', lon: 121, lat: 31, altitude: 100 }],
      [{ ts: '2026-01-01T00:00:02Z', lon: 121, lat: 31, alt: 100, magX: 1, magY: 2, magZ: 2 }],
      { toleranceMs: 500, correct: () => 12 }
    );
    expect(deltas).toEqual([null]);
    const hit = alignDeltaT(
      [{ ts: '2026-01-01T00:00:00Z', lon: 121, lat: 31, altitude: 100 }],
      [{ ts: '2026-01-01T00:00:00.200Z', lon: 121, lat: 31, alt: 100, magX: 3, magY: 0, magZ: 4 }],
      {
        toleranceMs: 500,
        correct: (s) => {
          expect(s.fMeas).toBe(5);
          return -7;
        }
      }
    );
    expect(hit).toEqual([-7]);
  });

  it('网格契约缺 values 长度时拒绝', () => {
    expect(
      parseSurfaceGrid({
        surfaceGrid: {
          originLon: 121,
          originLat: 31,
          cols: 2,
          rows: 2,
          cellM: 10,
          field: 'deltaF',
          unit: 'nT',
          crs: 'EPSG:4326',
          rampId: 'delta',
          values: [1, 2, 3]
        }
      })
    ).toBeNull();
  });

  it('起伏面包含顶面、侧壁，超限格有尖峰', () => {
    const grid = parseSurfaceGrid({
      surfaceGrid: {
        originLon: 121.5,
        originLat: 31.2,
        cols: 2,
        rows: 2,
        cellM: 20,
        field: 'deltaF',
        unit: 'nT',
        crs: 'EPSG:4326',
        rampId: 'delta',
        vMin: 0,
        vMax: 10,
        values: [0, 0, 0, 40]
      }
    });
    expect(grid).not.toBeNull();
    const mesh = buildSurfaceMesh(grid!);
    expect(mesh.centerLon).toBeCloseTo(121.5);
    expect(mesh.indices.length).toBe((2 + 8 + 4) * 3);
    expect(mesh.positions.length / 3).toBe(4 + 16 + 5);
    const high = 3;
    const zLow = mesh.positions[2];
    const zHigh = mesh.positions[high * 3 + 2];
    expect(zHigh).toBeGreaterThan(zLow);
    const cell = gridIndexAt(grid!, 10, 10);
    expect(cell).toEqual({ row: 1, col: 1 });
    expect(grid!.values[cell!.row * grid!.cols + cell!.col]).toBe(40);
  });

  it('航迹样本能铺出一块实心网格', () => {
    const grid = gridFromSamples(
      [
        { lon: 121.5, lat: 31.2, value: 80 },
        { lon: 121.51, lat: 31.2, value: 90 },
        { lon: 121.5, lat: 31.21, value: 100 },
        { lon: 121.51, lat: 31.21, value: 110 }
      ],
      { field: 'F', legendTitle: '高度', unit: 'm' }
    );
    expect(grid).not.toBeNull();
    expect(grid!.values).toHaveLength(grid!.cols * grid!.rows);
    expect(grid!.values.every((v) => Number.isFinite(v))).toBe(true);
    expect(grid!.legendTitle).toBe('高度');
    expect(() => buildSurfaceMesh(grid!)).not.toThrow();
  });
});
