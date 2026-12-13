import React, { useState, useEffect, useMemo } from 'react';
import {
  AreaChart, Area, LineChart, Line, XAxis, YAxis, CartesianGrid,
  Tooltip, ResponsiveContainer,
} from 'recharts';
import { getDaySamples, getDailySummaries, isNative, powerW, type DaySample, type DaySummary } from '../native/bridge';
import ChartTooltip from '../components/ChartTooltip';

type Metric = 'level' | 'temperature' | 'voltage' | 'current' | 'power';
type PeriodMode = 'day' | 'week' | 'custom';

interface MetricConfig {
  key: Metric;
  label: string;
  unit: string;
  color: string;
  domain: [number | 'auto', number | 'auto'];
  format: (v: number) => string;
}

const METRICS: MetricConfig[] = [
  { key: 'level',       label: 'Nível',       unit: '%',  color: '#22c55e', domain: [0, 100],      format: v => `${v.toFixed(1)}%` },
  { key: 'temperature', label: 'Temperatura',  unit: '°C', color: '#f97316', domain: ['auto','auto'], format: v => `${v.toFixed(1)}°C` },
  { key: 'voltage',     label: 'Tensão',       unit: 'mV', color: '#a855f7', domain: ['auto','auto'], format: v => `${Math.round(v)} mV` },
  { key: 'current',     label: 'Corrente',     unit: 'mA', color: '#3b82f6', domain: ['auto','auto'], format: v => `${Math.round(v)} mA` },
  { key: 'power',       label: 'Potência',     unit: 'W',  color: '#eab308', domain: ['auto','auto'], format: v => `${v.toFixed(2)} W` },
];

function downsample(points: DaySample[], maxPoints: number): DaySample[] {
  if (points.length <= maxPoints) return points;
  const step = Math.ceil(points.length / maxPoints);
  return points.filter((_, i) => i % step === 0);
}

function computeStats(points: DaySample[], metric: MetricConfig) {
  if (!points.length) return { min: 0, max: 0, avg: 0, last: 0 };
  const vals = points.map(p => p[metric.key] as number);
  return {
    min: Math.min(...vals),
    max: Math.max(...vals),
    avg: vals.reduce((a, b) => a + b, 0) / vals.length,
    last: vals[vals.length - 1],
  };
}

const AnalyticsPage: React.FC = () => {
  const [mode, setMode] = useState<PeriodMode>('day');
  const [selectedDay, setSelectedDay] = useState(0);
  const [customFrom, setCustomFrom] = useState(6);
  const [customTo, setCustomTo] = useState(0);
  const [activeMetrics, setActiveMetrics] = useState<Set<Metric>>(new Set(['level', 'temperature']));
  const [showDayPicker, setShowDayPicker] = useState(false);
  const [showFromPicker, setShowFromPicker] = useState(false);
  const [showToPicker, setShowToPicker] = useState(false);
  const [refreshKey, setRefreshKey] = useState(0);

  // Recarrega amostras periodicamente (o service nativo grava a cada minuto)
  useEffect(() => {
    const i = setInterval(() => setRefreshKey(k => k + 1), 30_000);
    return () => clearInterval(i);
  }, []);

  const dayOffsets = useMemo(() => Array.from({ length: 30 }, (_, i) => {
    const d = new Date();
    d.setDate(d.getDate() - i);
    const label = i === 0 ? 'Hoje' : i === 1 ? 'Ontem' : d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' });
    const date = `${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`;
    return { label, offset: i, date };
  }), [refreshKey]);

  const summaries = useMemo(() => getDailySummaries(30), [refreshKey]);

  const rawPoints = useMemo<DaySample[]>(() => {
    if (mode === 'day') return getDaySamples(selectedDay);
    if (mode === 'week') {
      const out: DaySample[] = [];
      for (let o = 6; o >= 0; o--) out.push(...getDaySamples(o));
      return out;
    }
    const out: DaySample[] = [];
    for (let o = customFrom; o >= customTo; o--) out.push(...getDaySamples(o));
    return out;
  }, [mode, selectedDay, customFrom, customTo, refreshKey]);

  const points = useMemo(() => downsample(rawPoints, 300), [rawPoints]);

  const toggleMetric = (m: Metric) => {
    setActiveMetrics(prev => {
      const next = new Set(prev);
      if (next.has(m)) { if (next.size > 1) next.delete(m); }
      else next.add(m);
      return next;
    });
  };

  const activeList = METRICS.filter(m => activeMetrics.has(m.key));
  const primaryMetric = activeList[0];

  const xKey = mode === 'day' ? 'time' : 'timestamp';
  const xFormatter = (val: string | number) => {
    if (mode === 'day') return val as string;
    const d = new Date(val as number);
    return `${d.getDate().toString().padStart(2,'0')}/${(d.getMonth()+1).toString().padStart(2,'0')} ${d.getHours().toString().padStart(2,'0')}h`;
  };

  const intervalX = mode === 'day' ? Math.floor(points.length / 6) : Math.floor(points.length / 5);

  return (
    <div className="pb-28">
      {/* Header */}
      <div className="px-4 pt-6 pb-4">
        <h1 className="text-white text-xl font-bold tracking-tight">Análise</h1>
        <p className="text-[#444] text-sm mt-0.5">
          {isNative() ? 'Gráficos com dados reais do aparelho' : 'Sem dados no navegador — instale o APK'}
        </p>
      </div>

      {/* Period Selector */}
      <div className="px-4 mb-4">
        <div className="flex gap-2 bg-[#0a0a0a] border border-[#1a1a1a] rounded-2xl p-1">
          {(['day', 'week', 'custom'] as PeriodMode[]).map(m => (
            <button
              key={m}
              onClick={() => setMode(m)}
              className="flex-1 py-2 rounded-xl text-sm font-semibold transition-all duration-200"
              style={{
                background: mode === m ? '#1a1a1a' : 'transparent',
                color: mode === m ? '#fff' : '#555',
              }}
            >
              {m === 'day' ? 'Dia' : m === 'week' ? 'Semana' : 'Personalizado'}
            </button>
          ))}
        </div>
      </div>

      {/* Day picker */}
      {mode === 'day' && (
        <div className="px-4 mb-4">
          <button
            onClick={() => setShowDayPicker(!showDayPicker)}
            className="w-full flex items-center justify-between bg-[#0a0a0a] border border-[#1a1a1a] rounded-2xl px-4 py-3"
          >
            <span className="text-white font-medium">{dayOffsets[selectedDay].label}</span>
            <span className="text-[#444] text-sm">{dayOffsets[selectedDay].date} ▾</span>
          </button>
          {showDayPicker && (
            <div className="mt-2 bg-[#0a0a0a] border border-[#1a1a1a] rounded-2xl overflow-hidden max-h-56 overflow-y-auto">
              {dayOffsets.map((d) => (
                <button
                  key={d.offset}
                  onClick={() => { setSelectedDay(d.offset); setShowDayPicker(false); }}
                  className="w-full flex items-center justify-between px-4 py-3 text-left transition-colors"
                  style={{
                    background: selectedDay === d.offset ? '#161616' : 'transparent',
                    color: selectedDay === d.offset ? '#22c55e' : '#888',
                    borderBottom: '1px solid #111',
                  }}
                >
                  <span className="font-medium">{d.label}</span>
                  <span className="text-[#333] text-xs">{d.date}</span>
                </button>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Custom range picker */}
      {mode === 'custom' && (
        <div className="px-4 mb-4 flex gap-3">
          <div className="flex-1">
            <div className="text-[#555] text-xs mb-1 uppercase tracking-widest">De</div>
            <button
              onClick={() => { setShowFromPicker(!showFromPicker); setShowToPicker(false); }}
              className="w-full flex items-center justify-between bg-[#0a0a0a] border border-[#1a1a1a] rounded-xl px-3 py-2.5"
            >
              <span className="text-white text-sm font-medium">{dayOffsets[customFrom].label}</span>
              <span className="text-[#333]">▾</span>
            </button>
            {showFromPicker && (
              <div className="mt-1 bg-[#0a0a0a] border border-[#1a1a1a] rounded-xl overflow-hidden max-h-48 overflow-y-auto z-10 relative">
                {dayOffsets.filter(d => d.offset >= customTo).map((d) => (
                  <button
                    key={d.offset}
                    onClick={() => { setCustomFrom(d.offset); setShowFromPicker(false); }}
                    className="w-full px-3 py-2.5 text-left text-sm transition-colors"
                    style={{
                      background: customFrom === d.offset ? '#161616' : 'transparent',
                      color: customFrom === d.offset ? '#22c55e' : '#888',
                      borderBottom: '1px solid #111',
                    }}
                  >
                    {d.label} · {d.date}
                  </button>
                ))}
              </div>
            )}
          </div>
          <div className="flex-1">
            <div className="text-[#555] text-xs mb-1 uppercase tracking-widest">Até</div>
            <button
              onClick={() => { setShowToPicker(!showToPicker); setShowFromPicker(false); }}
              className="w-full flex items-center justify-between bg-[#0a0a0a] border border-[#1a1a1a] rounded-xl px-3 py-2.5"
            >
              <span className="text-white text-sm font-medium">{dayOffsets[customTo].label}</span>
              <span className="text-[#333]">▾</span>
            </button>
            {showToPicker && (
              <div className="mt-1 bg-[#0a0a0a] border border-[#1a1a1a] rounded-xl overflow-hidden max-h-48 overflow-y-auto z-10 relative">
                {dayOffsets.filter(d => d.offset <= customFrom).map((d) => (
                  <button
                    key={d.offset}
                    onClick={() => { setCustomTo(d.offset); setShowToPicker(false); }}
                    className="w-full px-3 py-2.5 text-left text-sm transition-colors"
                    style={{
                      background: customTo === d.offset ? '#161616' : 'transparent',
                      color: customTo === d.offset ? '#22c55e' : '#888',
                      borderBottom: '1px solid #111',
                    }}
                  >
                    {d.label} · {d.date}
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Metric toggles */}
      <div className="px-4 mb-4">
        <div className="flex gap-2 flex-wrap">
          {METRICS.map(m => (
            <button
              key={m.key}
              onClick={() => toggleMetric(m.key)}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold border transition-all duration-200"
              style={{
                backgroundColor: activeMetrics.has(m.key) ? `${m.color}18` : 'transparent',
                borderColor: activeMetrics.has(m.key) ? m.color : '#222',
                color: activeMetrics.has(m.key) ? m.color : '#444',
              }}
            >
              <div
                className="w-1.5 h-1.5 rounded-full"
                style={{ backgroundColor: activeMetrics.has(m.key) ? m.color : '#333' }}
              />
              {m.label}
            </button>
          ))}
        </div>
      </div>

      {/* No data message */}
      {points.length === 0 && (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl p-6 text-center">
            <p className="text-[#888] text-sm">Nenhuma amostra registrada ainda neste período.</p>
            <p className="text-[#333] text-xs mt-2">O app coleta dados a cada minuto — volte daqui a pouco para ver os gráficos.</p>
          </div>
        </div>
      )}

      {/* Main Chart */}
      {points.length > 0 && activeList.length > 0 && (
        <div className="bg-[#040404] border-t border-b border-[#111] px-2 py-4 mb-4">
          {activeList.length === 1 ? (
            <ResponsiveContainer width="100%" height={260}>
              <AreaChart data={points} margin={{ left: -10, right: 10 }}>
                <defs>
                  <linearGradient id={`grad-${primaryMetric.key}`} x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor={primaryMetric.color} stopOpacity={0.25} />
                    <stop offset="95%" stopColor={primaryMetric.color} stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="2 4" stroke="#111" vertical={false} />
                <XAxis
                  dataKey={xKey}
                  tickFormatter={xFormatter}
                  stroke="#222"
                  tick={{ fill: '#444', fontSize: 10 }}
                  interval={intervalX}
                  axisLine={false}
                  tickLine={false}
                />
                <YAxis
                  domain={primaryMetric.domain}
                  stroke="#222"
                  tick={{ fill: '#444', fontSize: 10 }}
                  axisLine={false}
                  tickLine={false}
                  tickFormatter={v => primaryMetric.unit === '%' ? `${v}%` : `${Math.round(v)}`}
                />
                <Tooltip content={<ChartTooltip />} cursor={{ stroke: '#333', strokeWidth: 1 }} />
                <Area
                  type="monotone"
                  dataKey={primaryMetric.key}
                  stroke={primaryMetric.color}
                  strokeWidth={2}
                  fill={`url(#grad-${primaryMetric.key})`}
                  name={primaryMetric.label}
                  dot={false}
                  activeDot={{ r: 4, fill: primaryMetric.color, strokeWidth: 0 }}
                />
              </AreaChart>
            </ResponsiveContainer>
          ) : (
            <ResponsiveContainer width="100%" height={260}>
              <LineChart data={points} margin={{ left: -10, right: 10 }}>
                <CartesianGrid strokeDasharray="2 4" stroke="#111" vertical={false} />
                <XAxis
                  dataKey={xKey}
                  tickFormatter={xFormatter}
                  stroke="#222"
                  tick={{ fill: '#444', fontSize: 10 }}
                  interval={intervalX}
                  axisLine={false}
                  tickLine={false}
                />
                <YAxis
                  yAxisId="left"
                  stroke="#222"
                  tick={{ fill: '#444', fontSize: 10 }}
                  axisLine={false}
                  tickLine={false}
                />
                <Tooltip content={<ChartTooltip />} cursor={{ stroke: '#333', strokeWidth: 1 }} />
                {activeList.map((m) => (
                  <Line
                    key={m.key}
                    yAxisId="left"
                    type="monotone"
                    dataKey={m.key}
                    stroke={m.color}
                    strokeWidth={1.5}
                    dot={false}
                    name={m.label}
                    activeDot={{ r: 3, fill: m.color, strokeWidth: 0 }}
                  />
                ))}
              </LineChart>
            </ResponsiveContainer>
          )}
        </div>
      )}

      {/* Stats grid for active metrics */}
      {points.length > 0 && (
        <div className="px-4 mb-4 space-y-3">
          {METRICS.filter(m => activeMetrics.has(m.key)).map(m => {
            const s = computeStats(points, m);
            return (
              <div key={m.key} className="bg-[#060606] border border-[#111] rounded-2xl p-4">
                <div className="flex items-center gap-2 mb-3">
                  <div className="w-2 h-2 rounded-full" style={{ backgroundColor: m.color }} />
                  <span className="text-[#666] text-xs uppercase tracking-widest font-medium">{m.label}</span>
                </div>
                <div className="grid grid-cols-4 gap-3">
                  <div className="text-center">
                    <div className="text-[#444] text-[10px] uppercase tracking-widest mb-1">Mín</div>
                    <div className="text-white text-sm font-bold">{m.format(s.min)}</div>
                  </div>
                  <div className="text-center">
                    <div className="text-[#444] text-[10px] uppercase tracking-widest mb-1">Máx</div>
                    <div className="text-sm font-bold" style={{ color: m.color }}>{m.format(s.max)}</div>
                  </div>
                  <div className="text-center">
                    <div className="text-[#444] text-[10px] uppercase tracking-widest mb-1">Média</div>
                    <div className="text-white text-sm font-bold">{m.format(s.avg)}</div>
                  </div>
                  <div className="text-center">
                    <div className="text-[#444] text-[10px] uppercase tracking-widest mb-1">Atual</div>
                    <div className="text-white text-sm font-bold">{m.format(s.last)}</div>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Daily summary table (week/custom) */}
      {mode !== 'day' && summaries.length > 0 && (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl overflow-hidden">
            <div className="px-4 pt-4 pb-3 border-b border-[#111]">
              <span className="text-white font-semibold text-sm">Resumo por dia</span>
            </div>
            <div className="divide-y divide-[#0d0d0d]">
              {summaries
                .slice(0, mode === 'week' ? 7 : customFrom - customTo + 1)
                .map((s: DaySummary, i: number) => (
                  <div key={i} className="px-4 py-3 flex items-center gap-4">
                    <div className="w-16">
                      <div className="text-[#666] text-xs">{s.label}</div>
                    </div>
                    <div className="flex-1 grid grid-cols-3 gap-2 text-center">
                      <div>
                        <div className="text-[10px] text-[#333] uppercase tracking-widest">Nível</div>
                        <div className="text-[#22c55e] text-xs font-bold">{s.minLevel}→{s.maxLevel}%</div>
                      </div>
                      <div>
                        <div className="text-[10px] text-[#333] uppercase tracking-widest">Temp</div>
                        <div className="text-[#f97316] text-xs font-bold">{s.maxTemp}°C</div>
                      </div>
                      <div>
                        <div className="text-[10px] text-[#333] uppercase tracking-widest">Corrente</div>
                        <div className="text-[#3b82f6] text-xs font-bold">{s.avgCurrent} mA</div>
                      </div>
                    </div>
                  </div>
                ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default AnalyticsPage;
