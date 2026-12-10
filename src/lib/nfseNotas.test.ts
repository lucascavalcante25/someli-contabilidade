import { beforeEach, describe, expect, it, vi } from 'vitest';

const { apiFetchMock } = vi.hoisted(() => ({ apiFetchMock: vi.fn() }));
vi.mock('@/lib/http', () => ({ apiFetch: apiFetchMock }));

import { ErroNfse } from './nfseAdn';
import {
  anosDasCompetencias,
  carregarXmlNota,
  contarPorPapel,
  formatarDocumento,
  lerNfse,
  type NfseNota,
} from './nfseNotas';

// Layout nacional (versão 1.02), dados fictícios.
const XML = `<?xml version="1.0" encoding="utf-8"?><NFSe versao="1.02" xmlns="http://www.sped.fazenda.gov.br/nfse">
<infNFSe Id="NFS23044002211222333000181000000000006926127000084">
<xLocEmi>Fortaleza</xLocEmi><nNFSe>69</nNFSe><xTribNac>Odontologia.</xTribNac><cStat>100</cStat>
<dhProc>2026-12-09T13:45:04-03:00</dhProc>
<emit><CNPJ>11222333000181</CNPJ><xNome>CLINICA EXEMPLO LTDA</xNome></emit>
<valores><vBC>2864.01</vBC><pAliqAplic>2.69</pAliqAplic><vISSQN>77.04</vISSQN><vTotalRet>77.04</vTotalRet><vLiq>2786.97</vLiq></valores>
<DPS versao="1.02"><infDPS Id="DPS1"><dhEmi>2026-12-09T13:45:03-03:00</dhEmi><dCompet>2026-12-09</dCompet>
<prest><CNPJ>11222333000181</CNPJ></prest>
<toma><CNPJ>99888777000166</CNPJ><xNome>HOSPITAL EXEMPLO LTDA</xNome></toma>
<serv><cServ><cTribNac>041201</cTribNac><xDescServ>Atendimento odontológico</xDescServ></cServ></serv>
<valores><vServPrest><vServ>2864.01</vServ></vServPrest><trib><tribMun><tpRetISSQN>2</tpRetISSQN></tribMun></trib></valores>
</infDPS></DPS></infNFSe></NFSe>`;

describe('lerNfse', () => {
  it('extrai os campos da NFS-e nacional', () => {
    const n = lerNfse(XML);
    expect(n).not.toBeNull();
    expect(n).toMatchObject({
      numero: '69',
      chave: '23044002211222333000181000000000006926127000084',
      emissao: '2026-12-09T13:45:03-03:00',
      competencia: '2026-12-09',
      municipio: 'Fortaleza',
      prestador: { documento: '11222333000181', nome: 'CLINICA EXEMPLO LTDA' },
      tomador: { documento: '99888777000166', nome: 'HOSPITAL EXEMPLO LTDA' },
      servico: 'Odontologia.',
      codigoServico: '041201',
      descricao: 'Atendimento odontológico',
      valorServico: 2864.01,
      baseCalculo: 2864.01,
      aliquota: 2.69,
      iss: 77.04,
      issRetido: true,
      retencoes: 77.04,
      valorLiquido: 2786.97,
    });
  });

  it('XML que não é NFS-e devolve null', () => {
    expect(lerNfse('<html><body>x</body></html>')).toBeNull();
    expect(lerNfse('não é xml')).toBeNull();
  });
});

describe('formatarDocumento', () => {
  it('CNPJ e CPF com máscara; vazio vira traço', () => {
    expect(formatarDocumento('11222333000181')).toBe('11.222.333/0001-81');
    expect(formatarDocumento('12345678901')).toBe('123.456.789-01');
    expect(formatarDocumento(null)).toBe('—');
  });
});

describe('anosDasCompetencias', () => {
  it('anos distintos, mais recente primeiro, sempre com o ano atual', () => {
    const anos = anosDasCompetencias(
      [{ competencia: '2025-12' }, { competencia: '2026-01' }, { competencia: '2026-11' }],
      2027,
    );
    expect(anos).toEqual([2027, 2026, 2025]);
  });
});

describe('contarPorPapel', () => {
  it('conta cada papel', () => {
    const nota = (papel: NfseNota['papel']) => ({ papel }) as NfseNota;
    expect(contarPorPapel([nota('PRESTADA'), nota('PRESTADA'), nota('TOMADA'), nota('CANCELADA')])).toEqual({
      TODAS: 4,
      PRESTADA: 2,
      TOMADA: 1,
      CANCELADA: 1,
      OUTRA: 0,
    });
  });
});

describe('carregarXmlNota', () => {
  beforeEach(() => {
    apiFetchMock.mockReset();
  });

  it('busca o XML para visualizar, sem registrar download', async () => {
    apiFetchMock.mockResolvedValue(new Response('<NFSe/>', { status: 200 }));
    expect(await carregarXmlNota('7', 3)).toBe('<NFSe/>');
    expect(apiFetchMock.mock.calls[0][0]).toMatch(/\/clientes\/7\/nfse\/notas\/3\/xml$/);
  });

  it('falha de rede vira erro de rede', async () => {
    apiFetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
    await expect(carregarXmlNota('7', 3)).rejects.toMatchObject({ tipo: 'rede' });
  });

  it('erro do servidor traz a mensagem', async () => {
    apiFetchMock.mockResolvedValue(
      new Response(JSON.stringify({ message: 'O XML desta nota não está guardado' }), { status: 404 }),
    );
    await expect(carregarXmlNota('7', 3)).rejects.toEqual(new ErroNfse('O XML desta nota não está guardado', 'servidor'));
  });
});
