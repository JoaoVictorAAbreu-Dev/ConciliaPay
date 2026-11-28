package br.com.conciliador.web.conta;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Conta de acesso à interface web.
 *
 * @param id        identificador estável (8 caracteres hexadecimais)
 * @param email     e-mail em minúsculas, usado no login
 * @param nome      nome exibido na interface e no histórico
 * @param papel     {@link Papel#ADMIN} administra usuários e configurações; {@link Papel#OPERADOR} só concilia
 * @param ativo     contas desativadas não entram
 * @param hashSenha hash PBKDF2 ({@link Senhas})
 */
public record Usuario(String id, String email, String nome, Papel papel, boolean ativo, String hashSenha) {

    public enum Papel { ADMIN, OPERADOR }

    public boolean admin() {
        return papel == Papel.ADMIN;
    }

    /** Versão pública, sem o hash da senha. */
    public Map<String, Object> paraJson() {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", id);
        json.put("email", email);
        json.put("nome", nome);
        json.put("papel", papel);
        json.put("ativo", ativo);
        return json;
    }

    public Usuario comAtivo(boolean novo) {
        return new Usuario(id, email, nome, papel, novo, hashSenha);
    }

    public Usuario comHash(String novo) {
        return new Usuario(id, email, nome, papel, ativo, novo);
    }

    public Usuario comPapel(Papel novo) {
        return new Usuario(id, email, nome, novo, ativo, hashSenha);
    }

    public Usuario comNome(String novo) {
        return new Usuario(id, email, novo, papel, ativo, hashSenha);
    }
}
