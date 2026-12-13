import { useState, useEffect } from 'react';
import {
  getBatteryStatus, getCurrentSession,
  type BatteryStatus, type CurrentSession,
} from '../native/bridge';

export interface BatteryState {
  status: BatteryStatus;
  session: CurrentSession;
}

/** Fonte única de bateria: status + sessão atual (mAh, %/min, tempo restante). */
export function useBattery(): BatteryState {
  const [status, setStatus] = useState<BatteryStatus | null>(null);
  const [session, setSession] = useState<CurrentSession | null>(null);

  useEffect(() => {
    let alive = true;
    const update = async () => {
      const s = await getBatteryStatus();
      if (!alive) return;
      setStatus(s);
      try { setSession(getCurrentSession()); } catch { /* sem bridge */ }
    };
    update();
    const interval = setInterval(update, 2000);
    return () => { alive = false; clearInterval(interval); };
  }, []);

  const fallbackStatus: BatteryStatus = {
    level: 0, charging: false, currentMilliAmps: 0, temperatureC: 0, real: false,
  };
  const fallbackSession: CurrentSession = {
    level: 0, charging: false, currentMilliAmps: 0, temperatureC: 0,
    mahTotal: 0, pctPerMin: 0, pctPerHour: 0, minutesLeft: -1, real: false,
  };

  return { status: status ?? fallbackStatus, session: session ?? fallbackSession };
}

/** Formata corrente com sinal consistente (ambos negativos = descarregando). */
export const fmtAmps = (mA: number) => `${mA >= 0 ? '+' : '−'}${Math.abs(mA).toFixed(0)} mA`;

/** Formata mAh com sinal (negativo = descarregando, positivo = carregando). */
export const fmtMah = (mAh: number) =>
  `${mAh >= 0 ? '+' : '−'}${Math.abs(Math.round(mAh)).toLocaleString('pt-BR')} mAh`;
