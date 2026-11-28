package br.com.conciliador.dominio;

/**
 * Normaliza identificadores de pagamento para que o mesmo pagamento case independentemente da formatação.
 *
 * <ul>
 *     <li><b>PIX</b>: o {@code txid} diferencia maiúsculas de minúsculas; apenas espaços nas pontas são removidos.</li>
 *     <li><b>BOLETO</b> reconhecido por {@link Boleto#interpretar}: reduzido ao código de barras de 44 dígitos, de modo
 *     que linha digitável e código de barras do mesmo boleto casam entre si.</li>
 *     <li><b>BOLETO</b> numérico de outro tamanho: apenas os dígitos são comparados (pontos, espaços e hífens ignorados).</li>
 *     <li><b>BOLETO</b> não numérico (ex.: código interno): comparado como está.</li>
 * </ul>
 */
final class IdentificadorPagamento {

    private IdentificadorPagamento() {
    }

    static String normalizar(MeioPagamento meio, String identificador) {
        String limpo = identificador.strip();
        return switch (meio) {
            case PIX -> limpo;
            case BOLETO -> normalizarBoleto(limpo);
        };
    }

    private static String normalizarBoleto(String identificador) {
        return Boleto.interpretar(identificador)
                .map(Boleto::codigoBarras)
                .orElseGet(() -> identificador.matches("[\\d .\\-]+") ? identificador.replaceAll("\\D", "") : identificador);
    }
}
