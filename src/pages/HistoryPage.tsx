import React, { useState, useEffect } from 'react';
import { getDailySummaries, isNative, type DaySummary } from '../native/bridge';
import {
  AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer,
  BarChart, Bar, Cell,
} from 'recharts';
import ChartTooltip from '../components/ChartTooltip';

const HistoryPage: React.FC = () => {
  const [view, setView] = useState<'list' | 'chart'>('list');
  const [summaries, setSummaries] = useState<DaySummary[]>([]);

  useEffect(() => {
    const load = () => setSummaries(getDailySummaries(30));
    load();
    const i = setInterval(load, 60_000);
    return () => clearInterval(i);
  }, []);

  const drainData = summaries.slice(0, 14).reverse().map(s => ({
    day: s.label,
    drain: s.totalDrain,
    screen: s.screenTime,
    charges: s.charges,
  }));

  const tempData = summaries.slice(0, 14).reverse().map(s => ({
    day: s.label,
    max: s.maxTemp,
    avg: s.avgTemp,
    min: s.minTemp,
  }));

  return (
    <div className="pb-28">
      <div className="px-4 pt-6 pb-4 flex items-center justify-between">
        <div>
          <h1 className="text-white text-xl font-bold tracking-tight">Histórico</h1>
          <p className="text-[#444] text-sm mt-0.5">
            {summaries.length > 0 ? `${summaries.length} dias monitorados` : 'Aguardando dados'}
          </p>
        </div>
        <div className="flex gap-1 bg-[#0a0a0a] border border-[#1a1a1a] rounded-xl p-1">
          {(['list', 'chart'] as const).map(v => (
            <button
              key={v}
              onClick={() => setView(v)}
              className="px-3 py-1.5 rounded-lg text-xs font-semibold transition-all"
              style={{
                background: view === v ? '#1a1a1a' : 'transparent',
                color: view === v ? '#fff' : '#555',
              }}
            >
              {v === 'list' ? '☰ Lista' : '📊 Gráfico'}
            </button>
          ))}
        </div>
      </div>

      {/* Stat summary cards — médias reais dos dias monitorados */}
      <div className="px-4 mb-4 grid grid-cols-2 gap-3">
        {(() => {
          const n = summaries.length || 1;
          const avg = (f: (s: DaySummary) => number) => summaries.reduce((a, s) => a + f(s), 0) / n;
          const avgScreen = avg(s => s.screenTime);
          const avgDrain = avg(s => s.totalDrain);
          const avgCharges = avg(s => s.charges);
          const avgTemp = avg(s => s.avgTemp);
          const items = [
            { label: 'Tempo de tela médio', value: `${avgScreen.toFixed(1)}h`, sub: summaries.length > 0 ? `${n} ${n === 1 ? "dia" : "dias"}` : "sem dados", color: '#22c55e' },
            { label: 'Descarga média/dia', value: `${avgDrain.toFixed(0)}%`, sub: `máx ${Math.max(...summaries.map(s => s.totalDrain), 0).toFixed(0)}%`, color: '#ef4444' },
            { label: 'Ciclos/dia', value: avgCharges.toFixed(1), sub: 'sessões de carga', color: '#eab308' },
            { label: 'Temperatura média', value: `${avgTemp.toFixed(1)}°C`, sub: 'média do período', color: '#f97316' },
          ];
          return items.map(item => (
            <div key={item.label} className="bg-[#060606] border border-[#111] rounded-2xl p-4">
              <div className="text-[#333] text-[10px] uppercase tracking-widest mb-1">{item.label}</div>
              <div className="text-xl font-bold" style={{ color: item.color }}>{item.value}</div>
              <div className="text-[#333] text-xs mt-1">{item.sub}</div>
            </div>
          ));
        })()}
      </div>

      {summaries.length === 0 ? (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl p-6 text-center">
            <p className="text-[#888] text-sm">Nenhum dia monitorado ainda.</p>
            <p className="text-[#333] text-xs mt-2">
              O app registra amostras da bateria a cada minuto, mesmo fechado.
              Volte depois de um tempo de uso para ver o histórico.
            </p>
          </div>
        </div>
      ) : view === 'chart' ? (
        <>
          {/* Drain bar chart */}
          <div className="px-4 mb-4">
            <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
              <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Descarga diária (%)</div>
              <ResponsiveContainer width="100%" height={180}>
                <BarChart data={drainData} margin={{ left: -10, right: 10 }}>
                  <CartesianGrid strokeDasharray="2 4" stroke="#0d0d0d" vertical={false} />
                  <XAxis dataKey="day" stroke="#222" tick={{ fill: '#444', fontSize: 9 }} axisLine={false} tickLine={false} interval={1} />
                  <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} domain={[0, 100]} axisLine={false} tickLine={false} />
                  <Tooltip content={<ChartTooltip />} cursor={{ fill: '#ffffff05' }} />
                  <Bar dataKey="drain" name="Descarga %" radius={[4, 4, 0, 0]}>
                    {drainData.map((d, i) => (
                      <Cell key={i} fill={d.drain > 85 ? '#ef4444' : d.drain > 60 ? '#eab308' : '#22c55e'} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Temperature 14 days */}
          <div className="px-4 mb-4">
            <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
              <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Temperatura — últimos dias</div>
              <ResponsiveContainer width="100%" height={180}>
                <AreaChart data={tempData} margin={{ left: -10, right: 10 }}>
                  <defs>
                    <linearGradient id="tempHistGrad" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#f97316" stopOpacity={0.2} />
                      <stop offset="95%" stopColor="#f97316" stopOpacity={0} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="2 4" stroke="#0d0d0d" vertical={false} />
                  <XAxis dataKey="day" stroke="#222" tick={{ fill: '#444', fontSize: 9 }} axisLine={false} tickLine={false} interval={1} />
                  <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} domain={[20, 50]} axisLine={false} tickLine={false} />
                  <Tooltip content={<ChartTooltip />} cursor={{ stroke: '#222', strokeWidth: 1 }} />
                  <Area type="monotone" dataKey="max" stroke="#f97316" fill="url(#tempHistGrad)" strokeWidth={1.5} dot={false} name="Máx °C" activeDot={{ r: 3, strokeWidth: 0 }} />
                  <Area type="monotone" dataKey="avg" stroke="#eab308" fill="none" strokeWidth={1} dot={false} name="Média °C" />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Screen time chart */}
          <div className="px-4 mb-4">
            <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
              <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Tempo de tela (horas)</div>
              <ResponsiveContainer width="100%" height={160}>
                <BarChart data={drainData} margin={{ left: -10, right: 10 }}>
                  <CartesianGrid strokeDasharray="2 4" stroke="#0d0d0d" vertical={false} />
                  <XAxis dataKey="day" stroke="#222" tick={{ fill: '#444', fontSize: 9 }} axisLine={false} tickLine={false} interval={1} />
                  <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} axisLine={false} tickLine={false} />
                  <Tooltip content={<ChartTooltip />} cursor={{ fill: '#ffffff05' }} />
                  <Bar dataKey="screen" name="Horas" radius={[4, 4, 0, 0]} fill="#3b82f6" />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
        </>
      ) : (
        <>
          {/* Day list */}
          <div className="px-4 mb-4">
            <div className="bg-[#060606] border border-[#111] rounded-2xl overflow-hidden">
              <div className="px-5 pt-4 pb-3 border-b border-[#0d0d0d]">
                <span className="text-[#555] text-xs uppercase tracking-widest">Resumo diário</span>
              </div>
              <div className="divide-y divide-[#080808]">
                {summaries.slice(0, 30).map((s, i) => (
                  <div key={i} className="px-5 py-3.5">
                    <div className="flex items-center justify-between mb-2">
                      <span className="text-white text-sm font-semibold">{s.label}</span>
                      <span className="text-[#333] text-xs">{s.date}</span>
                    </div>
                    <div className="grid grid-cols-4 gap-2">
                      <div>
                        <div className="text-[#22c55e] text-xs font-bold">{s.minLevel}→{s.maxLevel}%</div>
                        <div className="text-[#333] text-[10px]">Nível</div>
                      </div>
                      <div>
                        <div className="text-[#f97316] text-xs font-bold">{s.maxTemp}°C</div>
                        <div className="text-[#333] text-[10px]">Temp máx</div>
                      </div>
                      <div>
                        <div className="text-[#eab308] text-xs font-bold">{s.screenTime}h</div>
                        <div className="text-[#333] text-[10px]">Tela</div>
                      </div>
                      <div>
                        <div className="text-[#a855f7] text-xs font-bold">{s.cycleCount}</div>
                        <div className="text-[#333] text-[10px]">Ciclos</div>
                      </div>
                    </div>
                    {/* mini level bar */}
                    <div className="mt-2.5 h-1 bg-[#111] rounded-full overflow-hidden">
                      <div
                        className="h-full rounded-full"
                        style={{
                          marginLeft: `${s.minLevel}%`,
                          width: `${Math.max(0, s.maxLevel - s.minLevel)}%`,
                          backgroundColor: '#22c55e',
                          opacity: 0.6,
                        }}
                      />
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </>
      )}
    </div>
  );
};

export default HistoryPage;
