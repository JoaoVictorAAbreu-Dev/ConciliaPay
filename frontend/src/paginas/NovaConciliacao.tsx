import { useEffect, useRef, useState, type DragEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  buscarConfiguracoes,
  criarConciliacao,
  ErroApi,
  validarArquivo,
  type ErroArquivo,
  type TipoArquivo,
} from '../lib/api';
import { Botao, Icone } from '../componentes/basicos';
import { Campo } from '../componentes/Dialogo';
import { useIcones } from '../lib/icones';
import { toleranciaParaCampo } from '../lib/formatacao';

/**
 * Texto do CSV: UTF-8 quando válido; senão Windows-1252, a codificação do "CSV (separado por vírgulas)"
 * do Excel em português. Ler tudo como UTF-8 trocaria os acentos por "�". Mesma regra do LeitorCsv.
 */
async function lerTexto(arquivo: File): Promise<string> {
  const bytes = await arquivo.arrayBuffer();
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    return new TextDecoder('windows-1252').decode(bytes);
  }
}

/** Hoje no fuso de Brasília, no formato aaaa-mm-dd do campo de data. */
function hojeEmBrasilia() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(new Date());
}

const TAMANHO_MAXIMO = 10 * 1024 * 1024;

type EstadoArquivo =
  | { estado: 'vazia' }
  | { estado: 'validando'; nome: string }
  | { estado: 'carregada'; nome: string; conteudo: string; registros: number }
  | { estado: 'erro'; nome: string; erro: ErroArquivo };

const CONFIG: Record<TipoArquivo, { titulo: string; descricao: string; colunas: string }> = {
  cobrancas: {
    titulo: 'Cobranças (CSV)',
    descricao: 'O que sua empresa espera receber',
    colunas: 'id, valor, meio, data_vencimento, identificador',
  },
  extrato: {
    titulo: 'Extrato bancário (CSV)',
    descricao: 'O que entrou na sua conta',
    colunas: 'id, valor, meio, data_pagamento, identificador',
  },
};

const MODELOS: Record<TipoArquivo, { nome: string; conteudo: string }> = {
  cobrancas: {
    nome: 'modelo-cobrancas.csv',
    conteudo: 'id;valor;meio;data_vencimento;identificador\nC01;150,00;PIX;20/11/2026;txid-a1b2c3\n',
  },
  extrato: {
    nome: 'modelo-extrato.csv',
    conteudo: 'id;valor;meio;data_pagamento;identificador\nT01;150,00;PIX;19/11/2026;txid-a1b2c3\n',
  },
};

function baixarArquivo(nome: string, conteudo: string) {
  const url = URL.createObjectURL(new Blob([conteudo], { type: 'text/csv;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = nome;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function MensagemErro({ erro }: { erro: ErroArquivo }) {
  if (erro.arquivo && erro.linha && erro.detalhe) {
    return (
      <>
        {erro.arquivo}, <strong>linha {erro.linha}</strong>: {erro.detalhe}
      </>
    );
  }
  return <>{erro.mensagem}</>;
}

function CartaoEnvio({
  tipo,
  arquivo,
  onArquivo,
}: {
  tipo: TipoArquivo;
  arquivo: EstadoArquivo;
  onArquivo: (arquivo: File) => void;
}) {
  const icones = useIcones();
  const entrada = useRef<HTMLInputElement>(null);
  const [arrastando, setArrastando] = useState(false);
  const config = CONFIG[tipo];
  const idTitulo = `titulo-${tipo}`;
  const escolher = () => entrada.current?.click();

  const soltar = (evento: DragEvent) => {
    evento.preventDefault();
    setArrastando(false);
    const arquivoSolto = evento.dataTransfer.files[0];
    if (arquivoSolto) onArquivo(arquivoSolto);
  };

  const comErro = arquivo.estado === 'erro';

  return (
    <section className={`cartao cartao-envio${comErro ? ' cartao-envio--erro' : ''}`} aria-labelledby={idTitulo}>
      <div className="cartao-envio__cabecalho">
        <div className="cartao-envio__icone">
          <Icone src={comErro ? icones.arquivoErro : icones.arquivo} tamanho={20} />
        </div>
        <div>
          <h2 id={idTitulo} className="cartao-envio__titulo">
            {config.titulo}
          </h2>
          <p className="cartao-envio__descricao">{config.descricao}</p>
        </div>
      </div>

      <input
        ref={entrada}
        type="file"
        accept=".csv,text/csv"
        hidden
        onChange={(e) => {
          const escolhido = e.target.files?.[0];
          if (escolhido) onArquivo(escolhido);
          e.target.value = '';
        }}
      />

      <div
        className={`area-envio area-envio--${arquivo.estado === 'validando' ? 'vazia' : arquivo.estado}${
          arrastando ? ' area-envio--arrastando' : ''
        }`}
        onDragOver={(e) => {
          e.preventDefault();
          setArrastando(true);
        }}
        onDragLeave={() => setArrastando(false)}
        onDrop={soltar}
        {...(arquivo.estado === 'vazia' && {
          role: 'button',
          tabIndex: 0,
          'aria-label': `Escolher arquivo de ${tipo === 'cobrancas' ? 'cobranças' : 'extrato bancário'}`,
          onClick: escolher,
          onKeyDown: (e) => {
            if (e.key === 'Enter' || e.key === ' ') {
              e.preventDefault();
              escolher();
            }
          },
        })}
      >
        {(arquivo.estado === 'vazia' || arquivo.estado === 'validando') && (
          <>
            <Icone src={icones.envioEnviar} tamanho={32} />
            <p className="area-envio__chamada">
              {arquivo.estado === 'validando'
                ? `Validando ${arquivo.nome}…`
                : 'Arraste o arquivo ou clique para escolher'}
            </p>
            <p className="area-envio__selecionar">Selecione um arquivo CSV do seu computador</p>
            <p className="area-envio__limite">CSV até 10 MB · codificação UTF-8</p>
          </>
        )}

        {arquivo.estado === 'carregada' && (
          <>
            <Icone src={icones.envioConfirmacao} tamanho={32} />
            <p className="area-envio__arquivo">
              {arquivo.nome} · {arquivo.registros} {arquivo.registros === 1 ? 'registro' : 'registros'}
            </p>
            <p className="area-envio__estado">Arquivo validado e pronto para conciliar</p>
            <Botao estilo="terciario" onClick={escolher}>
              Substituir arquivo
            </Botao>
          </>
        )}

        {arquivo.estado === 'erro' && (
          <>
            <Icone src={icones.envioAlerta} tamanho={32} />
            <p className="area-envio__erro" role="alert">
              <MensagemErro erro={arquivo.erro} />
            </p>
            <Botao estilo="secundario" onClick={escolher}>
              Enviar outro arquivo
            </Botao>
          </>
        )}
      </div>

      <p className="cartao-envio__rotulo">COLUNAS ESPERADAS</p>
      <p className="cartao-envio__colunas">{config.colunas}</p>
    </section>
  );
}

export function NovaConciliacao() {
  const navegar = useNavigate();
  const [arquivos, setArquivos] = useState<Record<TipoArquivo, EstadoArquivo>>({
    cobrancas: { estado: 'vazia' },
    extrato: { estado: 'vazia' },
  });
  const [enviando, setEnviando] = useState(false);
  const [erroGeral, setErroGeral] = useState<string | null>(null);
  const [tolerancia, setTolerancia] = useState('0,00');
  const [dataReferencia, setDataReferencia] = useState(hojeEmBrasilia);
  const toleranciaEditada = useRef(false);
  // Última escolha de arquivo por cartão: uma validação lenta não pode sobrescrever um arquivo escolhido depois.
  const escolhas = useRef<Record<TipoArquivo, number>>({ cobrancas: 0, extrato: 0 });

  useEffect(() => {
    // Começa com a tolerância padrão da empresa (Configurações), sem apagar o que a pessoa já digitou.
    buscarConfiguracoes()
      .then((c) => {
        if (!toleranciaEditada.current) setTolerancia(toleranciaParaCampo(c.toleranciaPadrao));
      })
      .catch(() => {});
  }, []);

  const atualizar = (tipo: TipoArquivo, estado: EstadoArquivo) =>
    setArquivos((atuais) => ({ ...atuais, [tipo]: estado }));

  const receberArquivo = async (tipo: TipoArquivo, arquivo: File) => {
    setErroGeral(null);
    const escolha = ++escolhas.current[tipo];
    const atual = () => escolhas.current[tipo] === escolha;
    const nome = arquivo.name;
    if (!nome.toLowerCase().endsWith('.csv')) {
      atualizar(tipo, { estado: 'erro', nome, erro: { mensagem: `${nome}: envie um arquivo .csv.` } });
      return;
    }
    if (arquivo.size > TAMANHO_MAXIMO) {
      atualizar(tipo, { estado: 'erro', nome, erro: { mensagem: `${nome}: o arquivo passa de 10 MB.` } });
      return;
    }
    atualizar(tipo, { estado: 'validando', nome });
    try {
      const conteudo = await lerTexto(arquivo);
      const { registros } = await validarArquivo(tipo, nome, conteudo);
      if (atual()) atualizar(tipo, { estado: 'carregada', nome, conteudo, registros });
    } catch (e) {
      const erro = e instanceof ErroApi ? e.erro : { mensagem: `${nome}: não foi possível ler o arquivo.` };
      if (atual()) atualizar(tipo, { estado: 'erro', nome, erro });
    }
  };

  const { cobrancas, extrato } = arquivos;
  const prontos = cobrancas.estado === 'carregada' && extrato.estado === 'carregada';
  const algumErro = cobrancas.estado === 'erro' || extrato.estado === 'erro';

  const conciliar = async () => {
    if (cobrancas.estado !== 'carregada' || extrato.estado !== 'carregada') return;
    setEnviando(true);
    setErroGeral(null);
    try {
      const conciliacao = await criarConciliacao({
        cobrancas: cobrancas.conteudo,
        extrato: extrato.conteudo,
        nomeCobrancas: cobrancas.nome,
        nomeExtrato: extrato.nome,
        tolerancia,
        dataReferencia,
      });
      navegar(`/conciliacoes/${conciliacao.id}`, { state: conciliacao });
    } catch (e) {
      const erro = e instanceof ErroApi ? e.erro : { mensagem: 'Não foi possível conciliar.' };
      const tipo = erro.arquivo === extrato.nome ? 'extrato' : erro.arquivo === cobrancas.nome ? 'cobrancas' : null;
      if (tipo) {
        atualizar(tipo, { estado: 'erro', nome: erro.arquivo ?? '', erro });
      } else {
        setErroGeral(erro.mensagem);
      }
      setEnviando(false);
    }
  };

  let dica = 'Carregue os dois arquivos para continuar';
  if (algumErro) dica = 'Corrija o arquivo com erro para continuar';
  else if (enviando) dica = 'Conciliando…';
  else if (prontos) dica = 'Tudo pronto para conciliar';

  return (
    <>
      <div className="cabecalho-pagina">
        <h1 className="cabecalho-pagina__titulo">Nova conciliação</h1>
      </div>
      <p className="subtitulo-pagina">Envie as cobranças esperadas e o extrato do banco</p>

      <ol className="cartao etapas" aria-label="Etapas da conciliação">
        <li className="etapa etapa--ativa" aria-current="step">
          <span className="etapa__numero">1</span>
          Envie os arquivos
        </li>
        <li className="etapa">
          <span className="etapa__numero">2</span>
          Confira os resultados
        </li>
        <li className="etapa">
          <span className="etapa__numero">3</span>
          Exporte sua conciliação
        </li>
      </ol>

      <div className="envios">
        <CartaoEnvio tipo="cobrancas" arquivo={cobrancas} onArquivo={(a) => receberArquivo('cobrancas', a)} />
        <CartaoEnvio tipo="extrato" arquivo={extrato} onArquivo={(a) => receberArquivo('extrato', a)} />
      </div>

      <section className="cartao opcoes-conciliacao" aria-labelledby="titulo-opcoes">
        <h2 id="titulo-opcoes" className="opcoes-conciliacao__titulo">
          Opções
        </h2>
        <Campo
          rotulo="Tolerância (R$)"
          inputMode="decimal"
          value={tolerancia}
          onChange={(e) => {
            toleranciaEditada.current = true;
            setTolerancia(e.target.value);
          }}
          ajuda="Diferença aceita como conciliada."
        />
        <Campo
          rotulo="Data de referência"
          type="date"
          value={dataReferencia}
          onChange={(e) => setDataReferencia(e.target.value)}
          ajuda="Usada para dizer quais pendências já venceram."
        />
      </section>

      <div className="acoes-envio">
        <Botao
          estilo="terciario"
          onClick={() => {
            baixarArquivo(MODELOS.cobrancas.nome, MODELOS.cobrancas.conteudo);
            baixarArquivo(MODELOS.extrato.nome, MODELOS.extrato.conteudo);
          }}
        >
          Baixar modelo de CSV
        </Botao>
        <p className={`acoes-envio__dica${erroGeral ? ' acoes-envio__erro' : ''}`} aria-live="polite">
          {erroGeral ?? dica}
        </p>
        <Botao onClick={conciliar} disabled={!prontos || enviando}>
          Conciliar
        </Botao>
      </div>

      <section className="como-funciona">
        <h2>Como o cruzamento funciona</h2>
        <p>Cobrança e extrato são pareados pela coluna identificador: txid no Pix, linha digitável no boleto.</p>
        <p>
          Sem identificador correspondente, o lançamento entra como órfão (só no extrato) ou pendente (só na
          cobrança).
        </p>
      </section>

      <p className="nota-rodape nova-conciliacao__rodape">
        Os arquivos ficam salvos no servidor da empresa, e só quem tem acesso ao ConciliaPay vê esta conciliação.
      </p>
    </>
  );
}
