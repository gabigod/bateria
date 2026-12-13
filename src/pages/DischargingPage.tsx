import React, { useEffect, useState } from 'react';
import CircularProgress from '../components/CircularProgress';
import {
  dynamicColor, barGradient, fmtDuration,
  normCurrent, normTemp, normUsagePerHour,
  getDaySamples, type DaySample,
} from '../native/bridge';
import { useBattery, fmtAmps, fmtMah } from '../hooks/useBattery';

const DischargingPage: React.FC = () => {
  const { status, session } = useBattery();
  const [animatedLevel, setAnimatedLevel] = useState(0);
  const [samples, setSamples] = useState<DaySample[]>([]);

  useEffect(() => {
    const t = setTimeout(() => setAnimatedLevel(status.level), 300);
    return () => clearTimeout(t);
  }, [status.level]);

  // Histórico real do dia (para a contagem de amostras monitoradas)
  useEffect(() => {
    const load = () => setSamples(getDaySamples(0));
    load();
    const i = setInterval(load, 30_000);
    return () => clearInterval(i);
  }, []);

  const { currentMilliAmps, temperatureC, charging } = status;
  const level = status.level;

  // VERDE quando carregando; gradiente amarelo→vermelho conforme o nível cai
  const levelColor = charging ? '#22c55e'
    : level > 60 ? '#22c55e'
    : level > 30 ? '#eab308'
    : level > 15 ? '#f97316'
    : '#ef4444';

  // Uso médio (%/h) — calculado de verdade: %/min observado × 60
  const pctPerHour = session.pctPerHour;
  const usagePerHour = Math.abs(pctPerHour);

  // Tempo restante (min) até 100% ou 0%
  const minutesLeft = session.minutesLeft;
  const timeLeftStr = minutesLeft >= 0 ? fmtDuration(minutesLeft) : '—';
  const timeLeftLabel = charging ? 'Até 100%' : 'Até acabar';

  // Cores dinâmicas: verde tranquilo, vermelho crítico
  const currentNorm = normCurrent(currentMilliAmps);
  const tempNorm = normTemp(temperatureC);
  const usageNorm = normUsagePerHour(pctPerHour);

  const currentColor = dynamicColor(charging ? 0.15 : currentNorm); // carregando = sempre tranquilo
  const tempColor = dynamicColor(tempNorm);
  const usageColor = dynamicColor(usageNorm);

  const bars = [
    { label: charging ? 'Corrente de carga' : 'Corrente da bateria', value: fmtAmps(currentMilliAmps), pct: currentNorm * 100, color: currentColor },
    { label: 'Uso médio da bateria', value: `${pctPerHour >= 0 ? '+' : '−'}${usagePerHour.toFixed(1)}%/h`, pct: usageNorm * 100, color: usageColor },
    { label: 'Temperatura', value: `${temperatureC.toFixed(1)} °C`, pct: tempNorm * 100, color: tempColor },
  ];

  return (
    <div className="pb-28">
      {/* Header */}
      <div className="px-4 pt-6 pb-2 flex items-center justify-between">
        <div>
          <h1 className="text-white text-xl font-bold tracking-tight">Monitor</h1>
          <p className="text-[#444] text-sm">{charging ? 'Carregando agora' : 'Descarregando agora'}</p>
        </div>
        <div className="flex items-center gap-1.5">
          <div className="w-1.5 h-1.5 rounded-full bg-[#22c55e] animate-pulse" />
          <span className="text-[#22c55e] text-xs font-medium">
            {status.real ? 'AO VIVO · REAL' : 'AO VIVO'}
          </span>
        </div>
      </div>

      {/* Big Battery Gauge — verde quando carregando */}
      <div className="flex flex-col items-center py-8">
        <CircularProgress percentage={animatedLevel} size={230} strokeWidth={12} color={levelColor}>
          <div className="text-center">
            <div className="text-6xl font-black tracking-tighter" style={{ color: levelColor }}>
              {Math.round(level)}
            </div>
            <div className="text-[#444] text-xl font-bold">%</div>
            <div className="text-[#333] text-xs mt-1 uppercase tracking-widest">bateria</div>
          </div>
        </CircularProgress>

        {/* mAh da sessão + tempo restante + %/min — estilo AccuBattery */}
        <div className="flex gap-8 mt-6 items-center">
          <div className="text-center">
            <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">mAh da sessão</div>
            <div className="text-white font-bold text-lg">{fmtMah(session.mahTotal)}</div>
          </div>
          <div className="w-px bg-[#111]" />
          <div className="text-center">
            <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">{timeLeftLabel}</div>
            <div className="text-white font-bold text-lg">{timeLeftStr}</div>
          </div>
          <div className="w-px bg-[#111]" />
          <div className="text-center">
            <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">{charging ? 'Subindo' : 'Descendo'}</div>
            <div className="text-white font-bold text-lg">
              {session.pctPerMin >= 0 ? '+' : '−'}{Math.abs(session.pctPerMin).toFixed(3)}%/min
            </div>
          </div>
        </div>
      </div>

      {/* Status — barras estilo AccuBattery com gradiente dinâmico */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">
            {charging ? 'Status de carga' : 'Status de descarga'}
          </div>
          {bars.map(item => (
            <div key={item.label} className="mb-5 last:mb-0">
              <div className="flex justify-between text-xs mb-2">
                <span className="text-[#777]">{item.label}</span>
                <span className="text-white font-semibold">{item.value}</span>
              </div>
              <div className="h-2.5 bg-[#141414] rounded-full overflow-hidden">
                <div
                  className="h-full rounded-full transition-all duration-700"
                  style={{
                    width: `${Math.max(2, Math.min(100, item.pct))}%`,
                    background: barGradient(item.color),
                    boxShadow: `0 0 10px ${item.color}55`,
                  }}
                />
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Live metrics — valor principal na cor dinâmica */}
      <div className="px-4 grid grid-cols-2 gap-3 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Corrente</div>
          <div className="text-2xl font-bold" style={{ color: currentColor }}>{fmtAmps(currentMilliAmps)}</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Temperatura</div>
          <div className="text-2xl font-bold" style={{ color: tempColor }}>{temperatureC.toFixed(1)}</div>
          <div className="text-[#333] text-xs">°C</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">mAh da sessão</div>
          <div className="text-2xl font-bold" style={{ color: charging ? '#22c55e' : '#ef4444' }}>
            {fmtMah(session.mahTotal)}
          </div>
          <div className="text-[#333] text-xs">{charging ? 'entrando na bateria' : 'saindo da bateria'}</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Uso médio</div>
          <div className="text-2xl font-bold" style={{ color: usageColor }}>
            {usagePerHour.toFixed(1)}%/h
          </div>
          <div className="text-[#333] text-xs">{Math.abs(session.pctPerMin).toFixed(3)}%/min × 60</div>
        </div>
      </div>

      {/* Monitoramento hoje — amostras reais */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Monitoramento hoje</div>
          <div className="grid grid-cols-3 gap-4 text-center">
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Nível atual</div>
              <div className="text-white text-2xl font-bold">{Math.round(level)}%</div>
            </div>
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Amostras</div>
              <div className="text-[#22c55e] text-2xl font-bold">{samples.length}</div>
              <div className="text-[#333] text-xs">min monitorados</div>
            </div>
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Uso médio</div>
              <div className="text-[#3b82f6] text-2xl font-bold">{usagePerHour.toFixed(1)}%</div>
              <div className="text-[#333] text-xs">%/h</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default DischargingPage;
