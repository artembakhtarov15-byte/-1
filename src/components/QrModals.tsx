import React, { useEffect, useRef, useState } from 'react';
import jsQR from 'jsqr';
import QRCode from 'qrcode';
import { Camera, Upload, Copy, Check } from 'lucide-react';
import { Modal } from './Modal';
import type { Lang } from '../lib/i18n';

interface QrScanModalProps {
  open: boolean;
  lang: Lang;
  onClose: () => void;
  onDetected: (value: string) => void;
}

export const QrScanModal: React.FC<QrScanModalProps> = ({
  open,
  lang,
  onClose,
  onDetected,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [cameraActive, setCameraActive] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open || !cameraActive) return;
    let cancelled = false;
    let stream: MediaStream | null = null;
    let rafId = 0;

    const start = async () => {
      try {
        setError(null);
        stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: 'environment' },
        });
        if (cancelled) {
          stream.getTracks().forEach((t) => t.stop());
          return;
        }
        const video = videoRef.current;
        if (!video) return;
        video.srcObject = stream;
        await video.play();

        const scan = () => {
          if (cancelled || !videoRef.current || !canvasRef.current) return;
          const v = videoRef.current;
          const c = canvasRef.current;
          if (v.readyState === v.HAVE_ENOUGH_DATA && v.videoWidth > 0) {
            c.width = v.videoWidth;
            c.height = v.videoHeight;
            const ctx = c.getContext('2d');
            if (ctx) {
              ctx.drawImage(v, 0, 0, c.width, c.height);
              const img = ctx.getImageData(0, 0, c.width, c.height);
              const code = jsQR(img.data, img.width, img.height);
              if (code?.data) {
                stream?.getTracks().forEach((t) => t.stop());
                setCameraActive(false);
                onDetected(code.data);
                onClose();
                return;
              }
            }
          }
          rafId = requestAnimationFrame(scan);
        };
        rafId = requestAnimationFrame(scan);
      } catch {
        setError(
          lang === 'en'
            ? 'Could not access the camera. Upload a QR image instead.'
            : 'Не удалось открыть камеру. Загрузите изображение с QR-кодом.'
        );
        setCameraActive(false);
      }
    };

    void start();
    return () => {
      cancelled = true;
      if (rafId) cancelAnimationFrame(rafId);
      if (stream) stream.getTracks().forEach((t) => t.stop());
    };
  }, [open, cameraActive, lang, onClose, onDetected]);

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setError(null);
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const canvas = document.createElement('canvas');
        canvas.width = img.width;
        canvas.height = img.height;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          setError(lang === 'en' ? 'Failed to read image' : 'Не удалось прочитать изображение');
          return;
        }
        ctx.drawImage(img, 0, 0);
        const data = ctx.getImageData(0, 0, img.width, img.height);
        const code = jsQR(data.data, data.width, data.height);
        if (code?.data) {
          onDetected(code.data);
          onClose();
        } else {
          setError(
            lang === 'en' ? 'No QR code found in this image.' : 'QR-код не найден на изображении.'
          );
        }
      };
      img.onerror = () => {
        setError(lang === 'en' ? 'Failed to decode image.' : 'Не удалось распознать изображение.');
      };
      if (typeof reader.result === 'string') {
        img.src = reader.result;
      }
    };
    reader.readAsDataURL(file);
    e.target.value = '';
  };

  const handleClose = () => {
    setCameraActive(false);
    setError(null);
    onClose();
  };

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title={lang === 'en' ? 'Scan QR code' : 'Сканировать QR-код'}
      footer={
        <button
          type="button"
          onClick={handleClose}
          className="px-4 py-2 text-sm font-medium rounded-xl text-[var(--gb-text-muted)] hover:bg-[var(--gb-surface-variant)] cursor-pointer"
        >
          {lang === 'en' ? 'Cancel' : 'Отмена'}
        </button>
      }
    >
      <div className="space-y-4">
        <p className="text-sm text-[var(--gb-text-muted)]">
          {lang === 'en'
            ? 'Point your camera at a VLESS, VMess, Trojan, Shadowsocks, or Hysteria2 QR code, or upload a screenshot.'
            : 'Наведите камеру на QR-код VLESS, VMess, Trojan, Shadowsocks или Hysteria2 либо загрузите изображение.'}
        </p>

        {cameraActive ? (
          <div className="relative overflow-hidden rounded-2xl border border-[var(--gb-border)] bg-black aspect-[4/3]">
            <video ref={videoRef} className="w-full h-full object-cover" playsInline muted />
            <canvas ref={canvasRef} className="hidden" />
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <button
              type="button"
              onClick={() => setCameraActive(true)}
              className="flex flex-col items-center justify-center gap-2 rounded-2xl border border-[var(--gb-border)] bg-[var(--gb-surface-variant)] p-6 text-sm font-medium hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
            >
              <Camera className="h-6 w-6 text-[var(--gb-primary)]" />
              <span>{lang === 'en' ? 'Use camera' : 'Открыть камеру'}</span>
            </button>
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="flex flex-col items-center justify-center gap-2 rounded-2xl border border-[var(--gb-border)] bg-[var(--gb-surface-variant)] p-6 text-sm font-medium hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
            >
              <Upload className="h-6 w-6 text-[var(--gb-primary)]" />
              <span>{lang === 'en' ? 'Upload image' : 'Выбрать файл'}</span>
            </button>
          </div>
        )}

        <input
          ref={fileInputRef}
          type="file"
          accept="image/*"
          onChange={handleFileChange}
          className="hidden"
        />

        {error && (
          <p className="text-sm text-[var(--gb-error)]">{error}</p>
        )}
      </div>
    </Modal>
  );
};

interface QrDisplayModalProps {
  open: boolean;
  title: string;
  subtitle?: string;
  value: string;
  lang: Lang;
  onClose: () => void;
  onCopy?: () => void;
}

export const QrDisplayModal: React.FC<QrDisplayModalProps> = ({
  open,
  title,
  subtitle,
  value,
  lang,
  onClose,
  onCopy,
}) => {
  const [dataUrl, setDataUrl] = useState<string>('');
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (!open || !value) return;
    setError(null);
    QRCode.toDataURL(value, {
      width: 320,
      margin: 2,
      errorCorrectionLevel: 'M',
      color: { dark: '#070D09', light: '#FFFFFF' },
    })
      .then((url) => setDataUrl(url))
      .catch(() => {
        setDataUrl('');
        setError(
          lang === 'en'
            ? 'Data is too large to encode into a single QR code.'
            : 'Данные слишком велики для одного QR-кода.'
        );
      });
  }, [open, value, lang]);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
      onCopy?.();
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // ignore
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      maxWidthClass="max-w-sm"
      footer={
        <>
          <button
            type="button"
            onClick={handleCopy}
            className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium rounded-xl bg-[var(--gb-surface-variant)] border border-[var(--gb-border)] hover:border-[var(--gb-primary)] transition-colors cursor-pointer"
          >
            {copied ? <Check className="h-4 w-4 text-[var(--gb-good)]" /> : <Copy className="h-4 w-4" />}
            <span>{copied ? (lang === 'en' ? 'Copied' : 'Скопировано') : (lang === 'en' ? 'Copy' : 'Копировать')}</span>
          </button>
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 text-sm font-semibold rounded-xl bg-[var(--gb-primary)] text-[var(--gb-on-primary)] cursor-pointer"
          >
            {lang === 'en' ? 'Close' : 'Закрыть'}
          </button>
        </>
      }
    >
      <div className="flex flex-col items-center gap-4 text-center">
        {dataUrl ? (
          <div className="rounded-2xl bg-white p-3">
            <img src={dataUrl} alt={title} className="w-60 h-60 block" />
          </div>
        ) : error ? (
          <p className="text-sm text-[var(--gb-error)] py-8">{error}</p>
        ) : (
          <div className="w-60 h-60 rounded-2xl bg-[var(--gb-surface-variant)] animate-pulse" />
        )}
        {subtitle && (
          <p className="text-xs text-[var(--gb-text-muted)] max-w-xs">{subtitle}</p>
        )}
      </div>
    </Modal>
  );
};
