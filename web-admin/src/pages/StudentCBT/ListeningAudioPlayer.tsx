import React, { useRef, useState } from 'react';
import { ApiError, resolveMediaUrl } from '../../services/api';
import { formatCountdown } from '../../utils/cbt';
import { getErrorMessage } from '../../utils/formatters';

export interface ListeningAudioPlayerProps {
  audioKey?: string;
  audioUrl?: string | null;
  audioProtected?: boolean;
  durationSec?: number | null;
  maxPlays?: number | null;
  playCount: number;
  onIncrementPlay: () => Promise<string | undefined> | void;
}

export const ListeningAudioPlayer: React.FC<ListeningAudioPlayerProps> = ({
  audioKey,
  audioUrl,
  audioProtected = false,
  durationSec = 120,
  maxPlays = 2,
  playCount,
  onIncrementPlay
}) => {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const lastValidTimeRef = useRef<number>(0);
  const isRequestingPlayRef = useRef<boolean>(false);
  const [presignedSrc, setPresignedSrc] = useState<string>('');
  const [isPlaying, setIsPlaying] = useState<boolean>(false);
  const [isRequestingPlay, setIsRequestingPlay] = useState<boolean>(false);
  const [audioError, setAudioError] = useState<string | null>(null);
  const [currentTime, setCurrentTime] = useState<number>(0);
  const [duration, setDuration] = useState<number>(durationSec || 0);

  const effectiveSrc = resolveMediaUrl(presignedSrc || audioUrl || '') || '';
  const allowedPlays = maxPlays && maxPlays > 0 ? maxPlays : 2;
  const isExhausted = playCount >= allowedPlays;
  const isPlayButtonDisabled = (isExhausted && !isPlaying && currentTime === 0) || isRequestingPlay;

  const togglePlay = async () => {
    if (!audioRef.current) return;
    if (isRequestingPlayRef.current) return;
    if (isExhausted && !isPlaying && currentTime === 0) return;

    setAudioError(null);

    if (isPlaying) {
      audioRef.current.pause();
      setIsPlaying(false);
      return;
    }

    isRequestingPlayRef.current = true;
    setIsRequestingPlay(true);
    try {
      if (!effectiveSrc || currentTime === 0 || audioRef.current.ended) {
        const freshUrl = await onIncrementPlay();
        if (typeof freshUrl === 'string' && freshUrl.trim()) {
          const resolved = resolveMediaUrl(freshUrl) || freshUrl;
          setPresignedSrc(resolved);
          audioRef.current.src = resolved;
          audioRef.current.load();
        }
      }
      if (audioRef.current) {
        await audioRef.current.play();
        setIsPlaying(true);
      }
    } catch (err: unknown) {
      setIsPlaying(false);
      if (err instanceof ApiError && err.status === 409) {
        setAudioError(getErrorMessage(err, 'Đã hết lượt nghe cho phép.'));
      } else {
        setAudioError(getErrorMessage(err, 'Không thể phát tệp audio. Vui lòng thử lại.'));
      }
    } finally {
      isRequestingPlayRef.current = false;
      setIsRequestingPlay(false);
    }
  };

  const handleTimeUpdate = () => {
    if (!audioRef.current) return;
    const curr = audioRef.current.currentTime;
    if (Math.abs(curr - lastValidTimeRef.current) > 1.5) {
      audioRef.current.currentTime = lastValidTimeRef.current;
    } else {
      lastValidTimeRef.current = curr;
      setCurrentTime(curr);
    }
  };

  const handleSeeking = () => {
    if (!audioRef.current) return;
    if (Math.abs(audioRef.current.currentTime - lastValidTimeRef.current) > 1.5) {
      audioRef.current.currentTime = lastValidTimeRef.current;
    }
  };

  const handleEnded = () => {
    setIsPlaying(false);
    setCurrentTime(0);
    lastValidTimeRef.current = 0;
    if (audioRef.current) {
      audioRef.current.currentTime = 0;
    }
  };

  const handleLoadedMetadata = () => {
    if (audioRef.current?.duration) {
      setDuration(audioRef.current.duration);
    }
  };

  const progressPercent = duration > 0 ? Math.min(100, (currentTime / duration) * 100) : 0;

  return (
    <div className="p-4 rounded-xl border border-primary/30 bg-primary/5 space-y-3">
      <audio
        ref={audioRef}
        key={audioKey || effectiveSrc}
        src={effectiveSrc || undefined}
        onTimeUpdate={handleTimeUpdate}
        onSeeking={handleSeeking}
        onEnded={handleEnded}
        onLoadedMetadata={handleLoadedMetadata}
        onError={() => {
          setIsPlaying(false);
          setAudioError(
            'Không thể phát tệp audio (liên kết có thể đã hết hạn, vui lòng thử lại hoặc tải lại trang).'
          );
        }}
        preload={audioProtected ? 'none' : 'metadata'}
      />

      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
        <div className="flex items-center gap-2 flex-wrap">
          <span className="material-symbols-outlined text-primary text-[20px]">headphones</span>
          <span className="text-xs font-bold text-on-surface">
            Bài nghe Tiếng Anh (Listening Audio)
          </span>
          <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-surface border border-outline-variant/40 text-outline">
            Khóa tua nhanh (Seek-lock)
          </span>
        </div>

        <div className="flex items-center gap-1.5 self-start sm:self-auto">
          <span
            className={`text-xs font-bold px-2.5 py-0.5 rounded-full ${
              isExhausted ? 'bg-rose-100 text-rose-800' : 'bg-primary-container text-on-primary'
            }`}
          >
            Đã phát: {playCount}/{allowedPlays} lượt
          </span>
        </div>
      </div>

      <div className="space-y-1">
        <div
          className="w-full h-2 rounded-full bg-surface-container-high overflow-hidden relative cursor-not-allowed select-none"
          title="Thanh tiến trình bị khóa tua"
        >
          <div
            className="h-full bg-primary rounded-full transition-all duration-150"
            style={{ width: `${progressPercent}%` }}
          />
        </div>
        <div className="flex justify-between text-[11px] font-mono text-outline">
          <span>{formatCountdown(currentTime)}</span>
          <span>{formatCountdown(duration)}</span>
        </div>
      </div>

      <div className="flex items-center justify-between gap-3 pt-1 flex-wrap">
        <button
          type="button"
          onClick={() => void togglePlay()}
          disabled={isPlayButtonDisabled}
          className={`px-4 py-2 rounded-xl text-xs font-bold transition-all flex items-center gap-2 shadow-sm ${
            isPlayButtonDisabled
              ? 'bg-surface-container-high text-outline cursor-not-allowed opacity-60'
              : isPlaying
                ? 'bg-amber-600 hover:bg-amber-700 text-white'
                : 'bg-primary hover:bg-primary/90 text-on-primary'
          }`}
        >
          <span className="material-symbols-outlined text-[18px]">
            {isExhausted && !isPlaying && currentTime === 0
              ? 'volume_off'
              : isPlaying
                ? 'pause'
                : 'play_arrow'}
          </span>
          <span>
            {isRequestingPlay
              ? 'Đang tải audio...'
              : isExhausted && !isPlaying && currentTime === 0
                ? 'Đã hết lượt nghe cho phép'
                : isPlaying
                  ? 'Tạm dừng bài nghe'
                  : currentTime > 0
                    ? 'Tiếp tục nghe'
                    : playCount > 0
                      ? 'Nghe lại bài'
                      : 'Bắt đầu nghe'}
          </span>
        </button>

        {isExhausted && !isPlaying && currentTime === 0 ? (
          <span className="text-xs text-rose-700 font-semibold flex items-center gap-1">
            <span className="material-symbols-outlined text-[16px]">lock</span>
            Đã hết lượt nghe cho phép
          </span>
        ) : (
          <span className="text-[11px] text-outline hidden sm:inline">
            Thí sinh không thể kéo tua âm thanh theo quy chuẩn CBT
          </span>
        )}
      </div>

      {audioError && (
        <div className="text-xs text-rose-700 bg-rose-50 border border-rose-200 rounded-lg px-3 py-2 font-medium">
          {audioError}
        </div>
      )}
    </div>
  );
};
