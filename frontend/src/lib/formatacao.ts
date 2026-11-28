const moedaBr = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

/** "1250.90" → "R$ 1.250,90"; "-10.00" → "-R$ 10,00". */
export function moeda(valor: string | number): string {
  // Espaço comum no lugar do espaço inseparável do Intl, para bater com o texto do design.
  return moedaBr.format(Number(valor)).replace(/ /g, ' ');
}

/** "2026-11-20" → "20/11/2026". */
export function data(iso: string): string {
  const [ano, mes, dia] = iso.slice(0, 10).split('-');
  return `${dia}/${mes}/${ano}`;
}

/** "2026-11-27T14:32:05" → "14:32". */
export function hora(isoDataHora: string): string {
  return isoDataHora.slice(11, 16);
}

/** "2026-11-27T14:32:05" → "NOVEMBRO DE 2026". */
export function mesAno(isoDataHora: string): string {
  const [ano, mes] = isoDataHora.split('-').map(Number);
  const nome = new Date(ano, mes - 1, 1).toLocaleDateString('pt-BR', { month: 'long' });
  return `${nome} de ${ano}`.toUpperCase();
}

/** Linhas digitáveis longas viram "34191.79001…20000"; txids curtos ficam inteiros. */
export function identificadorCurto(identificador: string): string {
  return identificador.length > 20 ? `${identificador.slice(0, 11)}…${identificador.slice(-5)}` : identificador;
}

/** plural(1, 'Órfã', 'Órfãs') → "1 Órfã". */
export function plural(quantidade: number, singular: string, pluralizado: string): string {
  return `${quantidade} ${quantidade === 1 ? singular : pluralizado}`;
}

/** Tolerância da API ("0.05") como aparece nos campos ("0,05"). */
export function toleranciaParaCampo(valor: string): string {
  return valor.replace('.', ',');
}
