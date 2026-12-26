import React from 'react';

interface ShieldPowerButtonProps {
  connected: boolean;
  connecting: boolean;
  compact: boolean;
  label: string;
  onClick: () => void;
}

export const ShieldPowerButton: React.FC<ShieldPowerButtonProps> = ({
  connected,
  connecting,
  compact,
  label,
  onClick,
}) => {
  const diameter = compact ? 188 : 216;
  const innerRing = diameter - 16;
  const coreDiameter = diameter - 34;

  const glowColor = connected
    ? 'var(--gb-glow-active)'
    : connecting
      ? 'var(--gb-glow-connecting)'
      : 'var(--gb-glow-idle)';

  const coreGradient = connected
    ? 'linear-gradient(145deg, #4D965F 0%, #2D603B 100%)'
    : 'linear-gradient(145deg, #2E5E3E 0%, #1B3826 100%)';

  const iconColor = connected || connecting ? '#B8E986' : 'rgba(7, 20, 11, 0.85)';

  return (
    <div
      className="relative flex items-center justify-center select-none"
      style={{ width: diameter, height: diameter }}
    >
      {/* Outer breathing glow ring */}
      <div
        className={`absolute inset-0 rounded-full transition-colors duration-500 ${
          connected || connecting ? 'animate-goblin-pulse' : ''
        }`}
        style={{
          border: `1px solid ${glowColor}`,
          opacity: connected ? 0.45 : 0.25,
          backgroundColor: glowColor,
          filter: 'blur(0px)',
        }}
      />
      <div
        className={`absolute inset-0 rounded-full pointer-events-none transition-opacity duration-500 ${
          connected ? 'opacity-15' : 'opacity-5'
        }`}
        style={{
          backgroundColor: glowColor,
          transform: connected || connecting ? 'scale(1.12)' : 'scale(1)',
          filter: 'blur(26px)',
        }}
      />

      {/* Middle translucent bevel ring */}
      <div
        className="absolute rounded-full transition-colors duration-500 pointer-events-none"
        style={{
          width: innerRing,
          height: innerRing,
          border: `9px solid ${glowColor}`,
          opacity: 0.16,
        }}
      />

      {/* Primary circular button */}
      <button
        type="button"
        onClick={onClick}
        aria-label={label}
        aria-pressed={connected}
        className="relative flex items-center justify-center rounded-full cursor-pointer transition-transform duration-150 active:scale-95 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--gb-primary)] focus-visible:ring-offset-4 focus-visible:ring-offset-[var(--gb-bg)]"
        style={{
          width: coreDiameter,
          height: coreDiameter,
          background: coreGradient,
          border: '1px solid rgba(130, 184, 146, 0.32)',
          boxShadow: connected
            ? '0 14px 40px -10px rgba(95, 225, 122, 0.35)'
            : '0 14px 36px -12px rgba(0, 0, 0, 0.65)',
        }}
      >
        <svg
          width="60"
          height="60"
          viewBox="0 0 56 56"
          fill="none"
          aria-hidden="true"
          className="overflow-visible"
        >
          {/* Shield contour matching HomeScreen.kt */}
          <path
            d="M28 3 L49.3 10.6 L47 32 C45.4 42.6 37 51 28 54.3 C19 51 10.6 42.6 9 32 L6.7 10.6 Z"
            stroke={iconColor}
            strokeWidth="3.8"
            strokeLinecap="round"
            strokeLinejoin="round"
          />

          {connected ? (
            <path
              d="M18 29.7 L25.2 37 L38.6 21.8"
              stroke={iconColor}
              strokeWidth="3.8"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          ) : (
            <g>
              <g
                className={connecting ? 'animate-goblin-spin' : ''}
                style={{ transformOrigin: '28px 31.3px' }}
              >
                <path
                  d="M21.3 24.6 A 9.5 9.5 0 1 0 34.7 24.6"
                  stroke={iconColor}
                  strokeWidth="3.8"
                  strokeLinecap="round"
                />
              </g>
              <line
                x1="28"
                y1="17.8"
                x2="28"
                y2="29"
                stroke={iconColor}
                strokeWidth="3.8"
                strokeLinecap="round"
              />
            </g>
          )}
        </svg>
      </button>
    </div>
  );
};
