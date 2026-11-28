import { useEffect, useState } from 'react';
import { ErroApi, listarConciliacoes, type ConciliacaoResumida } from '../lib/api';
import { BotaoLink, Icone, Selo } from '../componentes/basicos';
import { data, hora, mesAno, plural } from '../lib/formatacao';
import { useIcones } from '../lib/icones';

export function Historico() {
  const icones = useIcones();
  const [lista, setLista] = useState<ConciliacaoResumida[] | null>(null);
  const [erro, setErro] = useState<string | null>(null);

  useEffect(() => {
    listarConciliacoes()
      .then(({ conciliacoes }) => setLista(conciliacoes))
      .catch((e) => setErro(e instanceof ErroApi ? e.message : 'Não foi possível carregar o histórico.'));
  }, []);

  return (
    <>
      <div className="cabecalho-pagina">
        <h1 className="cabecalho-pagina__titulo">Histórico</h1>
        <div className="cabecalho-pagina__acoes">
          <BotaoLink para="/">Nova conciliação</BotaoLink>
        </div>
      </div>
      <p className="subtitulo-pagina">Abra uma conciliação para rever ou exportar o resultado.</p>

      {erro && (
        <p className="falha" role="alert">
          {erro}
        </p>
      )}
      {!erro && !lista && <p className="carregando">Carregando histórico…</p>}

      {lista && (
        <>
          <section className="cartao resumo-historico" aria-label="Resumo do histórico">
            <span className="resumo-historico__icone">
              <Icone src={icones.resumoCalendario} tamanho={22} />
            </span>
            <div>
              <p className="resumo-historico__titulo">{plural(lista.length, 'conciliação', 'conciliações')}</p>
              <p className="resumo-historico__legenda">Conciliações anteriores</p>
            </div>
            {lista.length > 0 && <p className="resumo-historico__mes">{mesAno(lista[0].criadaEm)}</p>}
          </section>

          <section className="cartao lista-historico" aria-labelledby="titulo-recentes">
            <div className="lista-historico__topo">
              <h2 id="titulo-recentes">Conciliações recentes</h2>
              <span>Mais recentes primeiro</span>
            </div>

            {lista.length === 0 ? (
              <div className="historico-vazio">
                <p>Nenhuma conciliação por aqui ainda.</p>
                <p>Cada conciliação feita aparece nesta lista, mesmo depois de reiniciar o servidor.</p>
                <BotaoLink para="/" estilo="secundario">
                  Fazer a primeira conciliação
                </BotaoLink>
              </div>
            ) : (
              <ul>
                {lista.map((c) => (
                  <li key={c.id} className="item-historico">
                    <span className="item-historico__icone">
                      <Icone src={icones.linhaCalendario} tamanho={22} />
                    </span>
                    <div>
                      <p className="item-historico__data numerico">{data(c.criadaEm)}</p>
                      <p className="item-historico__meta">{`${c.arquivos.cobrancas}  +  ${c.arquivos.extrato}`}</p>
                      <p className="item-historico__meta numerico">
                        {hora(c.criadaEm)} · concluída{c.criadaPor ? ` por ${c.criadaPor}` : ''}
                      </p>
                    </div>
                    <div className="item-historico__selos">
                      <Selo categoria="conciliada">{plural(c.contagens.conciliadas, 'Conciliada', 'Conciliadas')}</Selo>
                      <Selo categoria="divergente">{plural(c.contagens.divergentes, 'Divergente', 'Divergentes')}</Selo>
                      <Selo categoria="orfa">{plural(c.contagens.orfas, 'Órfã', 'Órfãs')}</Selo>
                      <Selo categoria="pendente">{plural(c.contagens.pendentes, 'Pendente', 'Pendentes')}</Selo>
                    </div>
                    <BotaoLink para={`/conciliacoes/${c.id}`} estilo="terciario">
                      Ver resultado
                    </BotaoLink>
                  </li>
                ))}
              </ul>
            )}
          </section>

          {lista.length > 0 && (
            <p className="nota-rodape historico__rodape">
              Mostrando {lista.length} de {plural(lista.length, 'conciliação', 'conciliações')}
            </p>
          )}
        </>
      )}
    </>
  );
}
