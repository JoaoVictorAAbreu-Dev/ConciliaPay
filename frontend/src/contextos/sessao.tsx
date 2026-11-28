import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import { EVENTO_SESSAO_ENCERRADA, entrar as entrarApi, sair as sairApi, sessaoAtual, type Usuario } from '../lib/api';

interface ContextoSessao {
  /** {@code undefined} enquanto confere a sessão; {@code null} sem login. */
  usuario: Usuario | null | undefined;
  entrar: (email: string, senha: string) => Promise<void>;
  sair: () => Promise<void>;
}

const Contexto = createContext<ContextoSessao>({
  usuario: undefined,
  entrar: async () => {},
  sair: async () => {},
});

export function ProvedorSessao({ children }: { children: ReactNode }) {
  const [usuario, setUsuario] = useState<Usuario | null | undefined>(undefined);

  useEffect(() => {
    let ativo = true;
    sessaoAtual()
      .then(({ usuario: u }) => ativo && setUsuario(u))
      .catch(() => ativo && setUsuario(null));
    const encerrada = () => setUsuario(null);
    window.addEventListener(EVENTO_SESSAO_ENCERRADA, encerrada);
    return () => {
      ativo = false;
      window.removeEventListener(EVENTO_SESSAO_ENCERRADA, encerrada);
    };
  }, []);

  const entrar = useCallback(async (email: string, senha: string) => {
    const { usuario: u } = await entrarApi(email, senha);
    setUsuario(u);
  }, []);

  const sair = useCallback(async () => {
    try {
      await sairApi();
    } finally {
      setUsuario(null);
    }
  }, []);

  return <Contexto.Provider value={{ usuario, entrar, sair }}>{children}</Contexto.Provider>;
}

export function useSessao() {
  return useContext(Contexto);
}

/** Só caminhos internos ("/historico"), para o parâmetro "voltar" não virar um redirecionamento para fora. */
export function destinoSeguro(voltar: string | null): string {
  return voltar && voltar.startsWith('/') && !voltar.startsWith('//') && !voltar.startsWith('/\\') ? voltar : '/';
}
