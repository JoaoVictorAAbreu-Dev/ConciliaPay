import { useEffect, useId, useRef, type FormEvent, type ReactNode } from 'react';
import { Botao } from './basicos';

/**
 * Diálogo modal com formulário: foco preso dentro, Esc fecha e o foco volta para quem o abriu.
 * Mesmo comportamento do painel de detalhe do lançamento.
 */
export function Dialogo({
  titulo,
  descricao,
  rotuloConfirmar,
  enviando,
  erro,
  onConfirmar,
  onFechar,
  semCancelar,
  children,
}: {
  semCancelar?: boolean;
  titulo: string;
  descricao?: string;
  rotuloConfirmar: string;
  enviando?: boolean;
  erro?: string | null;
  onConfirmar: () => void;
  onFechar: () => void;
  children: ReactNode;
}) {
  const caixa = useRef<HTMLFormElement>(null);
  const idTitulo = useId();

  useEffect(() => {
    const anterior = document.activeElement as HTMLElement | null;
    caixa.current?.querySelector<HTMLElement>('input, select, button')?.focus();
    const teclado = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onFechar();
      } else if (e.key === 'Tab' && caixa.current) {
        const focaveis = caixa.current.querySelectorAll<HTMLElement>('input, select, button:not(:disabled)');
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
      anterior?.focus();
    };
  }, [onFechar]);

  const enviar = (evento: FormEvent) => {
    evento.preventDefault();
    onConfirmar();
  };

  return (
    <>
      <div className="sobreposicao" onClick={onFechar} aria-hidden="true" />
      <form
        ref={caixa}
        className="dialogo"
        role="dialog"
        aria-modal="true"
        aria-labelledby={idTitulo}
        onSubmit={enviar}
        noValidate
      >
        <h2 id={idTitulo} className="dialogo__titulo">
          {titulo}
        </h2>
        {descricao && <p className="dialogo__descricao">{descricao}</p>}
        <div className="dialogo__campos">{children}</div>
        {erro && (
          <p className="mensagem-erro" role="alert">
            {erro}
          </p>
        )}
        <div className="dialogo__acoes">
          {!semCancelar && (
            <Botao estilo="secundario" onClick={onFechar}>
              Cancelar
            </Botao>
          )}
          <Botao type="submit" disabled={enviando}>
            {enviando ? 'Salvando…' : rotuloConfirmar}
          </Botao>
        </div>
      </form>
    </>
  );
}

/** Campo de texto com rótulo, no padrão do formulário de login. */
export function Campo({
  rotulo,
  ajuda,
  ...props
}: React.InputHTMLAttributes<HTMLInputElement> & { rotulo: string; ajuda?: string }) {
  const id = useId();
  return (
    <label className="campo" htmlFor={id}>
      <span className="campo__rotulo">{rotulo}</span>
      <input id={id} aria-describedby={ajuda ? `${id}-ajuda` : undefined} {...props} />
      {ajuda && (
        <span id={`${id}-ajuda`} className="campo__ajuda">
          {ajuda}
        </span>
      )}
    </label>
  );
}
