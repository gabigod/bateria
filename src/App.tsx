import React, { useState, useEffect } from 'react';
import DischargingPage from './pages/DischargingPage';
import AnalyticsPage from './pages/AnalyticsPage';
import ChargingPage from './pages/ChargingPage';
import HealthPage from './pages/HealthPage';
import HistoryPage from './pages/HistoryPage';
import { isNative, hasUsagePermission, openUsageAccessSettings } from './native/bridge';

type Tab = 'monitor' | 'analytics' | 'charging' | 'health' | 'history';

const NAV_ITEMS: { id: Tab; label: string }[] = [
  { id: 'monitor',   label: 'Monitor' },
  { id: 'analytics', label: 'Análise' },
  { id: 'charging',  label: 'Carga' },
  { id: 'health',    label: 'Saúde' },
  { id: 'history',   label: 'Histórico' },
];

const MonitorIcon = ({ active }: { active: boolean }) => (
  <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={active ? 2 : 1.5} strokeLinecap="round" strokeLinejoin="round">
    <rect x="2" y="7" width="16" height="10" rx="2" />
    <line x1="22" y1="11" x2="22" y2="13" strokeWidth={3} />
    {active && <rect x="5" y="10" width="5" height="4" rx="1" fill="currentColor" stroke="none" />}
  </svg>
);

const AnalyticsIcon = ({ active }: { active: boolean }) => (
  <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={active ? 2 : 1.5} strokeLinecap="round" strokeLinejoin="round">
    <polyline points="22 12 18 12 15 21 9 3 6 12 2 12" />
  </svg>
);

const ChargingIcon = ({ active }: { active: boolean }) => (
  <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={active ? 2 : 1.5} strokeLinecap="round" strokeLinejoin="round">
    <polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2" fill={active ? 'currentColor' : 'none'} fillOpacity={active ? 0.2 : 0} />
  </svg>
);

const HeartIcon = ({ active }: { active: boolean }) => (
  <svg width="22" height="22" viewBox="0 0 24 24" fill={active ? 'currentColor' : 'none'} fillOpacity={active ? 0.2 : 0} stroke="currentColor" strokeWidth={active ? 2 : 1.5} strokeLinecap="round" strokeLinejoin="round">
    <path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z" />
  </svg>
);

const HistoryIcon = ({ active }: { active: boolean }) => (
  <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={active ? 2 : 1.5} strokeLinecap="round" strokeLinejoin="round">
    <circle cx="12" cy="12" r="10" />
    <polyline points="12 6 12 12 16 14" />
  </svg>
);

const TAB_COLORS: Record<Tab, string> = {
  monitor:   '#22c55e',
  analytics: '#06b6d4',
  charging:  '#eab308',
  health:    '#ef4444',
  history:   '#a855f7',
};

const App: React.FC = () => {
  const [activeTab, setActiveTab] = useState<Tab>('monitor');
  // Diálogo de permissão de uso: aparece no primeiro uso do APK enquanto não concedida
  const [permDialog, setPermDialog] = useState(false);

  useEffect(() => {
    if (!isNative()) return;
    if (!hasUsagePermission()) setPermDialog(true);
    // Vigia: quando o usuário conceder, fecha o diálogo automaticamente
    const i = setInterval(() => {
      if (hasUsagePermission()) setPermDialog(false);
    }, 2000);
    return () => clearInterval(i);
  }, []);

  const renderPage = () => {
    switch (activeTab) {
      case 'monitor':   return <DischargingPage />;
      case 'analytics': return <AnalyticsPage />;
      case 'charging':  return <ChargingPage />;
      case 'health':    return <HealthPage />;
      case 'history':   return <HistoryPage />;
    }
  };

  const getIcon = (id: Tab, active: boolean) => {
    switch (id) {
      case 'monitor':   return <MonitorIcon active={active} />;
      case 'analytics': return <AnalyticsIcon active={active} />;
      case 'charging':  return <ChargingIcon active={active} />;
      case 'health':    return <HeartIcon active={active} />;
      case 'history':   return <HistoryIcon active={active} />;
    }
  };

  return (
    <div className="max-w-lg mx-auto relative" style={{ backgroundColor: '#000', color: '#fff' }}>
      {/* Page content — fluxo normal do documento: o scroll é do body/WebView */}
      <div id="volt-page">{renderPage()}</div>

      {/* Permissão de uso — diálogo inicial (só no APK, enquanto não concedida) */}
      {permDialog && (
        <div
          className="fixed inset-0 z-[60] flex items-center justify-center px-6"
          style={{ background: 'rgba(0,0,0,0.85)' }}
        >
          <div className="bg-[#0a0a0a] border border-[#1f1f1f] rounded-2xl p-6 max-w-sm w-full">
            <div className="text-center mb-4">
              <div className="text-3xl mb-2">🔋</div>
              <h2 className="text-white text-lg font-bold">Acesso aos dados de uso</h2>
            </div>
            <p className="text-[#888] text-sm leading-relaxed mb-4">
              O Volt monitora a bateria de verdade e mostra quanto <b className="text-[#aaa]">cada app</b> está
              consumindo. Para isso o Android exige que você conceda o acesso aos dados de uso
              (o mesmo que apps como o AccuBattery pedem). A lista de consumo aparece
              automaticamente assim que você conceder — sem precisar reiniciar o app.
            </p>
            <div className="flex flex-col gap-2">
              <button
                onClick={() => openUsageAccessSettings()}
                className="bg-[#22c55e] text-black text-sm font-bold px-5 py-3 rounded-xl active:scale-95 transition-transform"
              >
                Conceder agora
              </button>
              <button
                onClick={() => setPermDialog(false)}
                className="bg-[#141414] text-[#777] text-sm font-medium px-5 py-2.5 rounded-xl active:scale-95 transition-transform"
              >
                Mais tarde
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Bottom Navigation */}
      <nav
        className="fixed bottom-0 left-1/2 -translate-x-1/2 w-full max-w-lg z-50"
        style={{ background: 'rgba(0,0,0,0.98)', borderTop: '1px solid #111', backdropFilter: 'blur(20px)' }}
      >
        <div className="flex justify-around items-center py-2 px-1">
          {NAV_ITEMS.map(({ id, label }) => {
            const isActive = activeTab === id;
            const color = TAB_COLORS[id];
            return (
              <button
                key={id}
                onClick={() => setActiveTab(id)}
                className="flex flex-col items-center gap-0.5 py-2 px-2 rounded-2xl transition-all duration-200 flex-1"
                style={{
                  color: isActive ? color : '#3a3a3a',
                  background: isActive ? `${color}10` : 'transparent',
                }}
              >
                <div className={`transition-transform duration-200 ${isActive ? 'scale-110' : 'scale-100'}`}>
                  {getIcon(id, isActive)}
                </div>
                <span
                  className="text-[9px] font-semibold uppercase tracking-widest transition-all"
                  style={{ color: isActive ? color : '#2a2a2a' }}
                >
                  {label}
                </span>
                {isActive && (
                  <div
                    className="w-4 h-0.5 rounded-full mt-0.5"
                    style={{ backgroundColor: color, boxShadow: `0 0 6px ${color}` }}
                  />
                )}
              </button>
            );
          })}
        </div>
        <div style={{ height: 'env(safe-area-inset-bottom, 0px)' }} />
      </nav>
    </div>
  );
};

export default App;
