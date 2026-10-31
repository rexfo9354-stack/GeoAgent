import { describe, expect, it } from 'vitest';
import {
  bearingDeg,
  fovFromZoom,
  gimbalFootprint,
  headingFromTrack,
  poseAtTrack,
  trackFromRoute
} from './gimbalFootprint';

describe('gimbalFootprint', () => {
  it('变焦越大水平视场越窄', () => {
    const wide = fovFromZoom(1);
    const tight = fovFromZoom(4);
    expect(wide.hfov).toBeGreaterThan(tight.hfov);
    expect(wide.vfov).toBeLessThan(wide.hfov);
  });

  it('正北方位角接近 0', () => {
    const b = bearingDeg(121.47, 31.23, 121.47, 31.24);
    expect(Math.abs(b)).toBeLessThan(1);
  });

  it('没有航向时用下一点方位角', () => {
    const h = headingFromTrack(
      [
        { lon: 121.47, lat: 31.23, heading: null },
        { lon: 121.48, lat: 31.23, heading: null }
      ],
      0
    );
    expect(h).toBeGreaterThan(80);
    expect(h).toBeLessThan(100);
  });

  it('正俯视时拍摄范围落在飞机周围', () => {
    const ring = gimbalFootprint({
      lon: 121.47,
      lat: 31.23,
      alt: 120,
      heading: 0,
      pan: 0,
      tilt: -90,
      hfov: 60,
      vfov: 46
    });
    expect(ring).toHaveLength(4);
    for (const [lon, lat] of ring) {
      expect(Math.abs(lon - 121.47)).toBeLessThan(0.01);
      expect(Math.abs(lat - 31.23)).toBeLessThan(0.01);
    }
  });

  it('把航线加密成播放点', () => {
    const pts = trackFromRoute(
      JSON.stringify({ type: 'LineString', coordinates: [[121.4, 31.2], [121.5, 31.2]] }),
      100
    );
    expect(pts.length).toBeGreaterThan(2);
    expect(pts[0].lon).toBeCloseTo(121.4);
    expect(pts[pts.length - 1].lon).toBeCloseTo(121.5);
    expect(pts[0].altitude).toBe(100);
  });

  it('东向和西向的地面四边形都朝上', () => {
    for (const heading of [0, 90, 180, 270]) {
      const ring = gimbalFootprint({
        lon: 103.95,
        lat: 29.83,
        alt: 620,
        heading,
        pan: 0,
        tilt: -55,
        hfov: 62,
        vfov: 48
      });
      expect(ring).toHaveLength(4);
      let area = 0;
      for (let i = 0; i < ring.length; i++) {
        const [x1, y1] = ring[i];
        const [x2, y2] = ring[(i + 1) % ring.length];
        area += x1 * y2 - x2 * y1;
      }
      expect(area).toBeGreaterThan(0);
    }
  });

  it('朝上看时没有地面交点', () => {
    const ring = gimbalFootprint({
      lon: 121.47,
      lat: 31.23,
      alt: 80,
      heading: 0,
      pan: 0,
      tilt: 20,
      hfov: 50,
      vfov: 38
    });
    expect(ring).toEqual([]);
  });

  it('浮点游标在相邻航点间插值', () => {
    const pose = poseAtTrack(
      [
        { lon: 121.0, lat: 31.0, altitude: 100, heading: 0 },
        { lon: 121.2, lat: 31.0, altitude: 140, heading: 90 }
      ],
      0.5
    );
    expect(pose).not.toBeNull();
    expect(pose!.lon).toBeCloseTo(121.1);
    expect(pose!.lat).toBeCloseTo(31.0);
    expect(pose!.alt).toBeCloseTo(120);
    expect(pose!.heading).toBeCloseTo(45);
  });
});
