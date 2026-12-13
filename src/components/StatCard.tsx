import React from 'react';

interface StatCardProps {
  label: string;
  value: string;
  sub?: string;
  color?: string;
  icon?: React.ReactNode;
}

const StatCard: React.FC<StatCardProps> = ({ label, value, sub, color = '#22c55e', icon }) => (
  <div className="bg-[#0a0a0a] border border-[#1a1a1a] rounded-2xl p-4">
    <div className="flex items-center gap-2 mb-2">
      {icon && <span style={{ color }}>{icon}</span>}
      <span className="text-[#555] text-xs uppercase tracking-widest">{label}</span>
    </div>
    <div className="text-2xl font-bold" style={{ color }}>{value}</div>
    {sub && <div className="text-[#444] text-xs mt-1">{sub}</div>}
  </div>
);

export default StatCard;
