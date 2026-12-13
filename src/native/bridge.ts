// Ponte com o código nativo Android (NativeBridge injetado como window.AndroidBridge).
// No navegador/fora do APK usa fallbacks (Battery Status API + dados simulados).

export interface BatteryStatus {
  level: number;          // 0..100
  charging: boolean;
  currentMicroAmps: number;  // sinal negativo = descarregando
  temperatureC: number;
  voltageMilliVolts: number;
  real: boolean;
}

export interface AppUsageEntry {
  packageName: string;
  appName: string;
  foregroundMinutes: number;
  batteryPercent: number;   // % estimado do consumo (modelo de tela ligada)
  real: boolean;
  color?: string;
}

declare global {
  interface Window {
    AndroidBridge?: {
      getBatteryStatus(): string;
      getAppUsage(hours: number): string;
      hasUsagePermission(): boolean;
      openUsageAccessSettings(): void;
    };
  }
}

const isNative = () => typeof window !== 'undefined' && !!window.AndroidBridge;

// ---- Bateria ----

export const hasNativeBridge = isNative;
export const hasUsagePermission = () => isNative() && window.AndroidBridge!.hasUsagePermission();
export const openUsageAccessSettings = () => {
  if (isNative()) window.AndroidBridge!.openUsageAccessSettings();
};

// Fallback: Battery Status API do Chrome/WebView
type BatteryManagerLike = {
  level: number;
  charging: boolean;
  addEventListener(type: string, cb: () => void): void;
};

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
        level: s.level,
        charging: !!s.charging,
        currentMicroAmps: s.currentMicroAmps ?? 0,
        temperatureC: s.temperatureC ?? 0,
        voltageMilliVolts: s.voltageMilliVolts ?? 0,
        real: true,
      };
    } catch { /* cai para o fallback */ }
  }

  const b = await getWebBattery();
  if (b) {
    return {
      level: Math.round(b.level * 100),
      charging: b.charging,
      currentMicroAmps: 0,
      temperatureC: 0,
      voltageMilliVolts: 0,
      real: false,
    };
  }

  // Último recurso: valores simulados coerentes
  return {
    level: 56,
    charging: false,
    currentMicroAmps: -432000,
    temperatureC: 33.5,
    voltageMilliVolts: 3912,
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
