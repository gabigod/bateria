import React from 'react';
import { getDayPoints, getChargingSessions } from '../data/batteryData';
import {
  AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer,
  LineChart, Line, BarChart, Bar, Cell,
} from 'recharts';
import ChartTooltip from '../components/ChartTooltip';

const ChargingPage: React.FC = () => {
  const todayPoints = getDayPoints(0);
  const chargingPoints = todayPoints.filter(p => p.current > 0);
  const sessions = getChargingSessions();

  const sessionBarData = sessions.map(s => ({
    name: s.date.split(',')[0],
    energy: s.energyAdded,
    temp: s.maxTemp,
    start: s.startLevel,
    end: s.endLevel,
  }));

  const FAST_COLOR = '#eab308';
  const NORMAL_COLOR = '#3b82f6';

  return (
    <div className="pb-24">
      <div className="px-4 pt-6 pb-4">
        <h1 className="text-white text-xl font-bold tracking-tight">Carregamento</h1>
        <p className="text-[#444] text-sm mt-0.5">Histórico e análise de carga</p>
      </div>

      {/* Last charge summary */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-1">Último carregamento</div>
          <div className="text-[#333] text-xs mb-4">Hoje, 14:30 · USB-C PD 25W</div>

          <div className="grid grid-cols-2 gap-3 mb-4">
            {[
              { label: 'Início', value: '15%', color: '#ef4444' },
              { label: 'Fim', value: '85%', color: '#22c55e' },
              { label: 'Duração', value: '1h 12min', color: '#eab308' },
              { label: 'Temp. máx.', value: '38.2°C', color: '#f97316' },
              { label: 'Energia adicionada', value: '3.150 mAh', color: '#22c55e' },
              { label: 'Eficiência', value: '94%', color: '#a855f7' },
            ].map(item => (
              <div key={item.label} className="bg-[#0a0a0a] border border-[#111] rounded-xl p-3">
                <div className="text-[#444] text-[10px] uppercase tracking-widest mb-1">{item.label}</div>
                <div className="font-bold text-lg" style={{ color: item.color }}>{item.value}</div>
              </div>
            ))}
          </div>

          {/* progress bar of charge */}
          <div className="flex items-center gap-2">
            <span className="text-[#333] text-xs">15%</span>
            <div className="flex-1 h-2 bg-[#111] rounded-full overflow-hidden">
              <div
                className="h-full rounded-full"
                style={{
                  marginLeft: '15%',
                  width: '70%',
                  background: 'linear-gradient(90deg, #eab308, #22c55e)',
                  boxShadow: '0 0 8px #22c55e40',
                }}
              />
            </div>
            <span className="text-[#444] text-xs">85%</span>
          </div>
        </div>
      </div>

      {/* Charging curve */}
      {chargingPoints.length > 0 && (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
            <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Curva de carregamento (hoje)</div>
            <ResponsiveContainer width="100%" height={200}>
              <AreaChart data={chargingPoints} margin={{ left: -10, right: 10 }}>
                <defs>
                  <linearGradient id="chargeGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#eab308" stopOpacity={0.25} />
                    <stop offset="95%" stopColor="#eab308" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="2 4" stroke="#0d0d0d" vertical={false} />
                <XAxis dataKey="time" stroke="#222" tick={{ fill: '#444', fontSize: 10 }} interval={Math.floor(chargingPoints.length / 5)} axisLine={false} tickLine={false} />
                <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} domain={[0, 100]} axisLine={false} tickLine={false} />
                <Tooltip content={<ChartTooltip />} cursor={{ stroke: '#222', strokeWidth: 1 }} />
                <Area type="monotone" dataKey="level" stroke="#eab308" fill="url(#chargeGrad)" strokeWidth={2} dot={false} name="Nível %" activeDot={{ r: 3, strokeWidth: 0 }} />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>
      )}

      {/* Current during charge */}
      {chargingPoints.length > 0 && (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
            <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Corrente de carregamento</div>
            <ResponsiveContainer width="100%" height={160}>
              <LineChart data={chargingPoints} margin={{ left: -10, right: 10 }}>
                <CartesianGrid strokeDasharray="2 4" stroke="#0d0d0d" vertical={false} />
                <XAxis dataKey="time" stroke="#222" tick={{ fill: '#444', fontSize: 10 }} interval={Math.floor(chargingPoints.length / 5)} axisLine={false} tickLine={false} />
                <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} axisLine={false} tickLine={false} />
                <Tooltip content={<ChartTooltip />} cursor={{ stroke: '#222', strokeWidth: 1 }} />
                <Line type="monotone" dataKey="current" stroke="#06b6d4" strokeWidth={1.5} dot={false} name="Corrente mA" activeDot={{ r: 3, strokeWidth: 0 }} />
              </LineChart>
            </ResponsiveContainer>
          </div>
        </div>
      )}

      {/* Energy per session bar */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-4">Energia por sessão (mAh)</div>
          <ResponsiveContainer width="100%" height={160}>
            <BarChart data={sessionBarData} margin={{ left: -10, right: 10 }}>
              <CartesianGrid strokeDasharray="2 4" stroke="#0d0d0d" vertical={false} />
              <XAxis dataKey="name" stroke="#222" tick={{ fill: '#444', fontSize: 10 }} axisLine={false} tickLine={false} />
              <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} axisLine={false} tickLine={false} />
              <Tooltip content={<ChartTooltip />} cursor={{ fill: '#ffffff08' }} />
              <Bar dataKey="energy" name="mAh" radius={[6, 6, 0, 0]}>
                {sessionBarData.map((_s, i) => (
                  <Cell key={i} fill={i === 0 ? '#22c55e' : '#1a3a2a'} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>

      {/* Session list */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl overflow-hidden">
          <div className="px-5 pt-4 pb-3 border-b border-[#0d0d0d]">
            <span className="text-[#555] text-xs uppercase tracking-widest">Sessões</span>
          </div>
          {sessions.map((s, i) => (
            <div key={s.id} className={`px-5 py-4 ${i < sessions.length - 1 ? 'border-b border-[#0a0a0a]' : ''}`}>
              <div className="flex justify-between items-start mb-3">
                <div>
                  <div className="text-white text-sm font-semibold">{s.date}</div>
                  <div className="text-[#444] text-xs mt-0.5">{s.chargerType}</div>
                </div>
                <span
                  className="text-[10px] px-2.5 py-1 rounded-full font-semibold uppercase tracking-widest"
                  style={{
                    background: s.speed === 'Rápido' ? '#eab30820' : '#3b82f620',
                    color: s.speed === 'Rápido' ? FAST_COLOR : NORMAL_COLOR,
                  }}
                >
                  {s.speed}
                </span>
              </div>
              <div className="flex items-center gap-2 mb-3">
                <span className="text-[#333] text-xs w-6 text-right">{s.startLevel}%</span>
                <div className="flex-1 h-1.5 bg-[#111] rounded-full overflow-hidden relative">
                  <div
                    className="absolute h-full rounded-full"
                    style={{
                      left: `${s.startLevel}%`,
                      width: `${s.endLevel - s.startLevel}%`,
                      background: 'linear-gradient(90deg, #eab308, #22c55e)',
                    }}
                  />
                </div>
                <span className="text-[#555] text-xs w-6">{s.endLevel}%</span>
              </div>
              <div className="flex justify-between text-[#444] text-xs">
                <span>⏱ {s.duration}</span>
                <span>⚡ {s.energyAdded.toLocaleString('pt-BR')} mAh</span>
                <span>🌡 {s.maxTemp}°C</span>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};

export default ChargingPage;
