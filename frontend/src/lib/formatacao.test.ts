import { describe, expect, it } from 'vitest';
import { data, hora, identificadorCurto, mesAno, moeda, plural, toleranciaParaCampo } from './formatacao';

describe('formatacao', () => {
  it('formata moeda em reais com espaço comum', () => {
    expect(moeda('1250.90')).toBe('R$ 1.250,90');
    expect(moeda(0)).toBe('R$ 0,00');
    expect(moeda('-10.00')).toBe('-R$ 10,00');
  });

  it('converte data ISO para dd/mm/aaaa', () => {
    expect(data('2026-11-20')).toBe('20/11/2026');
    expect(data('2026-11-27T14:32:05')).toBe('27/11/2026');
  });

  it('extrai hora e mês por extenso', () => {
    expect(hora('2026-11-27T14:32:05')).toBe('14:32');
    expect(mesAno('2026-11-27T14:32:05')).toBe('NOVEMBRO DE 2026');
  });

  it('encurta só identificadores longos', () => {
    expect(identificadorCurto('34191.79001 01043.510047 91020.150008 5 16360000020000')).toBe('34191.79001…20000');
    expect(identificadorCurto('txid-123')).toBe('txid-123');
  });

  it('usa singular ou plural conforme a quantidade', () => {
    expect(plural(1, 'Órfã', 'Órfãs')).toBe('1 Órfã');
    expect(plural(0, 'Órfã', 'Órfãs')).toBe('0 Órfãs');
    expect(plural(3, 'Órfã', 'Órfãs')).toBe('3 Órfãs');
  });

  it('mostra a tolerância com vírgula', () => {
    expect(toleranciaParaCampo('0.05')).toBe('0,05');
  });
});
