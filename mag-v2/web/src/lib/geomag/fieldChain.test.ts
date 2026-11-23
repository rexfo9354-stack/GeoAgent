import { describe, expect, it } from 'vitest';
import {
  calibrationRms,
  correctVector,
  diurnalAt,
  fitEllipsoid,
  geodeticToEcef,
  reduceField,
  tollesLawson
} from './fieldChain';

describe('fieldChain', () => {
  it('把赤道零高程换到 ECEF 的 X 轴', () => {
    const ecef = geodeticToEcef(0, 0, 0);
    expect(ecef.x).toBeCloseTo(6378137, 0);
    expect(ecef.y).toBeCloseTo(0, 3);
    expect(ecef.z).toBeCloseTo(0, 3);
  });

  it('用 M½(b−b₀) 去掉零偏', () => {
    const out = correctVector([2, 0, 0], {
      b0: [1, 0, 0],
      M: [
        [1, 0, 0],
        [0, 1, 0],
        [0, 0, 1]
      ]
    });
    expect(out?.kind).toBe('C03');
    expect(out?.vector[0]).toBeCloseTo(1, 6);
  });

  it('用 A⁻¹(b−b₀) 去掉刻度', () => {
    const out = correctVector([4, 0, 0], {
      b0: [0, 0, 0],
      A: [
        [2, 0, 0],
        [0, 2, 0],
        [0, 0, 2]
      ]
    });
    expect(out?.kind).toBe('C01');
    expect(out?.vector[0]).toBeCloseTo(2, 6);
  });

  it('单站日变是读数减日均值', () => {
    const out = diurnalAt({ lon: 121, lat: 31 }, [{ lon: 121.1, lat: 31, fNt: 50020, meanNt: 50000 }]);
    expect(out?.value).toBeCloseTo(20, 6);
    expect(out?.stations).toBe(1);
  });

  it('多站日变更靠近的站权重大', () => {
    const out = diurnalAt({ lon: 121, lat: 31 }, [
      { lon: 121.001, lat: 31, fNt: 100, meanNt: 0 },
      { lon: 130, lat: 31, fNt: 0, meanNt: 0 }
    ]);
    expect(out?.value).toBeGreaterThan(90);
  });

  it('Tolles–Lawson 永久项沿方向余弦', () => {
    expect(tollesLawson([3, 0, 0], null, { a: [2, 0, 0], b: Array(9).fill(0) })).toBeCloseTo(2, 6);
  });

  it('椭球拟合还原球心，并能再校正一个测点', () => {
    const samples: Array<[number, number, number]> = [];
    for (let k = 0; k < 30; k++) {
      const th = Math.acos(1 - (2 * (k + 0.5)) / 30);
      const ph = Math.PI * (1 + Math.sqrt(5)) * k;
      samples.push([10 + 5 * Math.sin(th) * Math.cos(ph), 5 * Math.sin(th) * Math.sin(ph), 5 * Math.cos(th)]);
    }
    const fit = fitEllipsoid(samples);
    expect(fit).not.toBeNull();
    expect(fit?.b0[0]).toBeCloseTo(10, 2);
    expect(fit?.b0[1]).toBeCloseTo(0, 2);
    expect(fit?.b0[2]).toBeCloseTo(0, 2);
    const corrected = correctVector([15, 0, 0], { Q: fit?.Q, p: fit?.p });
    expect(corrected?.kind).toBe('C03');
    expect(corrected?.vector[0]).toBeGreaterThan(0);
  });

  it('残差是校正模长相对参考场的均方根', () => {
    expect(calibrationRms([[3, 4, 0]], 4)).toBeCloseTo(1, 6);
  });

  it('三分量和主场都在时给出 ΔT，并写明缺日变', () => {
    const out = reduceField({
      meas: [3, 4, 0],
      at: { lon: 0, lat: 0 },
      fIgrf: 4
    });
    expect(out.deltaT).toBeCloseTo(1, 6);
    expect(out.line).toContain('没有带读数的日变站');
    expect(out.ecef?.x).toBeCloseTo(6378137, 0);
  });
});
