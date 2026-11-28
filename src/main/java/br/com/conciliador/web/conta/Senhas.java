package br.com.conciliador.web.conta;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Hash de senhas com PBKDF2-HMAC-SHA256 (só JDK).
 *
 * <p>Formato guardado: {@code pbkdf2$<iterações>$<sal base64>$<hash base64>}.</p>
 */
public final class Senhas {

    public static final int TAMANHO_MINIMO = 10;

    public static int iteracoes() {
        return ITERACOES;
    }
    private static final int TAMANHO_SAL = 16;
    private static final int TAMANHO_HASH_BITS = 256;
    private static final SecureRandom ALEATORIO = new SecureRandom();

    /**
     * Recomendação OWASP para PBKDF2-HMAC-SHA256. Os testes usam menos (propriedade de sistema
     * {@code conciliapay.pbkdf2.iteracoes}, definida no pom.xml) para rodar rápido; as iterações ficam
     * gravadas em cada hash, então mudar este valor não invalida senhas antigas.
     */
    private static final int ITERACOES = Integer.getInteger("conciliapay.pbkdf2.iteracoes", 600_000);

    /** Hash de uma senha qualquer, usado para gastar o mesmo tempo quando o e-mail não existe. */
    private static volatile String hashFicticio;

    private Senhas() {
    }

    /** @return mensagem de erro, ou {@code null} se a senha serve */
    public static String problemaNaNovaSenha(String senha) {
        if (senha == null || senha.length() < TAMANHO_MINIMO) {
            return "A senha precisa ter pelo menos " + TAMANHO_MINIMO + " caracteres.";
        }
        if (senha.isBlank()) {
            return "A senha não pode ser só espaços.";
        }
        return null;
    }

    public static String gerarHash(String senha) {
        byte[] sal = new byte[TAMANHO_SAL];
        ALEATORIO.nextBytes(sal);
        byte[] hash = derivar(senha, sal, ITERACOES);
        Base64.Encoder b64 = Base64.getEncoder();
        return "pbkdf2$" + ITERACOES + "$" + b64.encodeToString(sal) + "$" + b64.encodeToString(hash);
    }

    public static boolean confere(String senha, String armazenado) {
        if (senha == null || armazenado == null) {
            return false;
        }
        String[] partes = armazenado.split("\\$");
        if (partes.length != 4 || !partes[0].equals("pbkdf2")) {
            return false;
        }
        try {
            int iter = Integer.parseInt(partes[1]);
            byte[] sal = Base64.getDecoder().decode(partes[2]);
            byte[] esperado = Base64.getDecoder().decode(partes[3]);
            return MessageDigest.isEqual(esperado, derivar(senha, sal, iter));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Mesmo custo de uma verificação real, para não revelar pelo tempo se o e-mail existe. */
    public static void gastarTempoDeVerificacao(String senha) {
        String ficticio = hashFicticio;
        if (ficticio == null || !ficticio.startsWith("pbkdf2$" + ITERACOES + "$")) {
            ficticio = gerarHash("senha-ficticia-para-tempo-constante");
            hashFicticio = ficticio;
        }
        confere(senha == null ? "" : senha, ficticio);
    }

    private static byte[] derivar(String senha, byte[] sal, int iter) {
        PBEKeySpec spec = new PBEKeySpec(senha.toCharArray(), sal, iter, TAMANHO_HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 indisponível nesta JVM.", e);
        } finally {
            spec.clearPassword();
        }
    }
}
