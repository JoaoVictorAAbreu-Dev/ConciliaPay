/** Cliente da API do ServidorWeb (br.com.conciliador.web). Valores monetários chegam como texto ("150.00"). */

export type Meio = 'PIX' | 'BOLETO';
export type Status = 'CONCILIADA' | 'DIVERGENTE' | 'ORFA' | 'PENDENTE';
export type TipoArquivo = 'cobrancas' | 'extrato';

export interface RegistroLado {
  id: string;
  valor: string;
  data: string;
}

export interface Lancamento {
  status: Status;
  meio: Meio;
  identificador: string;
  cobranca?: RegistroLado;
  transacao?: RegistroLado;
  diferenca?: string;
  diasAtraso?: number;
  atraso?: boolean;
  dentroDaTolerancia?: boolean;
  tipoDivergencia?: 'PAGO_A_MENOR' | 'PAGO_A_MAIOR';
  motivoOrfa?: string;
  motivoOrfaDescricao?: string;
  diasVencida?: number;
  diasParaVencer?: number;
}

interface Totais {
  quantidade: number;
  total: string;
}

export interface Conciliacao {
  id: string;
  criadaEm: string;
  dataReferencia: string;
  arquivos: { cobrancas: string; extrato: string };
  resumo: {
    conciliadas: Totais & { emAtraso: number };
    divergentes: Totais;
    orfas: Totais;
    pendentes: Totais & { vencidas: number };
  };
  lancamentos: Lancamento[];
  alertas: { tipo: string; registro: string; mensagem: string }[];
}

export interface ConciliacaoResumida {
  id: string;
  criadaEm: string;
  arquivos: { cobrancas: string; extrato: string };
  contagens: { conciliadas: number; divergentes: number; orfas: number; pendentes: number };
}

export interface ErroArquivo {
  arquivo?: string;
  linha?: number;
  detalhe?: string;
  mensagem: string;
}

/** Erro da API; {@link erro} traz a linha do arquivo quando o problema é no CSV. */
export class ErroApi extends Error {
  constructor(
    readonly status: number,
    readonly erro: ErroArquivo,
  ) {
    super(erro.mensagem);
  }
}

async function requisitar<T>(caminho: string, init?: RequestInit): Promise<T> {
  let resposta: Response;
  try {
    resposta = await fetch(caminho, init);
  } catch {
    throw new ErroApi(0, { mensagem: 'Não foi possível falar com o servidor. Ele está rodando?' });
  }
  const corpo = await resposta.json().catch(() => null);
  if (!resposta.ok) {
    throw new ErroApi(resposta.status, corpo?.erro ?? { mensagem: `Erro ${resposta.status} no servidor.` });
  }
  return corpo as T;
}

export function validarArquivo(tipo: TipoArquivo, nome: string, conteudo: string) {
  const consulta = new URLSearchParams({ tipo, nome });
  return requisitar<{ arquivo: string; registros: number }>(`/api/arquivos/validar?${consulta}`, {
    method: 'POST',
    headers: { 'Content-Type': 'text/csv; charset=utf-8' },
    body: conteudo,
  });
}

export function criarConciliacao(dados: {
  cobrancas: string;
  extrato: string;
  nomeCobrancas: string;
  nomeExtrato: string;
}) {
  return requisitar<Conciliacao>('/api/conciliacoes', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(dados),
  });
}

export function buscarConciliacao(id: string) {
  return requisitar<Conciliacao>(`/api/conciliacoes/${encodeURIComponent(id)}`);
}

export function listarConciliacoes() {
  return requisitar<{ conciliacoes: ConciliacaoResumida[] }>('/api/conciliacoes');
}

export function urlExportacaoCsv(id: string) {
  return `/api/conciliacoes/${encodeURIComponent(id)}/csv`;
}
