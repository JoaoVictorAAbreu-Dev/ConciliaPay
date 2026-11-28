import { useTema } from '../contextos/tema';

// Ícones exportados do Figma. O tema escuro só tem variantes para o que aparece na tela
// "07 · Resultado escuro"; os demais usam a versão clara.
import adicionar from '../assets/claro/adicionar.svg';
import adicionarAtivo from '../assets/claro/adicionar-ativo.svg';
import arquivo from '../assets/claro/arquivo.svg';
import arquivoErro from '../assets/claro/arquivo-erro.svg';
import busca from '../assets/claro/busca.svg';
import cardAlerta from '../assets/claro/card-alerta.svg';
import cardConfirmacao from '../assets/claro/card-confirmacao.svg';
import cardRelogio from '../assets/claro/card-relogio.svg';
import cardVinculo from '../assets/claro/card-vinculo.svg';
import configuracoes from '../assets/claro/configuracoes.svg';
import detalheAlerta from '../assets/claro/detalhe-alerta.svg';
import envioAlerta from '../assets/claro/envio-alerta.svg';
import envioConfirmacao from '../assets/claro/envio-confirmacao.svg';
import envioEnviar from '../assets/claro/envio-enviar.svg';
import expandir from '../assets/claro/expandir.svg';
import historico from '../assets/claro/historico.svg';
import historicoAtivo from '../assets/claro/historico-ativo.svg';
import linhaCalendario from '../assets/claro/linha-calendario.svg';
import pix from '../assets/claro/pix.png';
import processamentoConfirmacao from '../assets/claro/processamento-confirmacao.svg';
import registroArquivo from '../assets/claro/registro-arquivo.svg';
import resumoCalendario from '../assets/claro/resumo-calendario.svg';
import seta from '../assets/claro/seta.svg';
import simbolo from '../assets/claro/simbolo.svg';
import temaEscuro from '../assets/claro/tema-escuro.svg';
import vazioConfirmacao from '../assets/claro/vazio-confirmacao.svg';

import escAdicionarAtivo from '../assets/escuro/adicionar-ativo.svg';
import escBusca from '../assets/escuro/busca.svg';
import escCardAlerta from '../assets/escuro/card-alerta.svg';
import escCardConfirmacao from '../assets/escuro/card-confirmacao.svg';
import escCardRelogio from '../assets/escuro/card-relogio.svg';
import escCardVinculo from '../assets/escuro/card-vinculo.svg';
import escConfiguracoes from '../assets/escuro/configuracoes.svg';
import escExpandir from '../assets/escuro/expandir.svg';
import escHistorico from '../assets/escuro/historico.svg';
import escPix from '../assets/escuro/pix.png';
import escProcessamentoConfirmacao from '../assets/escuro/processamento-confirmacao.svg';
import escSeta from '../assets/escuro/seta.svg';
import escSimbolo from '../assets/escuro/simbolo.svg';
import escTemaClaro from '../assets/escuro/tema-claro.svg';

const claro = {
  adicionar,
  adicionarAtivo,
  arquivo,
  arquivoErro,
  busca,
  cardAlerta,
  cardConfirmacao,
  cardRelogio,
  cardVinculo,
  configuracoes,
  detalheAlerta,
  envioAlerta,
  envioConfirmacao,
  envioEnviar,
  expandir,
  historico,
  historicoAtivo,
  linhaCalendario,
  pix,
  processamentoConfirmacao,
  registroArquivo,
  resumoCalendario,
  seta,
  simbolo,
  alternarTema: temaEscuro,
  vazioConfirmacao,
};

export type Icones = typeof claro;

const escuro: Icones = {
  ...claro,
  adicionarAtivo: escAdicionarAtivo,
  busca: escBusca,
  cardAlerta: escCardAlerta,
  cardConfirmacao: escCardConfirmacao,
  cardRelogio: escCardRelogio,
  cardVinculo: escCardVinculo,
  configuracoes: escConfiguracoes,
  expandir: escExpandir,
  historico: escHistorico,
  pix: escPix,
  processamentoConfirmacao: escProcessamentoConfirmacao,
  seta: escSeta,
  simbolo: escSimbolo,
  alternarTema: escTemaClaro,
};

export function useIcones(): Icones {
  return useTema().tema === 'escuro' ? escuro : claro;
}
