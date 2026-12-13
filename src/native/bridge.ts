// Ponte com o código nativo Android (AndroidBridge injetado como window.AndroidBridge).
// Fora do APK (navegador) usa fallbacks com dados simulados claramente marcados.

export interface BatteryStatus {
  level: number;              // 0..100
  charging: boolean;
  currentMilliAmps: number;   // NEGATIVO = descarregando, POSITIVO = carregando
  temperatureC: number;
  real: boolean;
}

/** Sessão atual: mAh total, taxa %/min, %/h e tempo restante — tudo real. */
export interface CurrentSession {
  level: number;
  charging: boolean;
  currentMilliAmps: number;
  temperatureC: number;
  mahTotal: number;        // mAh da sessão: NEGATIVO = descarregando, POSITIVO = carregando
  pctPerMin: number;       // %/min (sinal: + subindo, − descendo)
  pctPerHour: number;      // %/h (sinal: + subindo, − descendo)
  minutesLeft: number;     // min até 100% (carregando) ou 0% (descarregando); -1 = indeterminado
  real: boolean;
}

export interface DaySample {
  timestamp: number;
  time: string;
  level: number;
  temperature: number;
  current: number;   // mA, negativo = descarregando
}

export interface DaySummary {
  date: string;
  label: string;
  avgTemp: number;
  maxTemp: number;
  minTemp: number;
  avgLevel: number;
  minLevel: number;
  maxLevel: number;
  avgCurrent: number;
  totalDrain: number;
  screenTime: number;
  charges: number;
  cycleCount: number;
  real: boolean;
}

export interface ChargingSession {
  id: string;
  date: string;
  startLevel: number;
  endLevel: number;
  durationMin: number;
  speed: string;
  chargerType: string;
  energyAddedMah: number;
  maxTemp: number;
  avgCurrent: number;
  real: boolean;
}

export interface HealthInfo {
  cycleCount: number;
  healthPercent: number;
  designCapacity: number;
  estimatedCapacity: number;
  real: boolean;
}

declare global {
  interface Window {
    AndroidBridge?: {
      getBatteryStatus(): string;
      getCurrentSession(): string;
      getDaySamples(offset: number): string;
      getDailySummaries(days: number): string;
      getChargingSessions(maxSessions: number): string;
      getHealthInfo(): string;
    };
  }
}

export const isNative = () => typeof window !== 'undefined' && !!window.AndroidBridge;

// ---- Bateria (instantâneo) ----

type BatteryManagerLike = { level: number; charging: boolean };

let webBattery: BatteryManagerLike | null = null;
async function getWebBattery(): Promise<BatteryManagerLike | null> {
  if (webBattery) return webBattery;
  try {
    const nav = navigator as Navigator & { getBattery?: () => Promise<BatteryManagerLike> };
    if (nav.getBattery) {
      webBattery = await nav.getBattery();
      return webBattery;
    }
  } catch { /* indisponível */ }
  return null;
}

export async function getBatteryStatus(): Promise<BatteryStatus> {
  if (isNative()) {
    try {
      const s = JSON.parse(window.AndroidBridge!.getBatteryStatus());
      return {
        level: Math.round(Number(s.level) || 0),
        charging: !!s.charging,
        currentMilliAmps: Number(s.currentMilliAmps) || 0,
        temperatureC: Number(s.temperatureC) || 0,
        real: true,
      };
    } catch { /* cai para o fallback */ }
  }

  const b = await getWebBattery();
  if (b) {
    return {
      level: Math.round(b.level * 100),
      charging: b.charging,
      currentMilliAmps: 0,
      temperatureC: 0,
      real: false,
    };
  }

  // Navegador sem API: demo coerente (negativo = descarregando)
  return {
    level: 56,
    charging: false,
    currentMilliAmps: -432,
    temperatureC: 33.5,
    real: false,
  };
}

// ---- Sessão atual (mAh total, %/min, tempo restante) ----

export function getCurrentSession(): CurrentSession {
  if (isNative()) {
    try {
      const s = JSON.parse(window.AndroidBridge!.getCurrentSession());
      return { ...s, real: true };
    } catch { /* fallback */ }
  }
  return {
    level: 56, charging: false, currentMilliAmps: -432, temperatureC: 33.5,
    mahTotal: -1180, pctPerMin: -0.062, pctPerHour: -3.7, minutesLeft: 903,
    real: false,
  };
}

// ---- Histórico real (APK) ----

const pad2 = (n: number) => n.toString().padStart(2, '0');
const timeOf = (ts: number) => {
  const d = new Date(ts);
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
};

export function getDaySamples(offset: number): DaySample[] {
  if (isNative()) {
    try {
      const raw = JSON.parse(window.AndroidBridge!.getDaySamples(offset)) as Array<
        { ts: number; level: number; temperature: number; current: number }
      >;
      return raw.map(s => ({
        timestamp: s.ts,
        time: timeOf(s.ts),
        level: s.level,
        temperature: s.temperature,
        current: s.current,
      }));
    } catch { /* fallback */ }
  }
  return [];
}

export function getDailySummaries(days = 30): DaySummary[] {
  if (isNative()) {
    try {
      const list = JSON.parse(window.AndroidBridge!.getDailySummaries(days)) as DaySummary[];
      return list.map(s => ({ ...s, real: true }));
    } catch { /* fallback */ }
  }
  return [];
}

export function getChargingSessions(max = 10): ChargingSession[] {
  if (isNative()) {
    try {
      const list = JSON.parse(window.AndroidBridge!.getChargingSessions(max)) as ChargingSession[];
      return list.map(s => ({ ...s, real: true }));
    } catch { /* fallback */ }
  }
  return [];
}

export function getHealthInfo(): HealthInfo | null {
  if (isNative()) {
    try {
      const h = JSON.parse(window.AndroidBridge!.getHealthInfo()) as HealthInfo;
      return { ...h, real: true };
    } catch { /* fallback */ }
  }
  return null;
}

// Utilidades de cor dinâmica (verde -> amarelo -> vermelho)

/** Cor hex para um valor normalizado 0..1 (0 = tranquilo/verde, 1 = crítico/vermelho). */
export function dynamicColor(v: number): string {
  const t = Math.max(0, Math.min(1, v));
  if (t <= 0.5) {
    // verde #22c55e -> amarelo #facc15
    const k = t / 0.5;
    return lerp('#22c55e', '#facc15', k);
  }
  // amarelo #facc15 -> vermelho #ef4444
  const k = (t - 0.5) / 0.5;
  return lerp('#facc15', '#ef4444', k);
}

function lerp(a: string, b: string, k: number): string {
  const pa = [1, 3, 5].map(i => parseInt(a.slice(i, i + 2), 16));
  const pb = [1, 3, 5].map(i => parseInt(b.slice(i, i + 2), 16));
  const p = pa.map((x, i) => Math.round(x + (pb[i] - x) * k));
  return `#${p.map(x => x.toString(16).padStart(2, '0')).join('')}`;
}

/** Gradiente CSS da barra: esmaece do trilho escuro até a cor forte na ponta. */
export function barGradient(color: string): string {
  return `linear-gradient(90deg, ${color}33 0%, ${color}88 55%, ${color} 100%)`;
}

// Normalizações (0..1) para as barras — como no AccuBattery
export const normCurrent = (mA: number) => Math.min(1, Math.abs(mA) / 1200);   // 1200 mA = crítico
export const normTemp = (c: number) => Math.max(0, Math.min(1, (c - 25) / 20)); // 25°C verde, 45°C vermelho
export const normUsagePerHour = (p: number) => Math.min(1, Math.abs(p) / 25);   // 25 %/h = crítico

/** Formata minutos em "1h 23min". */
export const fmtDuration = (min: number) => {
  const h = Math.floor(min / 60);
  const m = Math.round(min % 60);
  return h > 0 ? `${h}h ${m}min` : `${m}min`;
};
