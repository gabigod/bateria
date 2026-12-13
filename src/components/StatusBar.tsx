import React from 'react';

interface StatusBarProps {
  label: string;
  value: string;
  percentage: number;
  color?: string;
}

const StatusBar: React.FC<StatusBarProps> = ({
  label,
  value,
  percentage,
  color = '#facc15',
}) => {
  return (
    <div className="mb-3">
      <div className="flex justify-between items-center mb-1.5">
        <span className="text-gray-400 text-sm">{label}</span>
        <span className="text-gray-200 text-sm font-medium">{value}</span>
      </div>
      <div className="w-full h-2 bg-gray-700/50 rounded-full overflow-hidden">
        <div
          className="h-full rounded-full transition-all duration-700 ease-out"
          style={{
            width: `${Math.min(100, percentage)}%`,
            backgroundColor: color,
            boxShadow: `0 0 8px ${color}40`,
          }}
        />
      </div>
    </div>
  );
};

export default StatusBar;
