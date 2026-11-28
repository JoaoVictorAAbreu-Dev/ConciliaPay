import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createBrowserRouter, Navigate, RouterProvider } from 'react-router-dom';
import { Layout } from './componentes/Layout';
import { Historico } from './paginas/Historico';
import { NovaConciliacao } from './paginas/NovaConciliacao';
import { Resultado } from './paginas/Resultado';
import { ProvedorTema } from './tema';
import './styles/tokens.css';
import './styles/app.css';

const rotas = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { path: '/', element: <NovaConciliacao /> },
      { path: '/conciliacoes/:id', element: <Resultado /> },
      { path: '/historico', element: <Historico /> },
      { path: '*', element: <Navigate to="/" replace /> },
    ],
  },
]);

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ProvedorTema>
      <RouterProvider router={rotas} />
    </ProvedorTema>
  </StrictMode>,
);
