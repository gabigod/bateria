// Ponte com o código nativo Android (AndroidBridge injetado como window.AndroidBridge).
// Fora do APK (navegador) usa fallbacks com dados simulados claramente marcados.

export interface BatteryStatus {
  level: number;              // 0..100
  charging: boolean;
  currentMilliAmps: number;   // NEGATIVO = descarregando, POSITIVO = carregando
  temperatureC: number;
  voltageMilliVolts: number;
  powerW: number;             // mesmo sinal da corrente (−W = saindo da bateria)
  real: boolean;
}

export interface AppUsageEntry {
  packageName: string;
  appName: string;
  foregroundMinutes: number;
  batteryPercent: number;
  real: boolean;
  color?: string;
}

export interface DaySample {
  timestamp: number;
  time: string;
  level: number;
  temperature: number;
  voltage: number;
  current: number;   // mA, negativo = descarregando
  power: number;     // W, mesmo sinal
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
  avgVoltage: number;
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
      hasUsagePermission(): boolean;
      openUsageAccessSettings(): void;
      getDaySamples(offset: number): string;
      getDailySummaries(days: number): string;
      getChargingSessions(maxSessions: number): string;
      getHealthInfo(): string;
      getAppUsage(hours: number): string;
    };
  }
}

export const isNative = () => typeof window !== 'undefined' && !!window.AndroidBridge;

/** Potência com o MESMO sinal da corrente: corrente negativa => W negativo. */
export const powerW = (currentMa: number, voltageMv: number) =>
  (currentMa * voltageMv) / 1_000_000;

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
      const currentMa = Number(s.currentMilliAmps) || 0;
      const voltageMv = Number(s.voltageMilliVolts) || 0;
      return {
        level: Math.round(Number(s.level) || 0),
        charging: !!s.charging,
        currentMilliAmps: currentMa,
        temperatureC: Number(s.temperatureC) || 0,
        voltageMilliVolts: voltageMv,
        powerW: powerW(currentMa, voltageMv),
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
      voltageMilliVolts: 0,
      powerW: 0,
      real: false,
    };
  }

  // Navegador sem API: demo coerente (negativo = descarregando)
  return {
    level: 56,
    charging: false,
    currentMilliAmps: -432,
    temperatureC: 33.5,
    voltageMilliVolts: 3912,
    powerW: -1.69,
    real: false,
  };
}

// ---- Uso por app ----

const DEMO_APP_USAGE: AppUsageEntry[] = [
  { packageName: 'com.social.app', appName: 'Redes sociais', foregroundMinutes: 96, batteryPercent: 34, real: false },
  { packageName: 'com.video.app', appName: 'Vídeos', foregroundMinutes: 61, batteryPercent: 22, real: false },
  { packageName: 'com.google.android.apps.maps', appName: 'Mapas', foregroundMinutes: 24, batteryPercent: 14, real: false },
  { packageName: 'com.chrome.dev', appName: 'Navegador', foregroundMinutes: 38, batteryPercent: 12, real: false },
  { packageName: 'com.game.app', appName: 'Jogos', foregroundMinutes: 12, batteryPercent: 10, real: false },
  { packageName: 'outros', appName: 'Outros apps', foregroundMinutes: 43, batteryPercent: 8, real: false },
];

const USAGE_COLORS = ['#22c55e', '#06b6d4', '#eab308', '#ef4444', '#a855f7', '#3b82f6', '#f97316', '#ec4899', '#14b8a6', '#8b5cf6'];

export function getAppUsage(hours = 24): AppUsageEntry[] {
  if (isNative()) {
    try {
      const list: AppUsageEntry[] = JSON.parse(window.AndroidBridge!.getAppUsage(hours));
      return list
        .sort((a, b) => b.batteryPercent - a.batteryPercent)
        .slice(0, 8)
        .map((e, i) => ({ ...e, color: USAGE_COLORS[i % USAGE_COLORS.length] }));
    } catch { /* cai para demo */ }
  }
  return DEMO_APP_USAGE.map((e, i) => ({ ...e, color: USAGE_COLORS[i % USAGE_COLORS.length] }));
}

// ---- Permissão de uso ----

export const hasUsagePermission = () => isNative() && window.AndroidBridge!.hasUsagePermission();
export const openUsageAccessSettings = () => {
  if (isNative()) window.AndroidBridge!.openUsageAccessSettings();
};

/**
 * Aguarda a permissão de estatísticas de uso ser concedida.
 * Retorna true se concedida, false se `timeoutMs` expirar sem mudança.
 */
export function waitForUsagePermission(timeoutMs = 90_000): Promise<boolean> {
  if (!isNative() || hasUsagePermission()) return Promise.resolve(hasUsagePermission());
  return new Promise(resolve => {
    const t0 = Date.now();
    const timer = setInterval(() => {
      if (hasUsagePermission()) {
        clearInterval(timer);
        resolve(true);
      } else if (Date.now() - t0 > timeoutMs) {
        clearInterval(timer);
        resolve(false);
      }
    }, 1000);
  });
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
        { ts: number; level: number; temperature: number; voltage: number; current: number; power?: number }
      >;
      return raw.map(s => ({
        timestamp: s.ts,
        time: timeOf(s.ts),
        level: s.level,
        temperature: s.temperature,
        voltage: s.voltage,
        current: s.current,
        power: s.power ?? powerW(s.current, s.voltage),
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
export const normUsagePerHour = (p: number) => Math.min(1, p / 25);             // 25 %/h = crítico
export const normVoltage = (mv: number) => Math.max(0, Math.min(1, (mv - 3300) / (4400 - 3300)));
