import React, { useEffect, useState } from 'react';
import CircularProgress from '../components/CircularProgress';
import { PieChart, Pie, Cell, ResponsiveContainer } from 'recharts';
import {
  getDaySamples, dynamicColor, barGradient,
  normCurrent, normTemp, normUsagePerHour, normVoltage,
  openUsageAccessSettings, hasUsagePermission, getAppUsage,
  isNative, type AppUsageEntry, type DaySample,
} from '../native/bridge';
import { useBattery, fmtAmps, fmtWatts } from '../hooks/useBattery';

const DischargingPage: React.FC = () => {
  const { status, usageGranted } = useBattery();
  const [batteryLevel, setBatteryLevel] = useState(0);
  const [animatedLevel, setAnimatedLevel] = useState(0);
  const [appUsage, setAppUsage] = useState<AppUsageEntry[]>([]);
  const [samples, setSamples] = useState<DaySample[]>([]);
  const [granted, setGranted] = useState<boolean | null>(usageGranted);

  useEffect(() => {
    setBatteryLevel(status.level);
    const t = setTimeout(() => setAnimatedLevel(status.level), 300);
    return () => clearTimeout(t);
  }, [status.level]);

  // Histórico real do dia (para amostras de corrente/tensão/temperatura passadas)
  useEffect(() => {
    const load = () => setSamples(getDaySamples(0));
    load();
    const i = setInterval(load, 30_000);
    return () => clearInterval(i);
  }, []);

  // Consumo por app: carrega quando a permissão é concedida
  useEffect(() => {
    if (granted === true) setAppUsage(getAppUsage(24));
  }, [granted]);

  // Vigia a permissão continuamente (usuário pode conceder a qualquer momento)
  useEffect(() => {
    if (!isNative()) return;
    const i = setInterval(() => {
      const g = hasUsagePermission();
      setGranted(prev => (prev === g ? prev : g));
    }, 2000);
    return () => clearInterval(i);
  }, []);

  const { currentMilliAmps, voltageMilliVolts, temperatureC, powerW, charging } = status;

  // Uso médio estimado (%/h) a partir da corrente real
  const avgUsage = status.real && currentMilliAmps < 0
    ? Math.abs(currentMilliAmps) / 3100 * 100
    : 13.2;

  const getLevelColor = (l: number) => {
    if (l > 60) return '#22c55e';
    if (l > 30) return '#eab308';
    if (l > 15) return '#f97316';
    return '#ef4444';
  };

  const levelColor = getLevelColor(batteryLevel);

  const durationH = Math.floor(batteryLevel / avgUsage);
  const durationM = Math.round((batteryLevel / avgUsage * 60) % 60);

  // Cores dinâmicas: verde quando tranquilo, vermelho quando crítico
  const currentNorm = normCurrent(currentMilliAmps);
  const tempNorm = normTemp(temperatureC);
  const usageNorm = normUsagePerHour(avgUsage);
  const voltageNorm = normVoltage(voltageMilliVolts);

  const currentColor = dynamicColor(currentNorm);
  const tempColor = dynamicColor(tempNorm);
  const usageColor = dynamicColor(usageNorm);
  const voltageColor = dynamicColor(voltageNorm);

  const bars = [
    { label: 'Corrente da bateria', value: `${fmtAmps(currentMilliAmps)} · ${fmtWatts(powerW)}`, pct: currentNorm * 100, color: currentColor },
    { label: 'Uso médio da bateria', value: `−${avgUsage.toFixed(1)}%/h`, pct: usageNorm * 100, color: usageColor },
    { label: 'Temperatura', value: `${temperatureC.toFixed(1)} °C`, pct: tempNorm * 100, color: tempColor },
    { label: 'Tensão', value: `${Math.round(voltageMilliVolts)} mV`, pct: voltageNorm * 100, color: voltageColor },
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

      {/* Big Battery Gauge */}
      <div className="flex flex-col items-center py-8">
        <CircularProgress percentage={animatedLevel} size={230} strokeWidth={12}>
          <div className="text-center">
            <div className="text-6xl font-black tracking-tighter" style={{ color: levelColor }}>
              {Math.round(batteryLevel)}
            </div>
            <div className="text-[#444] text-xl font-bold">%</div>
            <div className="text-[#333] text-xs mt-1 uppercase tracking-widest">bateria</div>
          </div>
        </CircularProgress>

        {/* Duration row */}
        <div className="flex gap-8 mt-6">
          <div className="text-center">
            <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Combinado</div>
            <div className="text-white font-bold">{durationH}h {durationM}min</div>
          </div>
          <div className="w-px bg-[#111]" />
          <div className="text-center">
            <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Na tela</div>
            <div className="text-white font-bold">{durationH}h {durationM}min</div>
          </div>
          <div className="w-px bg-[#111]" />
          <div className="text-center">
            <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Amostras hoje</div>
            <div className="text-white font-bold">{samples.length}</div>
          </div>
        </div>
      </div>

      {/* Status de descarga — barras estilo AccuBattery com gradiente dinâmico */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Status de descarga</div>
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

      {/* Live metrics — valor principal também na cor dinâmica */}
      <div className="px-4 grid grid-cols-2 gap-3 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Corrente</div>
          <div className="text-2xl font-bold" style={{ color: currentColor }}>{fmtAmps(currentMilliAmps)}</div>
          <div className="text-[#333] text-xs">{fmtWatts(powerW)}</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Temperatura</div>
          <div className="text-2xl font-bold" style={{ color: tempColor }}>{temperatureC.toFixed(1)}</div>
          <div className="text-[#333] text-xs">°C</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Tensão</div>
          <div className="text-2xl font-bold" style={{ color: voltageColor }}>{Math.round(voltageMilliVolts)}</div>
          <div className="text-[#333] text-xs">mV</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Uso médio</div>
          <div className="text-2xl font-bold" style={{ color: usageColor }}>{avgUsage.toFixed(1)}</div>
          <div className="text-[#333] text-xs">%/h de descarga</div>
        </div>
      </div>

      {/* Consumo por app */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Consumo por app</div>

          {granted === false ? (
            <div className="text-center py-4">
              <p className="text-[#888] text-sm mb-3 px-4">
                Para ver quanto cada app está gastando de bateria, conceda o acesso
                aos dados de uso nas configurações do Android (igual ao AccuBattery).
              </p>
              <button
                onClick={() => {
                  openUsageAccessSettings();
                }}
                className="bg-[#22c55e] text-black text-sm font-bold px-5 py-2.5 rounded-xl active:scale-95 transition-transform"
              >
                Conceder permissão de uso
              </button>
              <p className="text-[#333] text-[10px] mt-3">
                A lista aparece automaticamente depois de conceder — sem precisar reiniciar o app.
              </p>
            </div>
          ) : (
            <div className="flex gap-4 items-center">
              <div style={{ width: 100, height: 100 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie data={appUsage} cx="50%" cy="50%" innerRadius={28} outerRadius={46} dataKey="batteryPercent" paddingAngle={2}>
                      {appUsage.map((app, i) => (
                        <Cell key={i} fill={app.color} />
                      ))}
                    </Pie>
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <div className="flex-1 space-y-2">
                {appUsage.map(app => (
                  <div key={app.packageName} className="flex items-center gap-2">
                    <div className="w-1.5 h-1.5 rounded-full flex-shrink-0" style={{ backgroundColor: app.color }} />
                    <span className="text-[#666] text-xs flex-1 truncate">{app.appName}</span>
                    <span className="text-[#888] text-xs font-medium">{Math.round(app.batteryPercent)}%</span>
                  </div>
                ))}
                {appUsage.length === 0 && (
                  <div className="text-[#444] text-xs">Nenhum app em primeiro plano nas últimas 24h.</div>
                )}
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Usage summary — com dados reais das amostras do dia */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Uso da bateria hoje</div>
          <div className="grid grid-cols-3 gap-4 text-center">
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Total descarga</div>
              <div className="text-white text-2xl font-bold">{Math.round(samples.length > 0 ? 100 - batteryLevel : 100 - batteryLevel)}%</div>
            </div>
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Amostras</div>
              <div className="text-[#22c55e] text-2xl font-bold">{samples.length}</div>
              <div className="text-[#333] text-xs">min monitorados</div>
            </div>
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Uso médio</div>
              <div className="text-[#3b82f6] text-2xl font-bold">{avgUsage.toFixed(1)}%</div>
              <div className="text-[#333] text-xs">%/h</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default DischargingPage;
