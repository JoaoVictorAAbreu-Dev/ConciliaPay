import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  alterarUsuario,
  buscarConfiguracoes,
  criarUsuario,
  ErroApi,
  listarUsuarios,
  salvarConfiguracoes,
  type Papel,
  type Usuario,
} from '../api';
import { Botao, Selo } from '../componentes/basicos';
import { Campo, Dialogo } from '../componentes/Dialogo';
import { useSessao } from '../sessao';

/** "0.05" → "0,05" para exibir no campo. */
export function toleranciaParaCampo(valor: string) {
  return valor.replace('.', ',');
}

function mensagem(e: unknown, padrao: string) {
  return e instanceof ErroApi ? e.message : padrao;
}

function SecaoTolerancia({ admin }: { admin: boolean }) {
  const [valor, setValor] = useState('');
  const [salvo, setSalvo] = useState('');
  const [estado, setEstado] = useState<{ erro?: string; ok?: string }>({});
  const [salvando, setSalvando] = useState(false);

  useEffect(() => {
    buscarConfiguracoes()
      .then((c) => {
        setValor(toleranciaParaCampo(c.toleranciaPadrao));
        setSalvo(toleranciaParaCampo(c.toleranciaPadrao));
      })
      .catch((e) => setEstado({ erro: mensagem(e, 'Não foi possível carregar as configurações.') }));
  }, []);

  const salvar = async (evento: FormEvent) => {
    evento.preventDefault();
    setSalvando(true);
    setEstado({});
    try {
      const c = await salvarConfiguracoes({ toleranciaPadrao: valor });
      setValor(toleranciaParaCampo(c.toleranciaPadrao));
      setSalvo(toleranciaParaCampo(c.toleranciaPadrao));
      setEstado({ ok: 'Tolerância padrão salva.' });
    } catch (e) {
      setEstado({ erro: mensagem(e, 'Não foi possível salvar.') });
    } finally {
      setSalvando(false);
    }
  };

  return (
    <section className="cartao secao-config" aria-labelledby="titulo-tolerancia">
      <h2 id="titulo-tolerancia">Conciliação</h2>
      <p className="secao-config__descricao">
        Diferença máxima entre o valor esperado e o recebido para o lançamento contar como conciliado. Quem
        concilia pode ajustar o valor em cada conciliação.
      </p>
      <form className="form-tolerancia" onSubmit={salvar} noValidate>
        <Campo
          rotulo="Tolerância padrão (R$)"
          inputMode="decimal"
          value={valor}
          onChange={(e) => setValor(e.target.value)}
          disabled={!admin}
          ajuda={admin ? 'Ex.: 0,05 para aceitar até 5 centavos.' : 'Só administradores alteram.'}
        />
        {admin && (
          <Botao type="submit" disabled={salvando || valor === salvo}>
            {salvando ? 'Salvando…' : 'Salvar'}
          </Botao>
        )}
      </form>
      <div aria-live="polite">
        {estado.erro && <p className="mensagem-erro">{estado.erro}</p>}
        {estado.ok && <p className="mensagem-sucesso">{estado.ok}</p>}
      </div>
    </section>
  );
}

function DialogoNovoUsuario({ onCriado, onFechar }: { onCriado: () => void; onFechar: () => void }) {
  const [nome, setNome] = useState('');
  const [email, setEmail] = useState('');
  const [papel, setPapel] = useState<Papel>('OPERADOR');
  const [senha, setSenha] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  const confirmar = async () => {
    setEnviando(true);
    setErro(null);
    try {
      await criarUsuario({ nome, email, papel, senha });
      onCriado();
    } catch (e) {
      setErro(mensagem(e, 'Não foi possível criar o usuário.'));
      setEnviando(false);
    }
  };

  return (
    <Dialogo
      titulo="Novo usuário"
      rotuloConfirmar="Criar usuário"
      enviando={enviando}
      erro={erro}
      onConfirmar={confirmar}
      onFechar={onFechar}
    >
      <Campo rotulo="Nome" autoComplete="off" value={nome} onChange={(e) => setNome(e.target.value)} />
      <Campo rotulo="E-mail" type="email" autoComplete="off" value={email} onChange={(e) => setEmail(e.target.value)} />
      <label className="campo">
        <span className="campo__rotulo">Papel</span>
        <select value={papel} onChange={(e) => setPapel(e.target.value as Papel)}>
          <option value="OPERADOR">Operador: concilia e consulta o histórico</option>
          <option value="ADMIN">Administrador: também gerencia usuários e configurações</option>
        </select>
      </label>
      <Campo
        rotulo="Senha inicial"
        type="password"
        autoComplete="new-password"
        value={senha}
        onChange={(e) => setSenha(e.target.value)}
        ajuda="Pelo menos 10 caracteres. Passe por um canal seguro; a pessoa pode trocar depois."
      />
    </Dialogo>
  );
}

function DialogoRedefinirSenha({ usuario, onFechar }: { usuario: Usuario; onFechar: (alterado: boolean) => void }) {
  const [senha, setSenha] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);
  const fechar = useCallback(() => onFechar(false), [onFechar]);

  const confirmar = async () => {
    setEnviando(true);
    setErro(null);
    try {
      await alterarUsuario(usuario.id, { senha });
      onFechar(true);
    } catch (e) {
      setErro(mensagem(e, 'Não foi possível redefinir a senha.'));
      setEnviando(false);
    }
  };

  return (
    <Dialogo
      titulo="Redefinir senha"
      descricao={`${usuario.nome} (${usuario.email}) vai precisar entrar de novo com a nova senha.`}
      rotuloConfirmar="Redefinir senha"
      enviando={enviando}
      erro={erro}
      onConfirmar={confirmar}
      onFechar={fechar}
    >
      <Campo
        rotulo="Nova senha"
        type="password"
        autoComplete="new-password"
        value={senha}
        onChange={(e) => setSenha(e.target.value)}
        ajuda="Pelo menos 10 caracteres."
      />
    </Dialogo>
  );
}

function SecaoUsuarios({ eu }: { eu: Usuario }) {
  const [usuarios, setUsuarios] = useState<Usuario[] | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const [criando, setCriando] = useState(false);
  const [redefinindo, setRedefinindo] = useState<Usuario | null>(null);

  const carregar = useCallback(() => {
    listarUsuarios()
      .then(({ usuarios: lista }) => setUsuarios(lista))
      .catch((e) => setErro(mensagem(e, 'Não foi possível carregar os usuários.')));
  }, []);

  useEffect(carregar, [carregar]);

  const alterar = async (u: Usuario, mudancas: Parameters<typeof alterarUsuario>[1], texto: string) => {
    setErro(null);
    setAviso(null);
    try {
      await alterarUsuario(u.id, mudancas);
      setAviso(texto);
      carregar();
    } catch (e) {
      setErro(mensagem(e, 'Não foi possível alterar o usuário.'));
    }
  };

  const fecharNovo = useCallback(() => setCriando(false), []);
  const fecharRedefinir = useCallback(
    (alterado: boolean) => {
      if (alterado && redefinindo) setAviso(`Senha de ${redefinindo.nome} redefinida.`);
      setRedefinindo(null);
    },
    [redefinindo],
  );

  return (
    <section className="cartao secao-config" aria-labelledby="titulo-usuarios">
      <div className="secao-config__topo">
        <div>
          <h2 id="titulo-usuarios">Usuários</h2>
          <p className="secao-config__descricao">Quem pode entrar no ConciliaPay desta empresa.</p>
        </div>
        <Botao onClick={() => setCriando(true)}>Novo usuário</Botao>
      </div>

      <div aria-live="polite">
        {erro && <p className="mensagem-erro">{erro}</p>}
        {aviso && <p className="mensagem-sucesso">{aviso}</p>}
      </div>

      {!usuarios && !erro && <p className="carregando">Carregando usuários…</p>}
      {usuarios && (
        <div className="tabela-usuarios-rolagem">
          <table className="tabela-usuarios">
            <thead>
              <tr>
                <th scope="col">NOME</th>
                <th scope="col">E-MAIL</th>
                <th scope="col">PAPEL</th>
                <th scope="col">SITUAÇÃO</th>
                <th scope="col">
                  <span className="visualmente-oculto">Ações</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {usuarios.map((u) => {
                const souEu = u.id === eu.id;
                return (
                  <tr key={u.id}>
                    <td>
                      {u.nome}
                      {souEu && <span className="secundario"> (você)</span>}
                    </td>
                    <td className="secundario">{u.email}</td>
                    <td>{u.papel === 'ADMIN' ? 'Administrador' : 'Operador'}</td>
                    <td>
                      <Selo categoria={u.ativo ? 'conciliada' : 'pendente'}>{u.ativo ? 'Ativo' : 'Desativado'}</Selo>
                    </td>
                    <td>
                      <div className="tabela-usuarios__acoes">
                        <Botao estilo="terciario" onClick={() => setRedefinindo(u)}>
                          Redefinir senha
                        </Botao>
                        {!souEu && (
                          <>
                            <Botao
                              estilo="terciario"
                              onClick={() =>
                                alterar(
                                  u,
                                  { papel: u.papel === 'ADMIN' ? 'OPERADOR' : 'ADMIN' },
                                  `${u.nome} agora é ${u.papel === 'ADMIN' ? 'operador' : 'administrador'}.`,
                                )
                              }
                            >
                              {u.papel === 'ADMIN' ? 'Tornar operador' : 'Tornar administrador'}
                            </Botao>
                            <Botao
                              estilo="terciario"
                              onClick={() =>
                                alterar(
                                  u,
                                  { ativo: String(!u.ativo) },
                                  u.ativo ? `${u.nome} não consegue mais entrar.` : `${u.nome} pode entrar de novo.`,
                                )
                              }
                            >
                              {u.ativo ? 'Desativar' : 'Reativar'}
                            </Botao>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {criando && (
        <DialogoNovoUsuario
          onFechar={fecharNovo}
          onCriado={() => {
            setCriando(false);
            setAviso('Usuário criado.');
            carregar();
          }}
        />
      )}
      {redefinindo && <DialogoRedefinirSenha usuario={redefinindo} onFechar={fecharRedefinir} />}
    </section>
  );
}

/** Tela de Configurações. Não existe no Figma: segue os tokens e componentes das outras telas. */
export function Configuracoes() {
  const { usuario } = useSessao();
  if (!usuario) return null;
  const admin = usuario.papel === 'ADMIN';

  return (
    <>
      <div className="cabecalho-pagina">
        <h1 className="cabecalho-pagina__titulo">Configurações</h1>
      </div>
      <p className="subtitulo-pagina">
        {admin ? 'Ajustes da conciliação e acesso da equipe.' : 'Ajustes da conciliação desta empresa.'}
      </p>
      <SecaoTolerancia admin={admin} />
      {admin && <SecaoUsuarios eu={usuario} />}
    </>
  );
}
