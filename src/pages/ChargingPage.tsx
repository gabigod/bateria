import React, { useState, useEffect } from 'react';
import { getDaySamples, getChargingSessions, type DaySample, type ChargingSession } from '../native/bridge';
import {
  AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer,
  LineChart, Line, BarChart, Bar, Cell,
} from 'recharts';
import ChartTooltip from '../components/ChartTooltip';
import { useBattery, fmtAmps, fmtWatts } from '../hooks/useBattery';

const ChargingPage: React.FC = () => {
  const { status } = useBattery();
  const [sessions, setSessions] = useState<ChargingSession[]>([]);
  const [today, setToday] = useState<DaySample[]>([]);

  useEffect(() => {
    const load = () => {
      setSessions(getChargingSessions(10));
      setToday(getDaySamples(0));
    };
    load();
    const i = setInterval(load, 30_000);
    return () => clearInterval(i);
  }, []);

  const chargingPoints = today.filter(p => p.current > 0);
  const lastSession = sessions[0];

  const sessionBarData = sessions.slice(0, 7).reverse().map(s => ({
    name: s.date.split(',')[0],
    energy: s.energyAddedMah,
    temp: s.maxTemp,
  }));

  const FAST_COLOR = '#eab308';
  const NORMAL_COLOR = '#3b82f6';

  return (
    <div className="pb-28">
      <div className="px-4 pt-6 pb-4">
        <h1 className="text-white text-xl font-bold tracking-tight">Carregamento</h1>
        <p className="text-[#444] text-sm mt-0.5">
          {status.charging ? 'Carregando agora' : 'Histórico e análise de carga'}
        </p>
      </div>

      {/* Estado atual (se carregando) */}
      <div className="px-4 mb-4">
        <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
          <div className="text-[#555] text-xs uppercase tracking-widest mb-3">Agora</div>
          {status.charging ? (
            <div className="grid grid-cols-2 gap-3">
              {[
                { label: 'Nível', value: `${status.level}%`, color: '#22c55e' },
                { label: 'Corrente', value: fmtAmps(status.currentMilliAmps), color: '#06b6d4' },
                { label: 'Potência', value: fmtWatts(status.powerW), color: '#eab308' },
                { label: 'Temperatura', value: `${status.temperatureC.toFixed(1)}°C`, color: '#f97316' },
              ].map(item => (
                <div key={item.label} className="bg-[#0a0a0a] border border-[#111] rounded-xl p-3">
                  <div className="text-[#444] text-[10px] uppercase tracking-widest mb-1">{item.label}</div>
                  <div className="font-bold text-lg" style={{ color: item.color }}>{item.value}</div>
                </div>
              ))}
            </div>
          ) : (
            <p className="text-[#444] text-sm">Não está carregando — os dados aparecem quando conectar o carregador.</p>
          )}
        </div>
      </div>

      {/* Último carregamento (sessão real) */}
      {lastSession ? (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl p-5">
            <div className="text-[#555] text-xs uppercase tracking-widest mb-1">Último carregamento</div>
            <div className="text-[#333] text-xs mb-4">{lastSession.date} · {lastSession.chargerType}</div>

            <div className="grid grid-cols-2 gap-3 mb-4">
              {[
                { label: 'Início', value: `${lastSession.startLevel}%`, color: '#ef4444' },
                { label: 'Fim', value: `${lastSession.endLevel}%`, color: '#22c55e' },
                { label: 'Duração', value: `${Math.floor(lastSession.durationMin)}min`, color: '#eab308' },
                { label: 'Temp. máx.', value: `${lastSession.maxTemp}°C`, color: '#f97316' },
                { label: 'Energia adicionada', value: `${Math.round(lastSession.energyAddedMah)} mAh`, color: '#22c55e' },
                { label: 'Corrente média', value: `${Math.round(lastSession.avgCurrent)} mA`, color: '#06b6d4' },
              ].map(item => (
                <div key={item.label} className="bg-[#0a0a0a] border border-[#111] rounded-xl p-3">
                  <div className="text-[#444] text-[10px] uppercase tracking-widest mb-1">{item.label}</div>
                  <div className="font-bold text-lg" style={{ color: item.color }}>{item.value}</div>
                </div>
              ))}
            </div>

            {/* progress bar of charge */}
            <div className="flex items-center gap-2">
              <span className="text-[#333] text-xs">{lastSession.startLevel}%</span>
              <div className="flex-1 h-2 bg-[#111] rounded-full overflow-hidden">
                <div
                  className="h-full rounded-full"
                  style={{
                    marginLeft: `${lastSession.startLevel}%`,
                    width: `${lastSession.endLevel - lastSession.startLevel}%`,
                    background: 'linear-gradient(90deg, #eab308, #22c55e)',
                    boxShadow: '0 0 8px #22c55e40',
                  }}
                />
              </div>
              <span className="text-[#444] text-xs">{lastSession.endLevel}%</span>
            </div>
          </div>
        </div>
      ) : (
        <div className="px-4 mb-4">
          <div className="bg-[#060606] border border-[#111] rounded-2xl p-6 text-center">
            <p className="text-[#888] text-sm">Nenhuma sessão de carregamento registrada ainda.</p>
            <p className="text-[#333] text-xs mt-2">Conecte o carregador — o app registra automaticamente.</p>
          </div>
        </div>
      )}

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
                <XAxis dataKey="time" stroke="#222" tick={{ fill: '#444', fontSize: 10 }} interval={Math.max(1, Math.floor(chargingPoints.length / 5))} axisLine={false} tickLine={false} />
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
                <XAxis dataKey="time" stroke="#222" tick={{ fill: '#444', fontSize: 10 }} interval={Math.max(1, Math.floor(chargingPoints.length / 5))} axisLine={false} tickLine={false} />
                <YAxis stroke="#222" tick={{ fill: '#444', fontSize: 10 }} axisLine={false} tickLine={false} />
                <Tooltip content={<ChartTooltip />} cursor={{ stroke: '#222', strokeWidth: 1 }} />
                <Line type="monotone" dataKey="current" stroke="#06b6d4" strokeWidth={1.5} dot={false} name="Corrente mA" activeDot={{ r: 3, strokeWidth: 0 }} />
              </LineChart>
            </ResponsiveContainer>
          </div>
        </div>
      )}

      {/* Energy per session bar */}
      {sessions.length > 0 && (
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
                    <Cell key={i} fill={i === sessionBarData.length - 1 ? '#22c55e' : '#1a3a2a'} />
                  ))}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      )}

      {/* Session list */}
      {sessions.length > 0 && (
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
                    <div className="text-[#444] text-xs mt-0.5">{s.chargerType} · média {Math.round(s.avgCurrent)} mA</div>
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
                  <span>⏱ {Math.floor(s.durationMin)}min</span>
                  <span>⚡ {Math.round(s.energyAddedMah)} mAh</span>
                  <span>🌡 {s.maxTemp}°C</span>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};

export default ChargingPage;
