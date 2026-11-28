# syntax=docker/dockerfile:1

# ---- build: compila a interface (Node baixado pelo Maven) e gera o jar, rodando os testes
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml ./
COPY frontend/ frontend/
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 \
    --mount=type=cache,target=/root/.cache \
    mvn -B -q package

# ---- execução: só o JRE e o jar, rodando sem privilégios
FROM eclipse-temurin:21-jre
RUN groupadd --system conciliapay \
 && useradd --system --gid conciliapay --home-dir /app --shell /usr/sbin/nologin conciliapay \
 && mkdir -p /dados \
 && chown conciliapay:conciliapay /dados \
 && chmod 700 /dados
WORKDIR /app
COPY --from=build /app/target/conciliador-pagamentos-1.0.0-SNAPSHOT.jar /app/conciliapay.jar

ENV TZ=America/Sao_Paulo \
    PORT=8080 \
    CONCILIAPAY_DADOS=/dados \
    CONCILIAPAY_COOKIE_SEGURO=true \
    CONCILIAPAY_PROXY_CONFIAVEL=false

USER conciliapay
VOLUME /dados
EXPOSE 8080

# Sem curl na imagem: o bash abre a conexão e confere a resposta de /api/saude.
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /api/saude HTTP/1.0\r\n\r\n" >&3 && grep -q "\"ok\"" <&3'

CMD ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/conciliapay.jar", "servidor"]
