import { useEffect, useRef, useState } from 'react';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Slider } from '@/components/ui/slider';
import { calcularRecorte, limitarDeslocamento } from '@/lib/recorteFoto';

const MOLDURA = 240;
const SAIDA = 512;

interface Props {
  arquivo: File | null;
  onCancelar: () => void;
  onConfirmar: (foto: Blob) => void;
}

/** Recorte quadrado antes de enviar a foto de perfil: arrastar para posicionar e aproximar com o controle. */
export default function FotoRecorteDialog({ arquivo, onCancelar, onConfirmar }: Props) {
  const [url, setUrl] = useState<string | null>(null);
  const [img, setImg] = useState<HTMLImageElement | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [zoom, setZoom] = useState(1);
  const [desloc, setDesloc] = useState({ dx: 0, dy: 0 });
  const arraste = useRef<{ x: number; y: number; dx: number; dy: number } | null>(null);

  useEffect(() => {
    setImg(null);
    setErro(null);
    setZoom(1);
    setDesloc({ dx: 0, dy: 0 });
    if (!arquivo) return;
    const u = URL.createObjectURL(arquivo);
    setUrl(u);
    const i = new Image();
    i.onload = () => setImg(i);
    i.onerror = () => setErro('Não foi possível abrir esta imagem. Use JPG ou PNG.');
    i.src = u;
    return () => URL.revokeObjectURL(u);
  }, [arquivo]);

  const w = img?.naturalWidth ?? 1;
  const h = img?.naturalHeight ?? 1;
  const escala = (MOLDURA / Math.min(w, h)) * zoom;
  const { dx, dy } = limitarDeslocamento(w, h, MOLDURA, zoom, desloc.dx, desloc.dy);

  const confirmar = () => {
    if (!img) return;
    const r = calcularRecorte(w, h, MOLDURA, zoom, dx, dy);
    const canvas = document.createElement('canvas');
    const lado = Math.min(SAIDA, r.lado);
    canvas.width = lado;
    canvas.height = lado;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, lado, lado);
    ctx.drawImage(img, r.sx, r.sy, r.lado, r.lado, 0, 0, lado, lado);
    canvas.toBlob((b) => b && onConfirmar(b), 'image/jpeg', 0.9);
  };

  return (
    <Dialog open={!!arquivo} onOpenChange={(aberto) => !aberto && onCancelar()}>
      <DialogContent className="max-w-[min(24rem,calc(100vw-2rem))]">
        <DialogHeader>
          <DialogTitle>Ajustar foto</DialogTitle>
          <DialogDescription>Arraste para posicionar e use o controle para aproximar.</DialogDescription>
        </DialogHeader>
        {erro ? (
          <p className="text-sm text-destructive">{erro}</p>
        ) : (
          <div className="flex flex-col items-center gap-4">
            <div
              className="relative touch-none select-none overflow-hidden rounded-full bg-muted ring-2 ring-primary"
              style={{ width: MOLDURA, height: MOLDURA, cursor: 'grab' }}
              onPointerDown={(e) => {
                (e.target as HTMLElement).setPointerCapture(e.pointerId);
                arraste.current = { x: e.clientX, y: e.clientY, dx, dy };
              }}
              onPointerMove={(e) => {
                const a = arraste.current;
                if (a) setDesloc({ dx: a.dx + e.clientX - a.x, dy: a.dy + e.clientY - a.y });
              }}
              onPointerUp={() => (arraste.current = null)}
            >
              {img && url && (
                <img
                  src={url}
                  alt="Pré-visualização da foto"
                  draggable={false}
                  className="pointer-events-none absolute left-1/2 top-1/2 max-w-none"
                  style={{
                    width: w * escala,
                    height: h * escala,
                    transform: `translate(calc(-50% + ${dx}px), calc(-50% + ${dy}px))`,
                  }}
                />
              )}
            </div>
            <Slider
              value={[zoom]}
              min={1}
              max={3}
              step={0.05}
              onValueChange={([z]) => setZoom(z)}
              aria-label="Aproximar"
              className="w-full"
            />
          </div>
        )}
        <DialogFooter className="gap-2 sm:gap-0">
          <Button variant="outline" onClick={onCancelar}>Cancelar</Button>
          <Button onClick={confirmar} disabled={!img}>Usar esta foto</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
