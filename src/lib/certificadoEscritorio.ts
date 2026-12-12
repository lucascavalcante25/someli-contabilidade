import { API_BASE_URL } from '@/lib/api';
import { requisicao, type CertificadoEscritorioInfo } from '@/lib/nfseAdn';

/** Certificado do escritório para buscar NFS-e dos clientes que deram procuração eletrônica. */
export interface CertificadoEscritorioStatus {
  /** Servidor com CERTIFICADO_CHAVE_MESTRA configurada. */
  habilitado: boolean;
  certificado: CertificadoEscritorioInfo | null;
  clientesPorProcuracao: number;
}

const url = () => `${API_BASE_URL}/configuracoes/certificado-escritorio`;

export function carregarCertificadoEscritorio() {
  return requisicao<CertificadoEscritorioStatus>(url());
}

export function enviarCertificadoEscritorio(arquivo: File, senha: string) {
  const form = new FormData();
  form.append('arquivo', arquivo);
  form.append('senha', senha);
  return requisicao<CertificadoEscritorioStatus>(url(), { method: 'POST', body: form });
}

export function removerCertificadoEscritorio() {
  return requisicao<CertificadoEscritorioStatus>(url(), { method: 'DELETE' });
}
