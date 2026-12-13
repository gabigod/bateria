import React, { useState, useEffect } from 'react';
import CircularProgress from '../components/CircularProgress';
import { getDayPoints } from '../data/batteryData';
import { PieChart, Pie, Cell, ResponsiveContainer } from 'recharts';
import {
  getBatteryStatus, getAppUsage, hasNativeBridge, hasUsagePermission,
  openUsageAccessSettings, dynamicColor, barGradient,
  normCurrent, normTemp, normUsagePerHour, normVoltage,
  type BatteryStatus, type AppUsageEntry,
} from '../native/bridge';

const DischargingPage: React.FC = () => {
  const [batteryLevel, setBatteryLevel] = useState(56);
  const [animatedLevel, setAnimatedLevel] = useState(0);
  const [status, setStatus] = useState<BatteryStatus>({
    level: 56, charging: false, currentMicroAmps: -432000,
    temperatureC: 33.5, voltageMilliVolts: 3912, real: false,
  });
  const [appUsage, setAppUsage] = useState<AppUsageEntry[]>([]);
  const [usageGranted, setUsageGranted] = useState<boolean | null>(null);

  // Bateria real via ponte nativa (ou Battery Status API), atualiza a cada 2s
  useEffect(() => {
    let alive = true;
    const update = async () => {
      const s = await getBatteryStatus();
      if (!alive) return;
      setStatus(s);
      setBatteryLevel(s.level);
    };
    update();
    const interval = setInterval(update, 2000);
    return () => { alive = false; clearInterval(interval); };
  }, []);

  // Uso por app (real quando a permissão está concedida)
  useEffect(() => {
    if (!hasNativeBridge()) {
      setAppUsage(getAppUsage(24));
      setUsageGranted(null);
      return;
    }
    const granted = hasUsagePermission();
    setUsageGranted(granted);
    if (granted) setAppUsage(getAppUsage(24));
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => setAnimatedLevel(batteryLevel), 300);
    return () => clearTimeout(timer);
  }, [batteryLevel]);

  const todayPoints = getDayPoints(0);

  const currentMilliAmps = status.real
    ? status.currentMicroAmps / 1000
    : todayPoints[todayPoints.length - 1]?.current ?? -432;
  const voltage = status.real ? status.voltageMilliVolts : todayPoints[todayPoints.length - 1]?.voltage ?? 3912;
  const temperature = status.real ? status.temperatureC : todayPoints[todayPoints.length - 1]?.temperature ?? 33.5;
  const power = Math.abs(currentMilliAmps * voltage / 1_000_000);

  // Uso médio estimado: baseado na corrente real se disponível (%/h ≈ mA/3100*100)
  const avgUsage = status.real && status.currentMicroAmps < 0
    ? Math.abs(currentMilliAmps) / 3100 * 100
    : 13.2;

  const charging = status.charging;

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
  const tempNorm = normTemp(temperature);
  const usageNorm = normUsagePerHour(avgUsage);
  const voltageNorm = normVoltage(voltage);

  const currentColor = dynamicColor(currentNorm);
  const tempColor = dynamicColor(tempNorm);
  const usageColor = dynamicColor(usageNorm);
  const voltageColor = dynamicColor(voltageNorm);

  const bars = [
    { label: 'Corrente da bateria', value: `−${power.toFixed(2)} W / ${Math.round(Math.abs(currentMilliAmps))} mA`, pct: currentNorm * 100, color: currentColor },
    { label: 'Uso médio da bateria', value: `−${avgUsage.toFixed(1)}%/h`, pct: usageNorm * 100, color: usageColor },
    { label: 'Temperatura', value: `${temperature.toFixed(1)} °C`, pct: tempNorm * 100, color: tempColor },
    { label: 'Tensão', value: `${Math.round(voltage)} mV`, pct: voltageNorm * 100, color: voltageColor },
  ];

  return (
    <div className="pb-24">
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
            <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Repouso</div>
            <div className="text-[#333] font-bold">—</div>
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
          <div className="text-2xl font-bold" style={{ color: currentColor }}>{Math.round(Math.abs(currentMilliAmps))}</div>
          <div className="text-[#333] text-xs">mA · −{power.toFixed(2)} W</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Temperatura</div>
          <div className="text-2xl font-bold" style={{ color: tempColor }}>{temperature.toFixed(1)}</div>
          <div className="text-[#333] text-xs">°C</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Tensão</div>
          <div className="text-2xl font-bold" style={{ color: voltageColor }}>{Math.round(voltage)}</div>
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

          {usageGranted === false ? (
            <div className="text-center py-4">
              <p className="text-[#888] text-sm mb-3 px-4">
                Para ver quanto cada app está gastando de bateria, conceda o acesso ao uso
                nas configurações do Android (equivalente ao AccuBattery).
              </p>
              <button
                onClick={() => {
                  openUsageAccessSettings();
                  setTimeout(() => {
                    const granted = hasUsagePermission();
                    setUsageGranted(granted);
                    if (granted) setAppUsage(getAppUsage(24));
                  }, 1500);
                }}
                className="bg-[#22c55e] text-black text-sm font-bold px-5 py-2.5 rounded-xl active:scale-95 transition-transform"
              >
                Conceder permissão de uso
              </button>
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
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Usage summary */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Uso da bateria hoje</div>
          <div className="grid grid-cols-3 gap-4 text-center">
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Total</div>
              <div className="text-white text-2xl font-bold">{Math.round(100 - batteryLevel)}%</div>
            </div>
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Na tela</div>
              <div className="text-[#22c55e] text-2xl font-bold">204</div>
              <div className="text-[#333] text-xs">mAh</div>
            </div>
            <div>
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">Desligada</div>
              <div className="text-[#3b82f6] text-2xl font-bold">35</div>
              <div className="text-[#333] text-xs">mAh</div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default DischargingPage;
