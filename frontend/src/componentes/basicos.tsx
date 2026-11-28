import { forwardRef, useEffect, useState, type ButtonHTMLAttributes, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import type { Meio, Status } from '../lib/api';
import { identificadorCurto } from '../lib/formatacao';
import { useIcones } from '../lib/icones';

/** Ícone decorativo exportado do Figma, no tamanho original do arquivo. */
export function Icone({ src, tamanho }: { src: string; tamanho: number }) {
  return <img src={src} width={tamanho} height={tamanho} alt="" aria-hidden="true" />;
}

type EstiloBotao = 'primario' | 'secundario' | 'terciario';

function classesBotao(estilo: EstiloBotao, icone?: boolean, extra?: string) {
  return ['botao', `botao--${estilo}`, icone && 'botao--icone', extra].filter(Boolean).join(' ');
}

/** Botão de 40px do design system: primário, secundário ou terciário; texto ou ícone. */
export const Botao = forwardRef<
  HTMLButtonElement,
  ButtonHTMLAttributes<HTMLButtonElement> & { estilo?: EstiloBotao; icone?: boolean }
>(function Botao({ estilo = 'primario', icone, className, type = 'button', ...props }, ref) {
  return <button ref={ref} type={type} className={classesBotao(estilo, icone, className)} {...props} />;
});

/** Mesmo visual do {@link Botao}, para navegação. */
export function BotaoLink({
  estilo = 'primario',
  para,
  children,
  className,
}: {
  estilo?: EstiloBotao;
  para: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <Link to={para} className={classesBotao(estilo, false, className)}>
      {children}
    </Link>
  );
}

export type CategoriaSelo = 'conciliada' | 'divergente' | 'atraso' | 'orfa' | 'pendente';

export const ROTULO_STATUS: Record<Status, string> = {
  CONCILIADA: 'Conciliada',
  DIVERGENTE: 'Divergente',
  ORFA: 'Órfã',
  PENDENTE: 'Pendente',
};

export const CATEGORIA_STATUS: Record<Status, CategoriaSelo> = {
  CONCILIADA: 'conciliada',
  DIVERGENTE: 'divergente',
  ORFA: 'orfa',
  PENDENTE: 'pendente',
};

export function Selo({ categoria, children }: { categoria: CategoriaSelo; children: ReactNode }) {
  return <span className={`selo selo--${categoria}`}>{children}</span>;
}

/** Barras do ícone genérico de boleto (componente "Meio=Boleto" do Figma). */
const BARRAS_BOLETO = [
  { left: 1, width: 1.5 },
  { left: 3.5, width: 1 },
  { left: 5.5, width: 2 },
  { left: 8.5, width: 1 },
  { left: 10.5, width: 1.5 },
  { left: 12.5, width: 0.5 },
];

export function MeioPagamento({ meio }: { meio: Meio }) {
  const icones = useIcones();
  if (meio === 'PIX') {
    return (
      <span className="meio meio--pix">
        <img className="icone-pix" src={icones.pix} alt="" aria-hidden="true" />
        Pix
      </span>
    );
  }
  return (
    <span className="meio meio--boleto">
      <span className="icone-boleto" aria-hidden="true">
        {BARRAS_BOLETO.map((barra) => (
          <span key={barra.left} style={{ left: barra.left, width: barra.width }} />
        ))}
      </span>
      Boleto
    </span>
  );
}

/**
 * Identificador abreviado; quando cortado, mostra o valor completo numa dica ao passar o mouse.
 * Fica dentro do botão da linha, então não recebe foco próprio: pelo teclado, o valor completo
 * aparece no painel de detalhe.
 */
export function Identificador({ valor }: { valor: string }) {
  const curto = identificadorCurto(valor);
  const [posicao, setPosicao] = useState<{ top: number; left: number } | null>(null);

  useEffect(() => {
    if (!posicao) return;
    // A dica é fixa na tela: some se a página ou a tabela rolarem.
    const esconder = () => setPosicao(null);
    window.addEventListener('scroll', esconder, true);
    return () => window.removeEventListener('scroll', esconder, true);
  }, [posicao]);

  if (curto === valor) {
    return <span className="identificador">{valor}</span>;
  }
  return (
    <span
      className="identificador"
      onMouseEnter={(e) => {
        const area = e.currentTarget.getBoundingClientRect();
        setPosicao({ top: area.bottom + 6, left: Math.max(16, area.left - 14) });
      }}
      onMouseLeave={() => setPosicao(null)}
    >
      {curto}
      <span
        className={`identificador__dica${posicao ? ' identificador__dica--visivel' : ''}`}
        style={posicao ?? undefined}
        aria-hidden="true"
      >
        {valor}
      </span>
    </span>
  );
}
