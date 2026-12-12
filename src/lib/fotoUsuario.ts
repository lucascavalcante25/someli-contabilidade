import { API_BASE_URL } from '@/lib/api';
import { apiFetch } from '@/lib/http';

/**
 * Foto de usuário buscada com o token (o endpoint é autenticado) e guardada em memória:
 * a mesma pessoa aparece em várias listas sem baixar a foto de novo.
 */
const cache = new Map<number, Promise<string | null>>();
const ouvintes = new Set<(usuarioId: number) => void>();

export function fotoDoUsuario(usuarioId: number): Promise<string | null> {
  let p = cache.get(usuarioId);
  if (!p) {
    p = apiFetch(`${API_BASE_URL}/usuarios/${usuarioId}/foto`, {}, { manterNo403: true })
      .then((res) => (res.ok ? res.blob() : null))
      .then((blob) => (blob && blob.size > 0 ? URL.createObjectURL(blob) : null))
      .catch(() => {
        cache.delete(usuarioId);
        return null;
      });
    cache.set(usuarioId, p);
  }
  return p;
}

/** Depois de trocar a foto: todas as telas buscam de novo. */
export function invalidarFoto(usuarioId: number) {
  const antiga = cache.get(usuarioId);
  cache.delete(usuarioId);
  void antiga?.then((url) => url && URL.revokeObjectURL(url));
  ouvintes.forEach((f) => f(usuarioId));
}

export function aoMudarFoto(f: (usuarioId: number) => void): () => void {
  ouvintes.add(f);
  return () => ouvintes.delete(f);
}
