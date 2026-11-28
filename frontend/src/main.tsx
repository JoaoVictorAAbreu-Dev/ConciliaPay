import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createBrowserRouter, Navigate, RouterProvider } from 'react-router-dom';
import { Layout } from './componentes/Layout';
import { Historico } from './paginas/Historico';
import { NovaConciliacao } from './paginas/NovaConciliacao';
import { Configuracoes } from './paginas/Configuracoes';
import { Entrar } from './paginas/Entrar';
import { Resultado } from './paginas/resultado/Resultado';
import { ProvedorSessao } from './contextos/sessao';
import { ProvedorTema } from './contextos/tema';
// Fonte Inter servida pelo próprio app: nenhuma requisição para fora (Google Fonts) e CSP sem exceções.
import '@fontsource/inter/400.css';
import '@fontsource/inter/500.css';
import '@fontsource/inter/600.css';
import '@fontsource/inter/700.css';
// Estilos em ordem de cascata: tokens, base, estrutura, componentes, telas e, por último, telas menores.
import './estilos/tokens.css';
import './estilos/base.css';
import './estilos/layout.css';
import './estilos/componentes.css';
import './estilos/paginas/entrar.css';
import './estilos/paginas/nova-conciliacao.css';
import './estilos/paginas/resultado.css';
import './estilos/paginas/historico.css';
import './estilos/paginas/configuracoes.css';
import './estilos/responsivo.css';

const rotas = createBrowserRouter([
  { path: '/entrar', element: <Entrar /> },
  {
    element: <Layout />,
    children: [
      { path: '/', element: <NovaConciliacao /> },
      { path: '/conciliacoes/:id', element: <Resultado /> },
      { path: '/historico', element: <Historico /> },
      { path: '/configuracoes', element: <Configuracoes /> },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
]);

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ProvedorTema>
      <ProvedorSessao>
        <RouterProvider router={rotas} />
      </ProvedorSessao>
    </ProvedorTema>
  </StrictMode>,
);
