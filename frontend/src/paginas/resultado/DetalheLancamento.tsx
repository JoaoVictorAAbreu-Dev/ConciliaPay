import { useEffect, useRef, useState } from 'react';
import type { Lancamento, RegistroLado } from '../../lib/api';
import { Botao, CATEGORIA_STATUS, Icone, ROTULO_STATUS, Selo } from '../../componentes/basicos';
import { data, moeda, plural } from '../../lib/formatacao';
import { useIcones, type Icones } from '../../lib/icones';

interface Textos {
  titulo: string;
  aviso: string;
  legenda: string;
  nota: string;
  icone: keyof Icones;
}

function dias(n: number) {
  return plural(n, 'dia', 'dias');
}

function textos(l: Lancamento): Textos {
  const atraso = l.atraso && l.diasAtraso ? `Pago com ${dias(l.diasAtraso)} de atraso.` : '';
  switch (l.status) {
    case 'DIVERGENTE': {
      const diferenca = Number(l.diferenca);
      return {
        titulo: 'Diferença de valor',
        aviso: `Recebido ${moeda(Math.abs(diferenca))} a ${diferenca < 0 ? 'menos' : 'mais'} que o esperado`,
        legenda: 'Confira o pagamento antes de dar baixa.',
        nota: ['O identificador é o mesmo nos dois arquivos.', 'A divergência está apenas no valor recebido.', atraso]
          .filter(Boolean)
          .join('\n'),
        icone: 'detalheAlerta',
      };
    }
    case 'CONCILIADA':
      return {
        titulo: 'Pagamento conciliado',
        aviso: l.atraso
          ? `Recebido com ${dias(l.diasAtraso ?? 0)} de atraso`
          : l.dentroDaTolerancia
            ? `Recebido dentro da tolerância (${moeda(l.diferenca ?? 0)})`
            : 'Recebido o valor esperado',
        legenda: l.atraso ? 'Verifique se cabem juros ou multa.' : 'Nenhuma ação necessária.',
        nota: 'O identificador é o mesmo nos dois arquivos.',
        icone: 'cardConfirmacao',
      };
    case 'ORFA':
      return {
        titulo: 'Recebimento sem cobrança',
        aviso: `Recebido ${moeda(l.transacao?.valor ?? 0)} sem cobrança correspondente`,
        legenda: `Motivo: ${l.motivoOrfaDescricao ?? 'sem cobrança correspondente'}.`,
        nota:
          l.motivoOrfa === 'PAGAMENTO_DUPLICADO'
            ? 'A cobrança com este identificador já foi quitada por outra transação.\nPode ser um pagamento em duplicidade.'
            : l.motivoOrfa === 'MEIO_DIVERGENTE'
              ? 'Existe cobrança com este identificador, mas em outro meio de pagamento.'
              : 'Nenhuma cobrança do arquivo tem este identificador.',
        icone: 'cardVinculo',
      };
    case 'PENDENTE': {
      const vencida = l.diasVencida ?? 0;
      const faltam = l.diasParaVencer ?? 0;
      return {
        titulo: 'Cobrança pendente',
        aviso: vencida > 0 ? `Vencida há ${dias(vencida)}` : faltam === 0 ? 'Vence hoje' : `Vence em ${dias(faltam)}`,
        legenda: 'Nenhum pagamento com este identificador no extrato.',
        nota: 'Quando o pagamento entrar no extrato, rode uma nova conciliação.',
        icone: 'cardRelogio',
      };
    }
  }
}

function CartaoRegistro({
  tipo,
  registro,
  lancamento,
}: {
  tipo: 'cobranca' | 'transacao';
  registro?: RegistroLado;
  lancamento: Lancamento;
}) {
  const icones = useIcones();
  const titulo = tipo === 'cobranca' ? 'Cobrança' : 'Transação';
  return (
    <div className={`cartao registro${registro ? '' : ' registro--ausente'}`}>
      <div className="registro__cabecalho">
        <Icone src={icones.registroArquivo} tamanho={18} />
        {titulo} {registro?.id ?? ''}
      </div>
      {registro ? (
        <dl>
          <dt>Valor</dt>
          <dd>
            <span
              className={`registro__valor numerico${lancamento.status === 'DIVERGENTE' ? ' registro__valor--destaque' : ''}`}
            >
              {moeda(registro.valor)}
            </span>
          </dd>
          <dt>Meio de pagamento</dt>
          <dd>{lancamento.meio === 'PIX' ? 'Pix' : 'Boleto'}</dd>
          <dt>{tipo === 'cobranca' ? 'Vencimento' : 'Pagamento'}</dt>
          <dd className="numerico">{data(registro.data)}</dd>
        </dl>
      ) : (
        <p className="registro__ausente">
          {tipo === 'cobranca' ? 'Nenhuma cobrança com este identificador.' : 'Nenhuma transação no extrato.'}
        </p>
      )}
    </div>
  );
}

export function DetalheLancamento({
  lancamento,
  dataConciliacao,
  onFechar,
}: {
  lancamento: Lancamento;
  dataConciliacao: string;
  onFechar: () => void;
}) {
  const icones = useIcones();
  const fechar = useRef<HTMLButtonElement>(null);
  const painel = useRef<HTMLDivElement>(null);
  const [copiado, setCopiado] = useState(false);
  const t = textos(lancamento);

  useEffect(() => {
    const anterior = document.activeElement as HTMLElement | null;
    fechar.current?.focus();
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const teclado = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onFechar();
      } else if (e.key === 'Tab' && painel.current) {
        // Mantém o foco dentro do painel enquanto ele estiver aberto.
        const focaveis = painel.current.querySelectorAll<HTMLElement>('button, [href], [tabindex="0"]');
        const primeiro = focaveis[0];
        const ultimo = focaveis[focaveis.length - 1];
        if (e.shiftKey && document.activeElement === primeiro) {
          e.preventDefault();
          ultimo.focus();
        } else if (!e.shiftKey && document.activeElement === ultimo) {
          e.preventDefault();
          primeiro.focus();
        }
      }
    };
    document.addEventListener('keydown', teclado);
    return () => {
      document.removeEventListener('keydown', teclado);
      document.body.style.overflow = overflow;
      anterior?.focus();
    };
  }, [onFechar]);

  const copiar = async () => {
    try {
      await navigator.clipboard.writeText(lancamento.identificador);
      setCopiado(true);
      setTimeout(() => setCopiado(false), 2000);
    } catch {
      // sem permissão de área de transferência: o texto continua visível para copiar à mão
    }
  };

  const classeAviso = lancamento.status === 'DIVERGENTE' ? '' : ` aviso-detalhe--${CATEGORIA_STATUS[lancamento.status]}`;

  return (
    <>
      <div className="sobreposicao" onClick={onFechar} aria-hidden="true" />
      <div ref={painel} className="painel" role="dialog" aria-modal="true" aria-labelledby="titulo-detalhe">
        <div className="painel__rolagem">
          <div className="painel__topo">
            <p className="painel__rotulo">DETALHE DO LANÇAMENTO</p>
            <Botao
              ref={fechar}
              estilo="terciario"
              icone
              className="painel__fechar"
              onClick={onFechar}
              aria-label="Fechar detalhe"
            >
              ×
            </Botao>
            <h2 id="titulo-detalhe" className="painel__titulo">
              {t.titulo}
            </h2>
            <div className="painel__status">
              <Selo categoria={CATEGORIA_STATUS[lancamento.status]}>{ROTULO_STATUS[lancamento.status]}</Selo>
              {lancamento.atraso && <Selo categoria="atraso">Atraso</Selo>}
              <span>Conciliação de {data(dataConciliacao)}</span>
            </div>
          </div>

          <div className="painel__corpo">
            <div className={`aviso-detalhe${classeAviso}`}>
              <Icone src={icones[t.icone]} tamanho={lancamento.status === 'DIVERGENTE' ? 22 : 18} />
              <p className="aviso-detalhe__titulo">{t.aviso}</p>
              <p className="aviso-detalhe__texto">{t.legenda}</p>
            </div>

            <h3 className="painel__secao">Comparação dos registros</h3>
            <div className="registros">
              <CartaoRegistro tipo="cobranca" registro={lancamento.cobranca} lancamento={lancamento} />
              <CartaoRegistro tipo="transacao" registro={lancamento.transacao} lancamento={lancamento} />
            </div>

            <h3 className="painel__identificador-titulo">
              {lancamento.meio === 'BOLETO' ? 'Identificador do boleto' : 'Identificador Pix (txid)'}
            </h3>
            <div className="identificador-completo">
              <code>{lancamento.identificador}</code>
              <Botao
                estilo="secundario"
                icone
                onClick={copiar}
                aria-label={copiado ? 'Identificador copiado' : 'Copiar identificador'}
                title={copiado ? 'Copiado' : 'Copiar identificador'}
              >
                {copiado ? '✓' : '⧉'}
              </Botao>
              <span className="visualmente-oculto" aria-live="polite">
                {copiado ? 'Identificador copiado' : ''}
              </span>
            </div>

            <p className="painel__nota">{t.nota}</p>
          </div>
        </div>

        <div className="painel__rodape">
          <Botao onClick={onFechar}>Voltar ao resultado</Botao>
        </div>
      </div>
    </>
  );
}
