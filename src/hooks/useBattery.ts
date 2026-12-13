import { useState, useEffect, useRef } from 'react';
import {
  getBatteryStatus, isNative, hasUsagePermission, waitForUsagePermission,
  getAppUsage, type BatteryStatus, type AppUsageEntry,
} from '../native/bridge';

export interface BatteryState {
  status: BatteryStatus;
  usage: AppUsageEntry[];
  usageGranted: boolean | null; // null = fora do APK / indeterminado
  waitingForPermission: boolean;
}

/** Fonte única de bateria: status ao vivo (2s) + uso por app + permissão. */
export function useBattery(): BatteryState {
  const [status, setStatus] = useState<BatteryStatus | null>(null);
  const [usage, setUsage] = useState<AppUsageEntry[]>([]);
  const [usageGranted, setUsageGranted] = useState<boolean | null>(
    isNative() ? hasUsagePermission() : null,
  );
  const [waitingForPermission, setWaiting] = useState(false);
  const waitTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  // Status ao vivo
  useEffect(() => {
    let alive = true;
    const update = async () => {
      const s = await getBatteryStatus();
      if (alive) setStatus(s);
    };
    update();
    const interval = setInterval(update, 2000);
    return () => { alive = false; clearInterval(interval); };
  }, []);

  // Permissão de uso: recarrega o consumo por app quando for concedida
  useEffect(() => {
    if (!isNative()) {
      setUsage(getAppUsage(24));
      return;
    }
    const granted = hasUsagePermission();
    setUsageGranted(granted);
    if (granted) {
      setUsage(getAppUsage(24));
      return;
    }
    // Ainda sem permissão: abre as configurações fica por conta da UI;
    // aqui apenas vigiamos até o usuário conceder.
    setWaiting(true);
    waitForUsagePermission().then(ok => {
      setWaiting(false);
      setUsageGranted(ok);
      if (ok) setUsage(getAppUsage(24));
    });
    return () => {
      if (waitTimer.current) clearTimeout(waitTimer.current);
    };
  }, []);

  const fallback: BatteryStatus = {
    level: 0, charging: false, currentMilliAmps: 0, temperatureC: 0,
    voltageMilliVolts: 0, powerW: 0, real: false,
  };

  return { status: status ?? fallback, usage, usageGranted, waitingForPermission };
}

/** Formata corrente/potência com sinal consistente (ambos negativos = descarregando). */
export const fmtAmps = (mA: number) => `${mA >= 0 ? '+' : '−'}${Math.abs(mA).toFixed(0)} mA`;
export const fmtWatts = (w: number) => `${w >= 0 ? '+' : '−'}${Math.abs(w).toFixed(2)} W`;
