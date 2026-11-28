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

export type Papel = 'ADMIN' | 'OPERADOR';

export interface Usuario {
  id: string;
  email: string;
  nome: string;
  papel: Papel;
  ativo: boolean;
}

export interface Configuracoes {
  /** Tolerância padrão em reais, como texto ("0.05"). */
  toleranciaPadrao: string;
}

export interface Conciliacao {
  id: string;
  criadaEm: string;
  dataReferencia: string;
  tolerancia: string;
  criadaPor: string | null;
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
  criadaPor: string | null;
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

/** Disparado quando a sessão acaba (401); o {@link ProvedorSessao} leva para a tela de login. */
export const EVENTO_SESSAO_ENCERRADA = 'conciliapay:sessao-encerrada';

async function requisitar<T>(caminho: string, init?: RequestInit, avisarSessaoEncerrada = true): Promise<T> {
  let resposta: Response;
  try {
    resposta = await fetch(caminho, { credentials: 'same-origin', ...init });
  } catch {
    throw new ErroApi(0, { mensagem: 'Não foi possível falar com o servidor. Ele está rodando?' });
  }
  const corpo = resposta.status === 204 ? null : await resposta.json().catch(() => null);
  if (!resposta.ok) {
    if (resposta.status === 401 && avisarSessaoEncerrada) {
      window.dispatchEvent(new Event(EVENTO_SESSAO_ENCERRADA));
    }
    throw new ErroApi(resposta.status, corpo?.erro ?? { mensagem: `Erro ${resposta.status} no servidor.` });
  }
  return corpo as T;
}

function formulario(metodo: string, campos: Record<string, string>): RequestInit {
  return {
    method: metodo,
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(campos),
  };
}

// ---------------------------------------------------------------- sessão e usuários

export function entrar(email: string, senha: string) {
  return requisitar<{ usuario: Usuario }>('/api/sessao', formulario('POST', { email, senha }), false);
}

export function sessaoAtual() {
  return requisitar<{ usuario: Usuario }>('/api/sessao', undefined, false);
}

export function sair() {
  return requisitar<null>('/api/sessao', { method: 'DELETE' }, false);
}

export function trocarSenha(senhaAtual: string, novaSenha: string) {
  return requisitar<null>('/api/sessao/senha', formulario('POST', { senhaAtual, novaSenha }));
}

export function listarUsuarios() {
  return requisitar<{ usuarios: Usuario[] }>('/api/usuarios');
}

export function criarUsuario(dados: { email: string; nome: string; papel: Papel; senha: string }) {
  return requisitar<{ usuario: Usuario }>('/api/usuarios', formulario('POST', dados));
}

export function alterarUsuario(id: string, mudancas: Partial<{ nome: string; papel: Papel; ativo: string; senha: string }>) {
  return requisitar<{ usuario: Usuario }>(
    `/api/usuarios/${encodeURIComponent(id)}`,
    formulario('PATCH', mudancas as Record<string, string>),
  );
}

// ---------------------------------------------------------------- configurações

export function buscarConfiguracoes() {
  return requisitar<Configuracoes>('/api/configuracoes');
}

export function salvarConfiguracoes(configuracoes: Configuracoes) {
  return requisitar<Configuracoes>('/api/configuracoes', formulario('PUT', { ...configuracoes }));
}

// ---------------------------------------------------------------- conciliações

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
  tolerancia?: string;
  dataReferencia?: string;
}) {
  const campos = Object.fromEntries(Object.entries(dados).filter(([, v]) => v !== undefined && v !== ''));
  return requisitar<Conciliacao>('/api/conciliacoes', formulario('POST', campos as Record<string, string>));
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
