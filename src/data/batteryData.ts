export interface DataPoint {
  timestamp: number; // Unix ms
  time: string;
  level: number;
  temperature: number;
  voltage: number;
  current: number;    // mA (negative = discharging, positive = charging)
  power: number;      // W
}

export interface DaySummary {
  date: string;       // YYYY-MM-DD
  label: string;
  avgTemp: number;
  maxTemp: number;
  minTemp: number;
  avgLevel: number;
  minLevel: number;
  maxLevel: number;
  avgCurrent: number;
  avgVoltage: number;
  totalDrain: number; // %
  screenTime: number; // hours
  charges: number;
  cycleCount: number;
}

// Seed-based pseudo random for reproducible data
function seededRand(seed: number) {
  let s = seed;
  return () => {
    s = (s * 1664525 + 1013904223) & 0xffffffff;
    return (s >>> 0) / 0xffffffff;
  };
}

function generateDayData(dayOffset: number, startLevel: number): DataPoint[] {
  const rand = seededRand(dayOffset * 999983 + 12345);
  const now = new Date();
  now.setHours(0, 0, 0, 0);
  const dayStart = now.getTime() - dayOffset * 86400000;

  const points: DataPoint[] = [];
  let level = startLevel;
  let isCharging = false;
  let chargeTarget = 0;

  for (let min = 0; min < 1440; min += 5) {
    const ts = dayStart + min * 60000;
    const d = new Date(ts);
    const h = d.getHours();

    // Simulate charging sessions
    if (!isCharging && level < 20 + rand() * 15) {
      isCharging = true;
      chargeTarget = 70 + rand() * 30;
    }
    if (isCharging && level >= chargeTarget) {
      isCharging = false;
    }

    // Realistic activity patterns
    const isNight = h >= 1 && h < 7;
    const isPeak = (h >= 8 && h < 12) || (h >= 18 && h < 23);
    const baseUsage = isNight ? 0.1 : isPeak ? 0.6 : 0.35;
    const usageVariance = (rand() - 0.5) * 0.3;
    const drainRate = (baseUsage + usageVariance) * (5 / 60); // per 5 min

    if (isCharging) {
      const chargeRate = level < 80 ? (2.5 + rand() * 1.5) * (5 / 60) : (0.8 + rand() * 0.5) * (5 / 60);
      level = Math.min(100, level + chargeRate);
    } else {
      level = Math.max(0, level - drainRate);
    }

    // Temperature model
    const baseTempByHour = 24 + Math.sin((h - 6) / 24 * Math.PI * 2) * 4;
    const activityTemp = isCharging ? 8 + rand() * 6 : isPeak ? 5 + rand() * 7 : rand() * 4;
    const temperature = baseTempByHour + activityTemp + (rand() - 0.5) * 2;

    // Voltage model (simplified Li-ion curve)
    const v = level / 100;
    const voltage = 3400 + (v < 0.1 ? v * 1500 : v < 0.9 ? 300 + v * 600 : 840 + (v - 0.9) * 1600);

    // Current
    const current = isCharging
      ? (level < 80 ? 1800 + rand() * 1200 : 400 + rand() * 600)
      : -(80 + rand() * 500 + (isPeak ? 200 : 0));
    const power = (Math.abs(current) * voltage) / 1_000_000;

    const pad = (n: number) => n.toString().padStart(2, '0');
    const time = `${pad(h)}:${pad(d.getMinutes())}`;

    points.push({
      timestamp: ts,
      time,
      level: Math.round(level * 10) / 10,
      temperature: Math.round(temperature * 10) / 10,
      voltage: Math.round(voltage),
      current: Math.round(isCharging ? current : current),
      power: Math.round(power * 100) / 100,
    });
  }

  return points;
}

function getDayLabel(offset: number): string {
  if (offset === 0) return 'Hoje';
  if (offset === 1) return 'Ontem';
  const d = new Date();
  d.setDate(d.getDate() - offset);
  return d.toLocaleDateString('pt-BR', { weekday: 'short', day: 'numeric', month: 'short' });
}

function getDateStr(offset: number): string {
  const d = new Date();
  d.setDate(d.getDate() - offset);
  return d.toISOString().split('T')[0];
}

function summarize(points: DataPoint[], offset: number): DaySummary {
  const temps = points.map(p => p.temperature);
  const levels = points.map(p => p.level);
  const voltages = points.map(p => p.voltage);
  const avg = (arr: number[]) => arr.reduce((a, b) => a + b, 0) / arr.length;

  const dischargePoints = points.filter(p => p.current < 0);
  const chargeEvents = points.filter((p, i) => i > 0 && points[i - 1].current < 0 && p.current > 0).length;

  return {
    date: getDateStr(offset),
    label: getDayLabel(offset),
    avgTemp: Math.round(avg(temps) * 10) / 10,
    maxTemp: Math.round(Math.max(...temps) * 10) / 10,
    minTemp: Math.round(Math.min(...temps) * 10) / 10,
    avgLevel: Math.round(avg(levels) * 10) / 10,
    minLevel: Math.round(Math.min(...levels) * 10) / 10,
    maxLevel: Math.round(Math.max(...levels) * 10) / 10,
    avgCurrent: Math.round(avg(dischargePoints.map(p => p.current))),
    avgVoltage: Math.round(avg(voltages)),
    totalDrain: Math.round((Math.max(...levels) - Math.min(...levels)) * 10) / 10,
    screenTime: Math.round((3 + Math.random() * 4) * 10) / 10,
    charges: Math.max(1, chargeEvents),
    cycleCount: Math.round((Math.max(...levels) - Math.min(...levels)) / 100 * 10) / 10,
  };
}

// Generate 30 days of data
const ALL_DAYS: DataPoint[][] = [];
const DAY_SUMMARIES: DaySummary[] = [];

let levelCarry = 65;
for (let i = 29; i >= 0; i--) {
  const dayData = generateDayData(i, levelCarry);
  ALL_DAYS[i] = dayData;
  DAY_SUMMARIES[i] = summarize(dayData, i);
  levelCarry = dayData[dayData.length - 1].level;
}

export function getDayPoints(dayOffset: number): DataPoint[] {
  if (dayOffset < 0 || dayOffset > 29) return [];
  return ALL_DAYS[dayOffset] ?? [];
}

export function getDaySummary(dayOffset: number): DaySummary {
  return DAY_SUMMARIES[dayOffset] ?? DAY_SUMMARIES[0];
}

export function getAllSummaries(): DaySummary[] {
  return DAY_SUMMARIES;
}

export function getWeekSummary(weekOffset: number = 0) {
  const start = weekOffset * 7;
  const end = start + 7;
  const days = DAY_SUMMARIES.slice(start, end);
  const avg = (arr: number[]) => arr.reduce((a, b) => a + b, 0) / arr.length;
  return {
    days,
    avgTemp: Math.round(avg(days.map(d => d.avgTemp)) * 10) / 10,
    maxTemp: Math.max(...days.map(d => d.maxTemp)),
    avgLevel: Math.round(avg(days.map(d => d.avgLevel)) * 10) / 10,
    totalCycles: Math.round(days.reduce((a, d) => a + d.cycleCount, 0) * 10) / 10,
    avgScreenTime: Math.round(avg(days.map(d => d.screenTime)) * 10) / 10,
  };
}

export function getMonthPoints(): DataPoint[] {
  // Return one point per 30min across all days (downsampled)
  return ALL_DAYS.flatMap(day => day.filter((_, i) => i % 6 === 0));
}

export function getRangePoints(fromOffset: number, toOffset: number): DataPoint[] {
  const points: DataPoint[] = [];
  for (let i = toOffset; i >= fromOffset; i--) {
    if (ALL_DAYS[i]) {
      points.push(...ALL_DAYS[i]);
    }
  }
  return points;
}

export function getAppUsage() {
  return [
    { name: 'Tela (Sistema)', usage: 450, percentage: 28, color: '#22c55e' },
    { name: 'YouTube', usage: 320, percentage: 20, color: '#ef4444' },
    { name: 'Instagram', usage: 210, percentage: 13, color: '#a855f7' },
    { name: 'WhatsApp', usage: 180, percentage: 11, color: '#22c55e' },
    { name: 'Chrome', usage: 150, percentage: 9, color: '#3b82f6' },
    { name: 'Spotify', usage: 120, percentage: 8, color: '#1db954' },
    { name: 'TikTok', usage: 95, percentage: 6, color: '#ff0050' },
    { name: 'Outros', usage: 75, percentage: 5, color: '#6b7280' },
  ];
}

export function getChargingSessions() {
  return [
    { id: 1, date: 'Hoje, 14:30', startLevel: 15, endLevel: 85, duration: '1h 12min', speed: 'Rápido', chargerType: 'USB-C PD 25W', energyAdded: 3150, maxTemp: 38.2 },
    { id: 2, date: 'Hoje, 08:00', startLevel: 42, endLevel: 100, duration: '1h 35min', speed: 'Normal', chargerType: 'USB-C 15W', energyAdded: 2610, maxTemp: 35.1 },
    { id: 3, date: 'Ontem, 22:15', startLevel: 8, endLevel: 100, duration: '2h 05min', speed: 'Rápido', chargerType: 'USB-C PD 25W', energyAdded: 4140, maxTemp: 39.8 },
    { id: 4, date: 'Ontem, 12:00', startLevel: 25, endLevel: 60, duration: '0h 45min', speed: 'Normal', chargerType: 'USB-A 10W', energyAdded: 1575, maxTemp: 33.5 },
    { id: 5, date: '2 dias atrás', startLevel: 5, endLevel: 95, duration: '1h 55min', speed: 'Rápido', chargerType: 'USB-C PD 25W', energyAdded: 4050, maxTemp: 40.1 },
    { id: 6, date: '3 dias atrás', startLevel: 30, endLevel: 100, duration: '1h 40min', speed: 'Normal', chargerType: 'USB-C 15W', energyAdded: 3150, maxTemp: 36.7 },
  ];
}
