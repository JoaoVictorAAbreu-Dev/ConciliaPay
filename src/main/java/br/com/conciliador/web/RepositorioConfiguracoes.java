package br.com.conciliador.web;

import br.com.conciliador.web.infra.ArquivosPrivados;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Configurações da empresa em {@code configuracoes.properties} (ou só em memória). Hoje só a tolerância
 * padrão, que a tela de nova conciliação usa como valor inicial.
 */
final class RepositorioConfiguracoes {

    private final Path arquivo;
    private BigDecimal toleranciaPadrao = BigDecimal.ZERO;

    RepositorioConfiguracoes(Path arquivo) {
        this.arquivo = arquivo;
        if (arquivo != null) {
            try {
                Properties props = ArquivosPrivados.lerPropriedades(arquivo);
                toleranciaPadrao = new BigDecimal(props.getProperty("toleranciaPadrao", "0"));
            } catch (IOException | NumberFormatException e) {
                throw new IllegalStateException("Não foi possível ler " + arquivo + ": " + e.getMessage(), e);
            }
        }
    }

    synchronized BigDecimal toleranciaPadrao() {
        return toleranciaPadrao;
    }

    synchronized void definirToleranciaPadrao(BigDecimal valor) {
        if (arquivo != null) {
            Properties props = new Properties();
            props.setProperty("toleranciaPadrao", valor.toPlainString());
            try {
                ArquivosPrivados.gravarPropriedades(arquivo, props, "Configurações do ConciliaPay");
            } catch (IOException e) {
                throw new UncheckedIOException("Não foi possível gravar " + arquivo + ".", e);
            }
        }
        toleranciaPadrao = valor;
    }

    synchronized Map<String, Object> paraJson() {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("toleranciaPadrao", toleranciaPadrao.setScale(2, RoundingMode.HALF_EVEN));
        return json;
    }
}
