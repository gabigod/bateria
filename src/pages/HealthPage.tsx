import React, { useState, useEffect } from 'react';
import CircularProgress from '../components/CircularProgress';
import { getHealthInfo, getDailySummaries, type HealthInfo, type DaySummary } from '../native/bridge';
import {
  AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer,
  LineChart, Line,
} from 'recharts';
import ChartTooltip from '../components/ChartTooltip';

const HealthPage: React.FC = () => {
  const [health, setHealth] = useState<HealthInfo | null>(null);
  const [summaries, setSummaries] = useState<DaySummary[]>([]);

  useEffect(() => {
    const load = () => {
      setHealth(getHealthInfo());
      setSummaries(getDailySummaries(30));
    };
    load();
    const i = setInterval(load, 60_000);
    return () => clearInterval(i);
  }, []);

  const currentHealth = health?.healthPercent ?? 100;
  const designCapacity = health?.designCapacity ?? 4500;
  const estimatedCapacity = health?.estimatedCapacity ?? designCapacity;
  const totalCycles = health?.cycleCount ?? 0;
  const isReal = health?.real ?? false;

  const healthColor = currentHealth > 80 ? '#22c55e' : currentHealth > 60 ? '#eab308' : '#ef4444';

  // Temperatura — últimos dias (reais)
  const tempTrend = summaries.slice(0, 14).reverse().map(s => ({
    day: s.label,
    maxTemp: s.maxTemp,
    avgTemp: s.avgTemp,
  }));

  // Distribuição de temperatura calculada das amostras diárias
  const tempDistribution = (() => {
    if (summaries.length === 0) return [];
    const buckets = [
      { label: '< 30°C', pct: 0, color: '#3b82f6' },
      { label: '30–35°C', pct: 0, color: '#22c55e' },
      { label: '35–40°C', pct: 0, color: '#eab308' },
      { label: '> 40°C', pct: 0, color: '#ef4444' },
    ];
    let total = 0;
    for (const s of summaries) {
      if (s.avgTemp < 30) buckets[0].pct++; else
      if (s.avgTemp < 35) buckets[1].pct++; else
      if (s.avgTemp < 40) buckets[2].pct++; else buckets[3].pct++;
      total++;
    }
    return buckets.map(b => ({ ...b, pct: total ? Math.round(b.pct / total * 100) : 0 }));
  })();

  const wearZones = [
    { label: '0–20%', wear: 0.80, tip: 'Alta degradação' },
    { label: '20–80%', wear: 0.15, tip: 'Zona ideal' },
    { label: '80–100%', wear: 0.60, tip: 'Alta degradação' },
  ];

  // Estimativa de vida a partir da taxa observada
  const cyclesPerDay = summaries.length ? totalCycles / summaries.length : 0;
  const monthsTo80 = cyclesPerDay > 0 ? (100 - 80) / 0.0125 / cyclesPerDay / 30 : 0;
  const cyclesRemaining = Math.max(0, Math.round((100 - 80) / 0.0125 - totalCycles));

  return (
    <div className="pb-28">
      <div className="px-4 pt-6 pb-4">
        <h1 className="text-white text-xl font-bold tracking-tight">Saúde</h1>
        <p className="text-[#444] text-sm mt-0.5">Capacidade e desgaste da bateria</p>
      </div>

      {/* Health circle + key stats */}
      <div className="flex flex-col items-center py-6">
        <CircularProgress percentage={currentHealth} size={200} strokeWidth={10}>
          <div className="text-center">
            <div className="text-5xl font-black" style={{ color: healthColor }}>{currentHealth.toFixed(0)}</div>
            <div className="text-[#333] text-sm font-semibold uppercase tracking-widest mt-1">Saúde</div>
          </div>
        </CircularProgress>

        <div className="grid grid-cols-3 gap-3 w-full px-4 mt-6">
          {[
            { label: 'Capacidade atual', value: `${estimatedCapacity}`, unit: 'mAh', color: healthColor },
            { label: 'Capacidade design', value: `${designCapacity}`, unit: 'mAh', color: '#555' },
            { label: 'Ciclos totais', value: `${totalCycles.toFixed(0)}`, unit: 'ciclos', color: '#eab308' },
          ].map(item => (
            <div key={item.label} className="bg-[#060606] border border-[#111] rounded-2xl p-3 text-center">
              <div className="font-bold text-xl" style={{ color: item.color }}>{item.value}</div>
              <div className="text-[#333] text-[10px] mt-0.5">{item.unit}</div>
              <div className="text-[#2a2a2a] text-[9px] mt-1 leading-tight">{item.label}</div>
            </div>
          ))}
        </div>
        {!isReal && (
          <p className="text-[#333] text-[10px] mt-3 px-6 text-center">
            Estimativa baseada no uso monitorado — sem API pública de cycle count no Android.
          </p>
        )}
      </div>

      {/* Degradation bar */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-3">Desgaste acumulado</div>
          <div className="flex justify-between text-xs mb-2">
            <span className="text-[#444]">Novo</span>
            <span style={{ color: healthColor }} className="font-bold">{(100 - currentHealth).toFixed(1)}% perdido</span>
            <span className="text-[#444]">Morto</span>
          </div>
          <div className="h-3 bg-[#0d0d0d] rounded-full overflow-hidden relative">
            <div className="h-full rounded-full" style={{
              width: `${currentHealth}%`,
              background: `linear-gradient(90deg, ${healthColor}, #111)`,
              boxShadow: `0 0 10px ${healthColor}40`,
            }} />
          </div>
          <div className="flex justify-between text-[10px] mt-2">
            <span className="text-[#333]">0%</span>
            <span style={{ color: healthColor }}>{currentHealth.toFixed(0)}%</span>
            <span className="text-[#333]">100%</span>
          </div>
        </div>
      </div>

      {/* Temp trend (últimos dias, reais) */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Temperatura — últimos dias</div>
          {tempTrend.length > 0 ? (
            <ResponsiveContainer width="100%" height={160}>
              <AreaChart data={tempTrend} margin={{ left: -10, right: 10 }}>
                <defs>
                  <linearGradient id="tempHealthGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#f97316" stopOpacity={0.2} />
                    <stop offset="95%" stopColor="#f97316" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="2 4" stroke="#0d0d0d" vertical={false} />
                <XAxis dataKey="day" stroke="#222" tick={{ fill: '#444', fontSize: 9 }} axisLine={false} tickLine={false} interval={2} />
                <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} domain={[20, 50]} axisLine={false} tickLine={false} />
                <Tooltip content={<ChartTooltip />} cursor={{ stroke: '#222', strokeWidth: 1 }} />
                <Area type="monotone" dataKey="maxTemp" stroke="#f97316" fill="url(#tempHealthGrad)" strokeWidth={1.5} dot={false} name="Máx °C" activeDot={{ r: 3, strokeWidth: 0 }} />
                <Line type="monotone" dataKey="avgTemp" stroke="#eab308" strokeWidth={1} dot={false} strokeDasharray="4 2" name="Média °C" />
              </AreaChart>
            </ResponsiveContainer>
          ) : (
            <p className="text-[#444] text-sm text-center py-4">Aguardando amostras de temperatura.</p>
          )}
        </div>
      </div>

      {/* Wear zones */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-1">Desgaste por faixa de carga</div>
          <p className="text-[#333] text-xs mb-4">Taxa relativa de degradação por sessão nesta faixa</p>
          {wearZones.map(z => (
            <div key={z.label} className="mb-3 last:mb-0">
              <div className="flex justify-between text-xs mb-1.5">
                <span className="text-[#666]">{z.label} <span className="text-[#333]">· {z.tip}</span></span>
                <span className="text-[#555]">{z.wear}%/sessão</span>
              </div>
              <div className="h-1.5 bg-[#0d0d0d] rounded-full overflow-hidden">
                <div
                  className="h-full rounded-full"
                  style={{
                    width: `${z.wear * 100}%`,
                    backgroundColor: z.wear > 0.5 ? '#ef4444' : z.wear > 0.3 ? '#f97316' : '#22c55e',
                  }}
                />
              </div>
            </div>
          ))}
          <div className="mt-4 p-3 bg-[#0a0a0a] border border-[#111] rounded-xl">
            <p className="text-[#444] text-xs leading-relaxed">
              💡 Manter entre <span className="text-[#22c55e]">20% e 80%</span> reduz o desgaste em até 4× comparado com cargas completas.
            </p>
          </div>
        </div>
      </div>

      {/* Temp distribution */}
      {tempDistribution.length > 0 && (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
            <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Distribuição de temperatura (dias)</div>
            {tempDistribution.map(t => (
              <div key={t.label} className="flex items-center gap-3 mb-3 last:mb-0">
                <div className="w-14 text-right">
                  <span className="text-[#444] text-xs">{t.label}</span>
                </div>
                <div className="flex-1 h-1.5 bg-[#0d0d0d] rounded-full overflow-hidden">
                  <div className="h-full rounded-full" style={{ width: `${t.pct}%`, backgroundColor: t.color }} />
                </div>
                <div className="w-8 text-right">
                  <span className="text-xs font-bold" style={{ color: t.color }}>{t.pct}%</span>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Lifetime estimate */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Estimativa de vida útil</div>
          {[
            { label: 'Ciclos por dia (observado)', value: cyclesPerDay > 0 ? cyclesPerDay.toFixed(2) : '—', color: '#06b6d4' },
            { label: '80% de saúde estimado em', value: monthsTo80 > 0 ? `≈ ${Math.round(monthsTo80)} meses` : '—', color: '#22c55e' },
            { label: 'Ciclos restantes (até 80%)', value: cyclesRemaining > 0 ? `≈ ${cyclesRemaining}` : '—', color: '#22c55e' },
            { label: 'Capacidade perdida', value: `${designCapacity - estimatedCapacity} mAh`, color: '#ef4444' },
            { label: 'Vida útil recomendada', value: '500 ciclos', color: '#a855f7' },
          ].map(item => (
            <div key={item.label} className="flex justify-between items-center py-2.5 border-b border-[#0d0d0d] last:border-0">
              <span className="text-[#444] text-sm">{item.label}</span>
              <span className="font-semibold text-sm" style={{ color: item.color }}>{item.value}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};

export default HealthPage;
