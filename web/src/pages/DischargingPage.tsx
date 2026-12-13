import React, { useState, useEffect } from 'react';
import CircularProgress from '../components/CircularProgress';
import { getDayPoints, getAppUsage } from '../data/batteryData';
import { PieChart, Pie, Cell, ResponsiveContainer } from 'recharts';

const DischargingPage: React.FC = () => {
  const [batteryLevel, setBatteryLevel] = useState(56);
  const [animatedLevel, setAnimatedLevel] = useState(0);
  const [tick, setTick] = useState(0);
  const todayPoints = getDayPoints(0);
  const appUsage = getAppUsage();

  useEffect(() => {
    const timer = setTimeout(() => setAnimatedLevel(batteryLevel), 300);
    return () => clearTimeout(timer);
  }, [batteryLevel]);

  useEffect(() => {
    const interval = setInterval(() => {
      setBatteryLevel(p => Math.max(0, Math.round((p - Math.random() * 0.2) * 10) / 10));
      setTick(t => t + 1);
    }, 8000);
    return () => clearInterval(interval);
  }, []);

  const latestPoint = todayPoints[todayPoints.length - 1] ?? {
    temperature: 38.4, voltage: 3912, current: -245, power: 1.0, level: 56,
  };

  const current = latestPoint.current - Math.floor(tick % 5);
  const power = Math.abs(current * latestPoint.voltage / 1_000_000).toFixed(2);
  const temperature = latestPoint.temperature + (tick % 3 === 0 ? 0.1 : 0);
  const voltage = latestPoint.voltage;
  const avgUsage = -13.2;

  const getLevelColor = (l: number) => {
    if (l > 60) return '#22c55e';
    if (l > 30) return '#eab308';
    if (l > 15) return '#f97316';
    return '#ef4444';
  };

  const levelColor = getLevelColor(batteryLevel);

  const durationH = Math.floor(batteryLevel * 3.56 / 60);
  const durationM = Math.round((batteryLevel * 3.56) % 60);

  const tempColor = temperature > 40 ? '#ef4444' : temperature > 35 ? '#f97316' : '#22c55e';

  return (
    <div className="pb-24">
      {/* Header */}
      <div className="px-4 pt-6 pb-2 flex items-center justify-between">
        <div>
          <h1 className="text-white text-xl font-bold tracking-tight">Monitor</h1>
          <p className="text-[#444] text-sm">Descarregando agora</p>
        </div>
        <div className="flex items-center gap-1.5">
          <div className="w-1.5 h-1.5 rounded-full bg-[#22c55e] animate-pulse" />
          <span className="text-[#22c55e] text-xs font-medium">AO VIVO</span>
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

      {/* Live metrics grid */}
      <div className="px-4 grid grid-cols-2 gap-3 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Corrente</div>
          <div className="text-[#3b82f6] text-2xl font-bold">{Math.abs(current)}</div>
          <div className="text-[#333] text-xs">mA · −{power} W</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Temperatura</div>
          <div className="text-2xl font-bold" style={{ color: tempColor }}>{temperature.toFixed(1)}</div>
          <div className="text-[#333] text-xs">°C</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Tensão</div>
          <div className="text-[#a855f7] text-2xl font-bold">{voltage}</div>
          <div className="text-[#333] text-xs">mV</div>
        </div>
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-4">
          <div className="text-[#444] text-[10px] uppercase tracking-widest mb-2">Uso médio</div>
          <div className="text-[#eab308] text-2xl font-bold">{Math.abs(avgUsage)}</div>
          <div className="text-[#333] text-xs">%/h de descarga</div>
        </div>
      </div>

      {/* Status bars */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Status de descarga</div>
          {[
            { label: 'Corrente', value: `${Math.abs(current)} mA`, pct: Math.abs(current) / 500 * 100, color: '#3b82f6' },
            { label: 'Uso médio', value: `${Math.abs(avgUsage)}%/h`, pct: Math.abs(avgUsage) / 25 * 100, color: '#eab308' },
            { label: 'Temperatura', value: `${temperature.toFixed(1)}°C`, pct: temperature / 55 * 100, color: tempColor },
            { label: 'Tensão', value: `${voltage} mV`, pct: voltage / 4400 * 100, color: '#a855f7' },
          ].map(item => (
            <div key={item.label} className="mb-4 last:mb-0">
              <div className="flex justify-between text-xs mb-1.5">
                <span className="text-[#555]">{item.label}</span>
                <span className="text-[#888] font-medium">{item.value}</span>
              </div>
              <div className="h-1 bg-[#111] rounded-full overflow-hidden">
                <div
                  className="h-full rounded-full transition-all duration-700"
                  style={{ width: `${Math.min(100, item.pct)}%`, backgroundColor: item.color, boxShadow: `0 0 6px ${item.color}60` }}
                />
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* App usage */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Consumo por app</div>
          <div className="flex gap-4 items-center">
            <div style={{ width: 100, height: 100 }}>
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={appUsage} cx="50%" cy="50%" innerRadius={28} outerRadius={46} dataKey="usage" paddingAngle={2}>
                    {appUsage.map((app, i) => (
                      <Cell key={i} fill={app.color} />
                    ))}
                  </Pie>
                </PieChart>
              </ResponsiveContainer>
            </div>
            <div className="flex-1 space-y-2">
              {appUsage.map(app => (
                <div key={app.name} className="flex items-center gap-2">
                  <div className="w-1.5 h-1.5 rounded-full flex-shrink-0" style={{ backgroundColor: app.color }} />
                  <span className="text-[#666] text-xs flex-1 truncate">{app.name}</span>
                  <span className="text-[#888] text-xs font-medium">{app.percentage}%</span>
                </div>
              ))}
            </div>
          </div>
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
