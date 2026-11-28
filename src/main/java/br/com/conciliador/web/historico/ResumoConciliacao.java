package br.com.conciliador.web.historico;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * O que a lista do histórico precisa de uma conciliação: metadados e quantidades por categoria.
 * Fica em memória no lugar do resultado completo, que é carregado do disco só quando alguém abre a conciliação.
 */
public record ResumoConciliacao(
        String id,
        LocalDateTime criadaEm,
        LocalDate dataReferencia,
        BigDecimal tolerancia,
        String arquivoCobrancas,
        String arquivoExtrato,
        String criadaPor,
        int conciliadas,
        int divergentes,
        int orfas,
        int pendentes
) {

    /** Campos comuns à lista do histórico e ao resultado completo, sempre na mesma ordem. */
    public Map<String, Object> cabecalhoJson() {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", id);
        json.put("criadaEm", criadaEm.toString());
        json.put("dataReferencia", dataReferencia.toString());
        json.put("tolerancia", tolerancia.setScale(2, RoundingMode.HALF_EVEN));
        json.put("criadaPor", criadaPor);
        Map<String, Object> arquivos = new LinkedHashMap<>();
        arquivos.put("cobrancas", arquivoCobrancas);
        arquivos.put("extrato", arquivoExtrato);
        json.put("arquivos", arquivos);
        return json;
    }

    public Map<String, Object> paraJson() {
        Map<String, Object> json = cabecalhoJson();
        Map<String, Object> contagens = new LinkedHashMap<>();
        contagens.put("conciliadas", conciliadas);
        contagens.put("divergentes", divergentes);
        contagens.put("orfas", orfas);
        contagens.put("pendentes", pendentes);
        json.put("contagens", contagens);
        return json;
    }
}
