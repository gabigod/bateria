import React from 'react';

interface TooltipProps {
  active?: boolean;
  payload?: Array<{ name: string; value: number; color: string; unit?: string }>;
  label?: string;
}

const ChartTooltip: React.FC<TooltipProps> = ({ active, payload, label }) => {
  if (!active || !payload?.length) return null;
  return (
    <div className="bg-[#0d0d0d] border border-[#222] rounded-xl p-3 text-xs shadow-2xl">
      <div className="text-[#555] mb-2">{label}</div>
      {payload.map((p, i) => (
        <div key={i} className="flex items-center gap-2 mb-1">
          <div className="w-2 h-2 rounded-full" style={{ backgroundColor: p.color }} />
          <span className="text-[#777]">{p.name}</span>
          <span className="font-bold ml-auto pl-4" style={{ color: p.color }}>
            {typeof p.value === 'number' ? p.value.toFixed(1) : p.value}{p.unit ?? ''}
          </span>
        </div>
      ))}
    </div>
  );
};

export default ChartTooltip;
