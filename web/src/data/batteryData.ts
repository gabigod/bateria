// Dados do monitor Volt — séries determinísticas por dia (demo sem backend).

export interface DataPoint {
  /** HH:MM (eixo X no modo dia) */
  time: string;
  /** epoch ms (eixo X no modo semana/personalizado) */
  timestamp: number;
  level: number;
  temperature: number;
  voltage: number;
  /** mA — negativo na descarga, positivo na carga */
  current: number;
  /** W */
  power: number;
}

export interface AppUsage {
  name: string;
  usage: number;
  color: string;
  percentage: number;
}

export interface DaySummary {
  label: string;
  date: string;
  minLevel: number;
  maxLevel: number;
  maxTemp: number;
  minTemp: number;
  avgTemp: number;
  /** mA (negativo = descarga) */
  avgCurrent: number;
  /** % descarregado no dia */
  totalDrain: number;
  /** horas de tela */
  screenTime: number;
  charges: number;
  cycleCount: number;
}

export interface ChargingSession {
  id: number;
  date: string;
  chargerType: string;
  speed: string;
  startLevel: number;
  endLevel: number;
  duration: string;
  energyAdded: number;
  maxTemp: number;
}

/** PRNG determinístico (mulberry32) — mesma série em cada render. */
function rng(seed: number): () => number {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const STEP_MS = 5 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;

function startOfDay(offset: number): number {
  const d = new Date();
  d.setHours(0, 0, 0, 0);
  d.setDate(d.getDate() - offset);
  return d.getTime();
}

function fmtTime(ts: number): string {
  const d = new Date(ts);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

function clamp(v: number, lo: number, hi: number): number {
  return Math.min(hi, Math.max(lo, v));
}

/** Interpola os âncoras do nível ao longo do dia (frações do período). */
function levelAt(f: number, anchors: { f: number; v: number }[]): number {
  if (f <= anchors[0].f) return anchors[0].v;
  for (let i = 1; i < anchors.length; i++) {
    if (f <= anchors[i].f) {
      const a = anchors[i - 1];
      const b = anchors[i];
      const t = (f - a.f) / Math.max(1e-9, b.f - a.f);
      return a.v + (b.v - a.v) * t;
    }
  }
  return anchors[anchors.length - 1].v;
}

function generateDay(offset: number): DataPoint[] {
  const start = startOfDay(offset);
  const now = Date.now();
  const end = offset === 0 ? Math.max(start + STEP_MS, Math.min(now, start + DAY_MS - 1)) : start + DAY_MS - 1;
  const span = end - start;
  if (span <= 0) return [];

  const rand = rng(1013 + offset * 7919);

  // Hoje: bloco de carga proporcional ao tempo decorrido (garante dados de carga).
  // Dias passados: carga no fim da tarde.
  const chargeFrom = offset === 0 ? 0.58 : 0.66;
  const chargeTo = offset === 0 ? 0.7 : 0.76;

  let levelA: number;
  let levelB: number;
  let levelC: number;
  let levelD: number;
  if (offset === 0) {
    levelA = 90;
    levelB = 62;
    levelC = 88;
    levelD = 56;
  } else {
    levelA = Math.round(62 + rand() * 33);
    levelB = Math.round(clamp(levelA - (18 + rand() * 26), 14, 92));
    levelC = Math.round(clamp(levelB + 28 + rand() * 36, levelB + 12, 97));
    levelD = Math.round(clamp(levelC - (24 + rand() * 34), 8, levelC - 8));
  }

  const anchors = [
    { f: 0, v: levelA },
    { f: chargeFrom, v: levelB },
    { f: chargeTo, v: levelC },
    { f: 1, v: levelD },
  ];

  const points: DataPoint[] = [];
  for (let t = start; t <= end; t += STEP_MS) {
    const f = (t - start) / span;
    const inCharge = f >= chargeFrom && f <= chargeTo;
    const cf = inCharge ? (f - chargeFrom) / Math.max(1e-9, chargeTo - chargeFrom) : 0;
    const level = Math.round(levelAt(f, anchors) * 10) / 10;

    let current: number;
    let temperature: number;
    let voltage: number;

    if (inCharge) {
      // CC/CV: corrente cai ao longo da carga
      current = Math.round(2400 - 1450 * cf + (rand() - 0.5) * 160);
      temperature = 31 + Math.sin(Math.PI * cf) * 7 + (rand() - 0.5) * 1.2;
      voltage = 4130 + cf * 160 + (rand() - 0.5) * 30;
    } else {
      current = -Math.round(180 + rand() * 270);
      const heat = (100 - level) / 100;
      temperature = 30.5 + heat * 8 + (rand() - 0.5) * 2.2;
      if (rand() < 0.02) temperature += 4.5; // uso intenso
      voltage = 3700 + level * 4.4 + (rand() - 0.5) * 40;
    }

    temperature = Math.round(temperature * 10) / 10;
    voltage = Math.round(voltage);
    const power = Math.round(Math.abs((current * voltage) / 1_000_000) * 100) / 100;

    points.push({ time: fmtTime(t), timestamp: t, level, temperature, voltage, current, power });
  }
  return points;
}

const dayCache = new Map<number, DataPoint[]>();

export function getDayPoints(offset: number): DataPoint[] {
  const hit = dayCache.get(offset);
  if (hit) return hit;
  const pts = generateDay(offset);
  dayCache.set(offset, pts);
  return pts;
}

/** Pontos entre dois offsets (0 = hoje, números maiores = mais antigos), em ordem cronológica. */
export function getRangePoints(a: number, b: number): DataPoint[] {
  const lo = Math.min(a, b);
  const hi = Math.max(a, b);
  const out: DataPoint[] = [];
  for (let off = hi; off >= lo; off--) {
    out.push(...getDayPoints(off));
  }
  return out;
}

function dayLabel(offset: number): string {
  if (offset === 0) return 'Hoje';
  if (offset === 1) return 'Ontem';
  const d = new Date();
  d.setDate(d.getDate() - offset);
  return d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' });
}

function dayDate(offset: number): string {
  const d = new Date();
  d.setDate(d.getDate() - offset);
  return d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric' });
}

const summaryCache: DaySummary[] | null = null;

function buildSummaries(): DaySummary[] {
  const out: DaySummary[] = [];
  for (let offset = 0; offset < 30; offset++) {
    const pts = getDayPoints(offset);
    if (!pts.length) continue;
    const levels = pts.map(p => p.level);
    const temps = pts.map(p => p.temperature);
    const discharge = pts.filter(p => p.current < 0);
    const currents = (discharge.length ? discharge : pts).map(p => p.current);
    const rand = rng(555 + offset * 104729);

    const startLevel = levels[0];
    const endLevel = levels[levels.length - 1];
    const inChargePts = pts.length > 2 ? pts.filter((p, i) => i > 0 && p.current > 0) : [];
    const chargeGain = inChargePts.length
      ? Math.max(...inChargePts.map(p => p.level)) - Math.min(...inChargePts.map(p => p.level))
      : 0;
    const totalDrain = Math.round(
      clamp(startLevel - endLevel + Math.max(0, chargeGain), 0, 100)
    );

    out.push({
      label: dayLabel(offset),
      date: dayDate(offset),
      minLevel: Math.round(Math.min(...levels)),
      maxLevel: Math.round(Math.max(...levels)),
      maxTemp: Math.round(Math.max(...temps) * 10) / 10,
      minTemp: Math.round(Math.min(...temps) * 10) / 10,
      avgTemp: Math.round((temps.reduce((a, b) => a + b, 0) / temps.length) * 10) / 10,
      avgCurrent: Math.round(currents.reduce((a, b) => a + b, 0) / currents.length),
      totalDrain,
      screenTime: Math.round((2.6 + rand() * 4) * 10) / 10,
      charges: rand() < 0.22 ? 2 : 1,
      cycleCount: rand() < 0.45 ? 1 : 0,
    });
  }
  return out;
}

let summaries: DaySummary[] | null = summaryCache;

export function getAllSummaries(): DaySummary[] {
  if (!summaries) summaries = buildSummaries();
  return summaries;
}

export function getAppUsage(): AppUsage[] {
  return [
    { name: 'YouTube', usage: 34, color: '#ef4444', percentage: 34 },
    { name: 'Chrome', usage: 22, color: '#3b82f6', percentage: 22 },
    { name: 'Instagram', usage: 18, color: '#a855f7', percentage: 18 },
    { name: 'WhatsApp', usage: 15, color: '#22c55e', percentage: 15 },
    { name: 'Outros', usage: 11, color: '#eab308', percentage: 11 },
  ];
}

export function getChargingSessions(): ChargingSession[] {
  return [
    { id: 1, date: 'Hoje, 14:30', chargerType: 'USB-C PD 25W', speed: 'Rápido', startLevel: 15, endLevel: 85, duration: '1h 12min', energyAdded: 3150, maxTemp: 38.2 },
    { id: 2, date: 'Ontem, 21:04', chargerType: 'USB-C PD 25W', speed: 'Rápido', startLevel: 22, endLevel: 100, duration: '1h 41min', energyAdded: 3480, maxTemp: 39.1 },
    { id: 3, date: 'Ontem, 07:12', chargerType: 'Cabo USB-A', speed: 'Normal', startLevel: 48, endLevel: 92, duration: '1h 05min', energyAdded: 1970, maxTemp: 35.4 },
    { id: 4, date: '10/12, 19:47', chargerType: 'USB-C PD 25W', speed: 'Rápido', startLevel: 18, endLevel: 100, duration: '1h 38min', energyAdded: 3610, maxTemp: 40.1 },
    { id: 5, date: '10/12, 06:58', chargerType: 'Cabo USB-A', speed: 'Normal', startLevel: 55, endLevel: 95, duration: '52min', energyAdded: 1790, maxTemp: 34.8 },
    { id: 6, date: '09/12, 20:31', chargerType: 'USB-C PD 25W', speed: 'Rápido', startLevel: 12, endLevel: 88, duration: '1h 22min', energyAdded: 3320, maxTemp: 37.6 },
  ];
}
