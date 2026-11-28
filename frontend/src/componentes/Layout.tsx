import { Link, Outlet, useLocation } from 'react-router-dom';
import { useIcones } from '../icones';
import { useTema } from '../tema';
import { Icone } from './basicos';

function BarraLateral() {
  const icones = useIcones();
  const { pathname } = useLocation();
  // O resultado faz parte do fluxo de "Nova conciliação", como no design.
  const naHistoria = pathname.startsWith('/historico');

  return (
    <aside className="barra-lateral">
      <div className="barra-lateral__marca">
        <Icone src={icones.simbolo} tamanho={32} />
        ConciliaPay
      </div>
      <p className="barra-lateral__secao">GESTÃO FINANCEIRA</p>
      <nav className="barra-lateral__nav" aria-label="Principal">
        <Link to="/" className="item-nav" aria-current={naHistoria ? undefined : 'page'}>
          <Icone src={naHistoria ? icones.adicionar : icones.adicionarAtivo} tamanho={20} />
          Nova conciliação
        </Link>
        <Link to="/historico" className="item-nav" aria-current={naHistoria ? 'page' : undefined}>
          <Icone src={naHistoria ? icones.historicoAtivo : icones.historico} tamanho={20} />
          Histórico
        </Link>
        <button type="button" className="item-nav" aria-disabled="true" title="Em breve">
          <Icone src={icones.configuracoes} tamanho={20} />
          Configurações
        </button>
      </nav>
      <p className="barra-lateral__rodape">ConciliaPay © 2026</p>
    </aside>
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
        <div className="conta">
          <div className="conta__nome">
            <strong>Minha empresa</strong>
            <span>Plano Essencial</span>
          </div>
          <Icone src={icones.expandir} tamanho={16} />
        </div>
      </div>
    </header>
  );
}

export function Layout() {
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
