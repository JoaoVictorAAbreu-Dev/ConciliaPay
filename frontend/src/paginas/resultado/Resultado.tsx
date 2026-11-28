import { useCallback, useEffect, useMemo, useState } from 'react';
import { useLocation, useParams } from 'react-router-dom';
import {
  buscarConciliacao,
  ErroApi,
  urlExportacaoCsv,
  type Conciliacao,
  type Lancamento,
  type Status,
} from '../../lib/api';
import {
  BotaoLink,
  Botao,
  CATEGORIA_STATUS,
  Icone,
  Identificador,
  MeioPagamento,
  ROTULO_STATUS,
  Selo,
} from '../../componentes/basicos';
import { data, hora, moeda } from '../../lib/formatacao';
import { useIcones, type Icones } from '../../lib/icones';
import { DetalheLancamento } from './DetalheLancamento';

type Filtro = 'TODAS' | Status;

const FILTROS: { filtro: Filtro; rotulo: string; largura: number; contador: [string, string] }[] = [
  { filtro: 'TODAS', rotulo: 'Todas', largura: 88, contador: ['var(--marca-contador)', 'var(--marca-primaria)'] },
  {
    filtro: 'CONCILIADA',
    rotulo: 'Conciliadas',
    largura: 144,
    contador: ['var(--status-conciliada-fundo)', 'var(--status-conciliada)'],
  },
  {
    filtro: 'DIVERGENTE',
    rotulo: 'Divergentes',
    largura: 144,
    contador: ['var(--status-atraso-fundo)', 'var(--status-atraso)'],
  },
  { filtro: 'ORFA', rotulo: 'Órfãs', largura: 96, contador: ['var(--status-orfa-fundo)', 'var(--status-orfa)'] },
  { filtro: 'PENDENTE', rotulo: 'Pendentes', largura: 128, contador: ['var(--fundo-sutil)', 'var(--status-pendente)'] },
];

/** Fundo do filtro ativo: mesmo tom suave da categoria. */
const FUNDO_ATIVO: Record<Filtro, string> = {
  TODAS: 'var(--marca-suave)',
  CONCILIADA: 'var(--status-conciliada-fundo)',
  DIVERGENTE: 'var(--status-atraso-fundo)',
  ORFA: 'var(--status-orfa-fundo)',
  PENDENTE: 'var(--fundo-sutil)',
};

/** Nome usado no rodapé ("0 de 1 divergência"). */
const NOME_CATEGORIA: Record<Filtro, [string, string]> = {
  TODAS: ['lançamento', 'lançamentos'],
  CONCILIADA: ['conciliada', 'conciliadas'],
  DIVERGENTE: ['divergência', 'divergências'],
  ORFA: ['órfã', 'órfãs'],
  PENDENTE: ['pendência', 'pendências'],
};

const somenteDigitos = (texto: string) => texto.replace(/\D/g, '');

function corresponde(l: Lancamento, busca: string) {
  const termo = busca.trim().toLowerCase();
  if (!termo) return true;
  const textos = [l.cobranca?.id, l.transacao?.id, l.identificador].filter(Boolean).map((t) => t!.toLowerCase());
  if (textos.some((t) => t.includes(termo))) return true;
  // Linha digitável: aceita a busca com ou sem pontos e espaços.
  const digitos = somenteDigitos(termo);
  return digitos.length >= 4 && somenteDigitos(l.identificador).includes(digitos);
}

function chave(l: Lancamento) {
  return `${l.status}-${l.cobranca?.id ?? ''}-${l.transacao?.id ?? ''}`;
}

function CartaoResumo({
  icone,
  fundoIcone,
  rotulo,
  quantidade,
  valor,
  legenda,
  negativo,
  emAtraso,
}: {
  icone: string;
  fundoIcone: string;
  rotulo: string;
  quantidade: number;
  valor: string;
  legenda: string;
  negativo?: boolean;
  emAtraso?: number;
}) {
  return (
    <section className="cartao cartao-resumo" aria-label={rotulo}>
      <span className="cartao-resumo__icone" style={{ background: fundoIcone }}>
        <Icone src={icone} tamanho={18} />
      </span>
      <h2 className="cartao-resumo__rotulo">{rotulo}</h2>
      <p className="cartao-resumo__contagem numerico">{quantidade}</p>
      <p className={`cartao-resumo__valor${negativo ? ' cartao-resumo__valor--negativo' : ''}`}>
        {moeda(valor)}
      </p>
      <p className="cartao-resumo__legenda">{legenda}</p>
      {!!emAtraso && <Selo categoria="atraso">{emAtraso} em atraso</Selo>}
    </section>
  );
}

function Vazio({ texto }: { texto?: string }) {
  return <span className="linha__vazio">{texto ?? '—'}</span>;
}

function LinhaLancamento({ lancamento: l, onAbrir }: { lancamento: Lancamento; onAbrir: () => void }) {
  return (
    <button
      type="button"
      className={`linha tabela__grade${l.status === 'DIVERGENTE' ? ' linha--divergente' : ''}`}
      onClick={onAbrir}
      aria-label={`${ROTULO_STATUS[l.status]}${l.atraso ? ' com atraso' : ''}: ${
        l.cobranca ? `cobrança ${l.cobranca.id}` : 'sem cobrança'
      }, ${l.transacao ? `transação ${l.transacao.id}` : 'sem transação'}. Ver detalhes`}
    >
      <span className="linha__status">
        <Selo categoria={CATEGORIA_STATUS[l.status]}>{ROTULO_STATUS[l.status]}</Selo>
        {l.atraso && <Selo categoria="atraso">Atraso</Selo>}
      </span>
      <span className="numerico">{l.cobranca?.id ?? <Vazio />}</span>
      <span className="numerico">{l.transacao?.id ?? <Vazio />}</span>
      <MeioPagamento meio={l.meio} />
      <Identificador valor={l.identificador} />
      <span className="direita numerico">{l.cobranca ? <span className="linha__forte">{moeda(l.cobranca.valor)}</span> : <Vazio />}</span>
      <span className="direita numerico">
        {l.transacao ? <span className="linha__forte">{moeda(l.transacao.valor)}</span> : <Vazio />}
      </span>
      <span className="direita numerico">
        {l.status === 'DIVERGENTE' && l.diferenca ? (
          <span className="linha__diferenca">{moeda(l.diferenca)}</span>
        ) : (
          <Vazio />
        )}
      </span>
      <span className="direita numerico">{l.cobranca ? <span className="linha__forte">{data(l.cobranca.data)}</span> : <Vazio />}</span>
      <span className="direita numerico">
        {l.transacao ? <span className="linha__forte">{data(l.transacao.data)}</span> : <Vazio />}
      </span>
    </button>
  );
}

function EstadoVazio({
  filtro,
  busca,
  totalCategoria,
  icones,
  onLimpar,
}: {
  filtro: Filtro;
  busca: string;
  totalCategoria: number;
  icones: Icones;
  onLimpar: () => void;
}) {
  const problema = filtro === 'DIVERGENTE' || filtro === 'ORFA' || filtro === 'PENDENTE';
  const [singular, pluralizado] = NOME_CATEGORIA[filtro];
  const nenhuma = filtro === 'ORFA' || filtro === 'DIVERGENTE' || filtro === 'PENDENTE' ? 'Nenhuma' : 'Nenhum';
  const encontrada = totalCategoria === 1 ? `a ${singular} encontrada` : `as ${totalCategoria} ${pluralizado} encontradas`;

  return (
    <div className="estado-vazio">
      {problema && (
        <div className="estado-vazio__circulo">
          <Icone src={icones.vazioConfirmacao} tamanho={30} />
        </div>
      )}
      <h3>{problema ? 'Tudo certo por aqui' : 'Nenhum lançamento encontrado'}</h3>
      <p>
        {problema
          ? `${nenhuma} ${singular} ${busca.trim() ? 'para esta busca' : 'nesta conciliação'}.`
          : `Nada corresponde à busca por “${busca.trim()}”.`}
      </p>
      {problema && totalCategoria > 0 && <p>Limpe o filtro para consultar {encontrada}.</p>}
      <Botao estilo="secundario" onClick={onLimpar}>
        Ver todos os lançamentos
      </Botao>
    </div>
  );
}

/**
 * Uma tela por conciliação: ao ir de uma para outra (mesma rota, outro ID), o React recria o componente,
 * em vez de mostrar os dados, o filtro e a busca da anterior enquanto a nova carrega.
 */
export function Resultado() {
  const { id = '' } = useParams();
  return <ResultadoDaConciliacao key={id} id={id} />;
}

function ResultadoDaConciliacao({ id }: { id: string }) {
  const { state } = useLocation();
  const icones = useIcones();
  const [conciliacao, setConciliacao] = useState<Conciliacao | null>(
    (state as Conciliacao | null)?.id === id ? (state as Conciliacao) : null,
  );
  const [erro, setErro] = useState<string | null>(null);
  const [filtro, setFiltro] = useState<Filtro>('TODAS');
  const [busca, setBusca] = useState('');
  const [aberto, setAberto] = useState<Lancamento | null>(null);

  useEffect(() => {
    if (conciliacao?.id === id) return;
    let ativo = true;
    setErro(null);
    buscarConciliacao(id)
      .then((c) => ativo && setConciliacao(c))
      .catch((e) => ativo && setErro(e instanceof ErroApi ? e.message : 'Não foi possível carregar a conciliação.'));
    return () => {
      ativo = false;
    };
  }, [id, conciliacao?.id]);

  const fecharDetalhe = useCallback(() => setAberto(null), []);

  const lancamentos = conciliacao?.lancamentos ?? [];
  const contagens = useMemo(() => {
    const porStatus: Record<Filtro, number> = { TODAS: lancamentos.length, CONCILIADA: 0, DIVERGENTE: 0, ORFA: 0, PENDENTE: 0 };
    lancamentos.forEach((l) => porStatus[l.status]++);
    return porStatus;
  }, [lancamentos]);
  const visiveis = useMemo(
    () => lancamentos.filter((l) => (filtro === 'TODAS' || l.status === filtro) && corresponde(l, busca)),
    [lancamentos, filtro, busca],
  );

  if (erro) {
    return (
      <div className="falha" role="alert">
        <p>{erro}</p>
        <BotaoLink para="/historico" estilo="secundario">
          Ir para o histórico
        </BotaoLink>
      </div>
    );
  }
  if (!conciliacao) {
    return <p className="carregando">Carregando conciliação…</p>;
  }

  const { resumo, arquivos, criadaEm } = conciliacao;
  const totalCategoria = contagens[filtro];
  const [singular, pluralizado] = NOME_CATEGORIA[filtro];
  const filtrado = filtro !== 'TODAS' || busca.trim() !== '';
  const rodape = filtrado
    ? `${visiveis.length} de ${totalCategoria} ${totalCategoria === 1 ? singular : pluralizado}${
        busca.trim() ? ` · busca por ${busca.trim()}` : ''
      }`
    : `Mostrando ${visiveis.length} de ${lancamentos.length} ${lancamentos.length === 1 ? singular : pluralizado}`;

  const limpar = () => {
    setFiltro('TODAS');
    setBusca('');
  };

  return (
    <>
      <div className="cabecalho-pagina">
        <h1 className="cabecalho-pagina__titulo cabecalho-pagina__titulo--menor">Conciliação de {data(criadaEm)}</h1>
        <div className="cabecalho-pagina__acoes">
          <a className="botao botao--secundario" href={urlExportacaoCsv(conciliacao.id)} download>
            Exportar CSV
          </a>
          <BotaoLink para="/">Nova conciliação</BotaoLink>
        </div>
      </div>
      <p className="linha-arquivos">
        <span>
          {arquivos.cobrancas} + {arquivos.extrato}
        </span>
        <span aria-hidden="true">•</span>
        <span className="linha-arquivos__status">
          <Icone src={icones.processamentoConfirmacao} tamanho={15} />
          Processamento concluído
        </span>
        {Number(conciliacao.tolerancia) > 0 && (
          <>
            <span aria-hidden="true">•</span>
            <span>Tolerância de {moeda(conciliacao.tolerancia)}</span>
          </>
        )}
      </p>

      <div className="resumos">
        <CartaoResumo
          icone={icones.cardConfirmacao}
          fundoIcone="var(--status-conciliada-fundo)"
          rotulo="Conciliadas"
          quantidade={resumo.conciliadas.quantidade}
          valor={resumo.conciliadas.total}
          legenda="recebidos"
          emAtraso={resumo.conciliadas.emAtraso}
        />
        <CartaoResumo
          icone={icones.cardAlerta}
          fundoIcone="var(--status-atraso-fundo)"
          rotulo="Divergentes"
          quantidade={resumo.divergentes.quantidade}
          valor={resumo.divergentes.total}
          legenda="de diferença encontrada"
          negativo={Number(resumo.divergentes.total) < 0}
        />
        <CartaoResumo
          icone={icones.cardVinculo}
          fundoIcone="var(--status-orfa-fundo)"
          rotulo="Órfãs"
          quantidade={resumo.orfas.quantidade}
          valor={resumo.orfas.total}
          legenda="recebidos sem cobrança"
        />
        <CartaoResumo
          icone={icones.cardRelogio}
          fundoIcone="var(--fundo-sutil)"
          rotulo="Pendentes"
          quantidade={resumo.pendentes.quantidade}
          valor={resumo.pendentes.total}
          legenda="a receber"
        />
      </div>

      <section className="cartao lancamentos" aria-labelledby="titulo-lancamentos">
        <div className="lancamentos__topo">
          <div>
            <h2 id="titulo-lancamentos" className="lancamentos__titulo">
              Lançamentos
            </h2>
            <p className="lancamentos__subtitulo">
              {visiveis.length ? 'Clique em um lançamento para ver os detalhes' : 'Confira os registros por categoria'}
            </p>
          </div>
          <div className="busca">
            <Icone src={icones.busca} tamanho={18} />
            <input
              type="search"
              value={busca}
              onChange={(e) => setBusca(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Escape') {
                  setBusca('');
                  e.currentTarget.blur();
                }
              }}
              placeholder="Buscar por ID ou identificador"
              aria-label="Buscar por ID ou identificador"
            />
          </div>
        </div>

        <div className="filtros" role="group" aria-label="Filtrar por categoria">
          {FILTROS.map(({ filtro: f, rotulo, largura, contador }) => {
            const ativo = filtro === f;
            return (
              <button
                key={f}
                type="button"
                className={`filtro${f === 'TODAS' ? ' filtro--todas' : ''}`}
                style={{ minWidth: largura, background: ativo ? FUNDO_ATIVO[f] : undefined }}
                aria-pressed={ativo}
                onClick={() => setFiltro(f)}
              >
                {rotulo}
                <span className="filtro__contador numerico" style={{ background: contador[0], color: contador[1] }}>
                  {contagens[f]}
                </span>
              </button>
            );
          })}
        </div>
        <div className="filtros__divisoria" />

        <div className="tabela" role="region" aria-label="Tabela de lançamentos" tabIndex={-1}>
          <div className="tabela__grade tabela__cabecalho" aria-hidden="true">
            <span>STATUS</span>
            <span>COBRANÇA</span>
            <span>TRANSAÇÃO</span>
            <span>MEIO</span>
            <span>IDENTIFICADOR</span>
            <span className="direita numerico">
              VALOR
              <br />
              ESPERADO
            </span>
            <span className="direita numerico">
              VALOR
              <br />
              RECEBIDO
            </span>
            <span className="direita numerico">DIFERENÇA</span>
            <span className="direita numerico">VENCIMENTO</span>
            <span className="direita numerico">PAGAMENTO</span>
          </div>
          <div className="tabela__corpo">
            {visiveis.length ? (
              visiveis.map((l) => <LinhaLancamento key={chave(l)} lancamento={l} onAbrir={() => setAberto(l)} />)
            ) : (
              <EstadoVazio
                filtro={filtro}
                busca={busca}
                totalCategoria={totalCategoria}
                icones={icones}
                onLimpar={limpar}
              />
            )}
          </div>
        </div>

        <div className="lancamentos__rodape">
          <span aria-live="polite">{rodape}</span>
          <span>Valores em R$ · Horário de Brasília</span>
        </div>
      </section>

      <p className="nota-rodape resultado__rodape">
        Conciliação finalizada em {data(criadaEm)} às {hora(criadaEm)}
        {conciliacao.criadaPor ? ` por ${conciliacao.criadaPor}` : ''}
      </p>

      {aberto && <DetalheLancamento lancamento={aberto} dataConciliacao={criadaEm} onFechar={fecharDetalhe} />}
    </>
  );
}
