import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, Navigate, Outlet, useLocation } from 'react-router-dom';
import { ErroApi, trocarSenha } from '../lib/api';
import { useIcones } from '../lib/icones';
import { useSessao } from '../contextos/sessao';
import { useTema } from '../contextos/tema';
import { Icone } from './basicos';
import { Campo, Dialogo } from './Dialogo';

function BarraLateral() {
  const icones = useIcones();
  const { pathname } = useLocation();
  // O resultado faz parte do fluxo de "Nova conciliação", como no design.
  const secao = pathname.startsWith('/historico') ? 'historico' : pathname.startsWith('/configuracoes') ? 'configuracoes' : 'nova';

  return (
    <aside className="barra-lateral">
      <div className="barra-lateral__marca">
        <Icone src={icones.simbolo} tamanho={32} />
        ConciliaPay
      </div>
      <p className="barra-lateral__secao">GESTÃO FINANCEIRA</p>
      <nav className="barra-lateral__nav" aria-label="Principal">
        <Link to="/" className="item-nav" aria-current={secao === 'nova' ? 'page' : undefined}>
          <Icone src={secao === 'nova' ? icones.adicionarAtivo : icones.adicionar} tamanho={20} />
          Nova conciliação
        </Link>
        <Link to="/historico" className="item-nav" aria-current={secao === 'historico' ? 'page' : undefined}>
          <Icone src={secao === 'historico' ? icones.historicoAtivo : icones.historico} tamanho={20} />
          Histórico
        </Link>
        <Link to="/configuracoes" className="item-nav" aria-current={secao === 'configuracoes' ? 'page' : undefined}>
          <Icone src={icones.configuracoes} tamanho={20} />
          Configurações
        </Link>
      </nav>
      <p className="barra-lateral__rodape">ConciliaPay © 2026</p>
    </aside>
  );
}

function DialogoSenha({ onFechar }: { onFechar: () => void }) {
  const [atual, setAtual] = useState('');
  const [nova, setNova] = useState('');
  const [repetida, setRepetida] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);
  const [concluido, setConcluido] = useState(false);

  const confirmar = async () => {
    if (nova !== repetida) {
      setErro('A nova senha e a repetição não são iguais.');
      return;
    }
    setEnviando(true);
    setErro(null);
    try {
      await trocarSenha(atual, nova);
      setConcluido(true);
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível trocar a senha.');
    } finally {
      setEnviando(false);
    }
  };

  if (concluido) {
    return (
      <Dialogo titulo="Senha alterada" rotuloConfirmar="Fechar" onConfirmar={onFechar} onFechar={onFechar} semCancelar>
        <p className="dialogo__descricao">
          Pronto. Se você estava conectado em outro navegador, vai precisar entrar de novo lá.
        </p>
      </Dialogo>
    );
  }

  return (
    <Dialogo
      titulo="Alterar senha"
      descricao="A nova senha precisa ter pelo menos 10 caracteres."
      rotuloConfirmar="Alterar senha"
      enviando={enviando}
      erro={erro}
      onConfirmar={confirmar}
      onFechar={onFechar}
    >
      <Campo rotulo="Senha atual" type="password" autoComplete="current-password" value={atual} onChange={(e) => setAtual(e.target.value)} />
      <Campo rotulo="Nova senha" type="password" autoComplete="new-password" value={nova} onChange={(e) => setNova(e.target.value)} />
      <Campo rotulo="Repita a nova senha" type="password" autoComplete="new-password" value={repetida} onChange={(e) => setRepetida(e.target.value)} />
    </Dialogo>
  );
}

function MenuConta() {
  const icones = useIcones();
  const { usuario, sair } = useSessao();
  const [aberto, setAberto] = useState(false);
  const [trocandoSenha, setTrocandoSenha] = useState(false);
  const raiz = useRef<HTMLDivElement>(null);
  const fecharSenha = useCallback(() => setTrocandoSenha(false), []);

  useEffect(() => {
    if (!aberto) return;
    const fora = (e: MouseEvent) => {
      if (!raiz.current?.contains(e.target as Node)) setAberto(false);
    };
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && setAberto(false);
    document.addEventListener('mousedown', fora);
    document.addEventListener('keydown', esc);
    return () => {
      document.removeEventListener('mousedown', fora);
      document.removeEventListener('keydown', esc);
    };
  }, [aberto]);

  if (!usuario) return null;

  return (
    <div className="conta" ref={raiz}>
      <button
        type="button"
        className="conta__botao"
        aria-haspopup="menu"
        aria-expanded={aberto}
        onClick={() => setAberto((a) => !a)}
      >
        <span className="conta__nome">
          <strong>{usuario.nome}</strong>
          <span>{usuario.papel === 'ADMIN' ? 'Administrador' : 'Operador'}</span>
        </span>
        <Icone src={icones.expandir} tamanho={16} />
      </button>
      {aberto && (
        <div className="menu-conta" role="menu">
          <p className="menu-conta__email">{usuario.email}</p>
          <button
            type="button"
            role="menuitem"
            className="menu-conta__item"
            onClick={() => {
              setAberto(false);
              setTrocandoSenha(true);
            }}
          >
            Alterar senha
          </button>
          <button type="button" role="menuitem" className="menu-conta__item" onClick={() => sair()}>
            Sair
          </button>
        </div>
      )}
      {trocandoSenha && <DialogoSenha onFechar={fecharSenha} />}
    </div>
  );
}

function BarraSuperior() {
  const icones = useIcones();
  const { tema, alternar } = useTema();
  const proximo = tema === 'claro' ? 'escuro' : 'claro';

  return (
    <header className="barra-superior">
      <nav className="migalhas" aria-label="Você está em">
        <span>Área de trabalho</span>
        <Icone src={icones.seta} tamanho={14} />
        <span className="migalhas__atual">Minha empresa</span>
      </nav>
      <div className="barra-superior__acoes">
        <button
          type="button"
          className="botao-tema"
          onClick={alternar}
          aria-label={`Ativar tema ${proximo}`}
          title={`Ativar tema ${proximo}`}
        >
          <Icone src={icones.alternarTema} tamanho={18} />
        </button>
        <span className="barra-superior__separador" aria-hidden="true" />
        <MenuConta />
      </div>
    </header>
  );
}

/** Estrutura das telas logadas; sem sessão, leva para /entrar e depois volta para onde estava. */
export function Layout() {
  const { usuario } = useSessao();
  const { pathname, search } = useLocation();

  if (usuario === undefined) {
    return <p className="carregando">Carregando…</p>;
  }
  if (usuario === null) {
    return <Navigate to={`/entrar?voltar=${encodeURIComponent(pathname + search)}`} replace />;
  }

  return (
    <div className="app">
      <BarraLateral />
      <div className="app__coluna">
        <BarraSuperior />
        <main className="app__conteudo">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
