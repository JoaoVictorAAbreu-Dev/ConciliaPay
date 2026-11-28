import { useState, type FormEvent } from 'react';
import { Navigate, useSearchParams } from 'react-router-dom';
import { ErroApi } from '../lib/api';
import { Botao, Icone } from '../componentes/basicos';
import { useIcones } from '../lib/icones';
import { destinoSeguro, useSessao } from '../contextos/sessao';

/** Tela de login. Não existe no Figma: segue os tokens e componentes das outras telas. */
export function Entrar() {
  const icones = useIcones();
  const { usuario, entrar } = useSessao();
  const [parametros] = useSearchParams();
  const [email, setEmail] = useState('');
  const [senha, setSenha] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  if (usuario) {
    return <Navigate to={destinoSeguro(parametros.get('voltar'))} replace />;
  }

  const enviar = async (evento: FormEvent) => {
    evento.preventDefault();
    setEnviando(true);
    setErro(null);
    try {
      await entrar(email, senha);
    } catch (e) {
      setErro(e instanceof ErroApi ? e.message : 'Não foi possível entrar.');
      setSenha('');
      setEnviando(false);
    }
  };

  return (
    <main className="entrar">
      <form className="cartao entrar__cartao" onSubmit={enviar} noValidate>
        <div className="entrar__marca">
          <Icone src={icones.simbolo} tamanho={32} />
          ConciliaPay
        </div>
        <h1 className="entrar__titulo">Entrar</h1>
        <p className="entrar__subtitulo">Use o e-mail e a senha que o administrador criou para você.</p>

        <label className="campo">
          <span className="campo__rotulo">E-mail</span>
          <input
            type="email"
            autoComplete="username"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
            autoFocus
          />
        </label>
        <label className="campo">
          <span className="campo__rotulo">Senha</span>
          <input
            type="password"
            autoComplete="current-password"
            value={senha}
            onChange={(e) => setSenha(e.target.value)}
            required
          />
        </label>

        {erro && (
          <p className="mensagem-erro" role="alert">
            {erro}
          </p>
        )}

        <Botao type="submit" className="entrar__botao" disabled={enviando || !email || !senha}>
          {enviando ? 'Entrando…' : 'Entrar'}
        </Botao>
        <p className="entrar__ajuda">Esqueceu a senha? Peça a um administrador para redefinir.</p>
      </form>
    </main>
  );
}
