import React, { useEffect, useRef, useState } from 'react';
import { Lock, ShieldCheck } from 'lucide-react';

export type PatternLockMode =
  | 'UNLOCK'
  | 'SET_PATTERN'
  | 'CONFIRM_PATTERN'
  | 'VERIFY_TO_DISABLE'
  | 'VERIFY_TO_CHANGE';

interface PatternLockModalProps {
  mode: PatternLockMode;
  accentColor: string;
  errorText?: string | null;
  statusText?: string | null;
  onComplete: (pattern: number[]) => Promise<'ok' | 'next' | 'error'> | 'ok' | 'next' | 'error';
  onCancel?: () => void;
  onRetrySet?: () => void;
}

const DOT_COORDS: Array<{ x: number; y: number }> = Array.from({ length: 9 }, (_, i) => {
  const row = Math.floor(i / 3);
  const col = i % 3;
  return { x: 46 + col * 84, y: 46 + row * 84 };
});

const GRID_SIZE = 260;
const HIT_RADIUS = 34;

function findMidpointDot(a: number, b: number): number | null {
  const r1 = Math.floor(a / 3);
  const c1 = a % 3;
  const r2 = Math.floor(b / 3);
  const c2 = b % 3;
  const dr = Math.abs(r2 - r1);
  const dc = Math.abs(c2 - c1);
  if ((dr === 2 && dc === 0) || (dr === 0 && dc === 2) || (dr === 2 && dc === 2)) {
    return ((r1 + r2) / 2) * 3 + (c1 + c2) / 2;
  }
  return null;
}

export function PatternLockModal({
  mode,
  accentColor,
  errorText,
  statusText,
  onComplete,
  onCancel,
  onRetrySet,
}: PatternLockModalProps) {
  const svgRef = useRef<SVGSVGElement | null>(null);
  const selectedRef = useRef<number[]>([]);
  const draggingRef = useRef(false);
  const resetTimerRef = useRef<number | null>(null);

  const [selected, setSelected] = useState<number[]>([]);
  const [pointerPos, setPointerPos] = useState<{ x: number; y: number } | null>(null);
  const [visualState, setVisualState] = useState<'normal' | 'error' | 'success'>('normal');
  const [shaking, setShaking] = useState(false);

  useEffect(() => {
    return () => {
      if (resetTimerRef.current) window.clearTimeout(resetTimerRef.current);
    };
  }, []);

  useEffect(() => {
    // Clear grid whenever switching mode cleanly
    if (resetTimerRef.current) window.clearTimeout(resetTimerRef.current);
    selectedRef.current = [];
    draggingRef.current = false;
    setSelected([]);
    setPointerPos(null);
    setVisualState('normal');
  }, [mode]);

  const toSvgCoords = (clientX: number, clientY: number) => {
    const rect = svgRef.current?.getBoundingClientRect();
    if (!rect) return null;
    const scaleX = GRID_SIZE / rect.width;
    const scaleY = GRID_SIZE / rect.height;
    return {
      x: (clientX - rect.left) * scaleX,
      y: (clientY - rect.top) * scaleY,
    };
  };

  const tryAddDot = (x: number, y: number) => {
    let hit: number | null = null;
    for (let i = 0; i < 9; i += 1) {
      const dx = x - DOT_COORDS[i].x;
      const dy = y - DOT_COORDS[i].y;
      if (Math.hypot(dx, dy) <= HIT_RADIUS) {
        hit = i;
        break;
      }
    }
    if (hit === null || selectedRef.current.includes(hit)) return;

    const last = selectedRef.current[selectedRef.current.length - 1];
    if (last !== undefined) {
      const mid = findMidpointDot(last, hit);
      if (mid !== null && !selectedRef.current.includes(mid)) {
        selectedRef.current = [...selectedRef.current, mid];
      }
    }
    selectedRef.current = [...selectedRef.current, hit];
    setSelected(selectedRef.current);
  };

  const handlePointerDown = (e: React.PointerEvent<SVGSVGElement>) => {
    if (resetTimerRef.current) {
      window.clearTimeout(resetTimerRef.current);
      resetTimerRef.current = null;
    }
    const pos = toSvgCoords(e.clientX, e.clientY);
    if (!pos) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    draggingRef.current = true;
    selectedRef.current = [];
    setSelected([]);
    setVisualState('normal');
    setPointerPos(pos);
    tryAddDot(pos.x, pos.y);
  };

  const handlePointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    if (!draggingRef.current) return;
    const pos = toSvgCoords(e.clientX, e.clientY);
    if (!pos) return;
    setPointerPos(pos);
    tryAddDot(pos.x, pos.y);
  };

  const handlePointerEnd = async () => {
    if (!draggingRef.current) return;
    draggingRef.current = false;
    setPointerPos(null);

    const pattern = [...selectedRef.current];
    if (pattern.length === 0) return;

    const outcome = await onComplete(pattern);
    if (outcome === 'error') {
      setVisualState('error');
      setShaking(true);
      window.setTimeout(() => setShaking(false), 260);
      resetTimerRef.current = window.setTimeout(() => {
        selectedRef.current = [];
        setSelected([]);
        setVisualState('normal');
      }, 780);
    } else if (outcome === 'ok' || outcome === 'next') {
      setVisualState('success');
      resetTimerRef.current = window.setTimeout(() => {
        selectedRef.current = [];
        setSelected([]);
        setVisualState('normal');
      }, 260);
    }
  };

  const stateColor =
    visualState === 'error' ? '#EF4444' : visualState === 'success' ? '#10B981' : accentColor;

  const title =
    mode === 'UNLOCK'
      ? 'TurboBrowser Locked'
      : mode === 'SET_PATTERN'
        ? 'Set Pattern Lock'
        : mode === 'CONFIRM_PATTERN'
          ? 'Confirm Pattern'
          : mode === 'VERIFY_TO_DISABLE'
            ? 'Draw Current Pattern'
            : 'Verify Current Pattern';

  const defaultSubtitle =
    mode === 'UNLOCK'
      ? 'Draw your 3×3 pattern to unlock'
      : mode === 'SET_PATTERN'
        ? 'Connect at least 4 dots to protect your browser'
        : mode === 'CONFIRM_PATTERN'
          ? 'Draw the same pattern again to confirm'
          : mode === 'VERIFY_TO_DISABLE'
            ? 'Confirm your pattern to turn off App Lock'
            : 'Draw your old pattern before setting a new one';

  const polylinePoints = selected.map((idx) => `${DOT_COORDS[idx].x},${DOT_COORDS[idx].y}`);
  if (selected.length > 0 && pointerPos) {
    polylinePoints.push(`${pointerPos.x},${pointerPos.y}`);
  }

  return (
    <div
      className="absolute inset-0 z-50 flex flex-col items-center justify-between bg-[#0B0F17] px-6 py-10 text-white select-none"
      role="dialog"
      aria-modal="true"
      aria-label={title}
    >
      {/* Top Lock Identity */}
      <div className="flex flex-col items-center text-center pt-4">
        <div
          className="flex h-14 w-14 items-center justify-center rounded-2xl border border-white/10 shadow-lg"
          style={{
            backgroundColor:
              visualState === 'error'
                ? 'rgba(239,68,68,0.16)'
                : visualState === 'success'
                  ? 'rgba(16,185,129,0.16)'
                  : 'rgba(59,130,246,0.16)',
          }}
        >
          {visualState === 'success' ? (
            <ShieldCheck className="h-7 w-7 text-emerald-400" />
          ) : (
            <Lock
              className="h-7 w-7"
              style={{ color: visualState === 'error' ? '#F87171' : accentColor }}
            />
          )}
        </div>
        <h2 className="mt-4 font-display text-xl font-bold tracking-tight text-white">
          {title}
        </h2>
        <p
          className={`mt-1.5 min-h-[32px] max-w-[260px] text-xs leading-relaxed ${
            errorText ? 'font-medium text-red-400' : 'text-slate-400'
          }`}
        >
          {errorText || statusText || defaultSubtitle}
        </p>
      </div>

      {/* Interactive 3x3 (9-Dot) Pattern Canvas */}
      <div
        className={`flex items-center justify-center transition-transform ${
          shaking ? '-translate-x-2 duration-75' : 'translate-x-0 duration-150'
        }`}
      >
        <svg
          ref={svgRef}
          viewBox={`0 0 ${GRID_SIZE} ${GRID_SIZE}`}
          onPointerDown={handlePointerDown}
          onPointerMove={handlePointerMove}
          onPointerUp={handlePointerEnd}
          onPointerCancel={handlePointerEnd}
          className="h-[260px] w-[260px] touch-none cursor-pointer"
          aria-label="3 by 3 pattern lock grid"
        >
          {polylinePoints.length > 1 && (
            <polyline
              points={polylinePoints.join(' ')}
              fill="none"
              stroke={stateColor}
              strokeOpacity={0.85}
              strokeWidth={5.5}
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          )}

          {DOT_COORDS.map((dot, idx) => {
            const isSelected = selected.includes(idx);
            return (
              <g key={idx}>
                {isSelected && (
                  <circle cx={dot.x} cy={dot.y} r={27} fill={stateColor} fillOpacity={0.18} />
                )}
                <circle
                  cx={dot.x}
                  cy={dot.y}
                  r={isSelected ? 22 : 19}
                  fill="transparent"
                  stroke={isSelected ? stateColor : '#2A3548'}
                  strokeWidth={2}
                />
                <circle
                  cx={dot.x}
                  cy={dot.y}
                  r={isSelected ? 8.5 : 6.5}
                  fill={isSelected ? stateColor : '#64748B'}
                />
              </g>
            );
          })}
        </svg>
      </div>

      {/* Footer Actions */}
      <div className="flex min-h-[44px] w-full items-center justify-center gap-4 pb-2">
        {mode === 'CONFIRM_PATTERN' && onRetrySet && (
          <button
            type="button"
            onClick={onRetrySet}
            className="h-10 rounded-xl border border-slate-700 bg-slate-800/70 px-4 text-xs font-semibold text-slate-200 transition-colors hover:bg-slate-800"
          >
            Redraw
          </button>
        )}
        {mode !== 'UNLOCK' && onCancel && (
          <button
            type="button"
            onClick={onCancel}
            className="h-10 rounded-xl px-5 text-xs font-semibold text-slate-400 transition-colors hover:bg-white/10 hover:text-white"
          >
            Cancel
          </button>
        )}
        {mode === 'UNLOCK' && (
          <p className="text-[11px] text-slate-500">Protected by 3×3 Pattern Lock</p>
        )}
      </div>
    </div>
  );
}
