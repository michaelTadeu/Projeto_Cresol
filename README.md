# Projeto demonstrativo independente — Java 25 | Cresol

**Atenção:** ESTE ZIP FOI CRIADO PARA APOIAR AS GRAVAÇÕES. **Não é** uma cópia, substituto validado, nem fork do repositório `cursor-insert-batch-exemplo` cedido pela Cresol. Compare-o com o repositório oficial antes de gravar.

## Requisitos
- JDK 25; VS Code com Extension Pack for Java; Maven 3.9+; Docker Compose opcional; VisualVM/JConsole.
- PostgreSQL local em porta 5432; dados de demonstração fictícios.
- Maven com acesso às dependências; sem isso a compilação não foi validada neste ambiente.

## Preparar em VS Code
1. File > Open Folder > `Projeto_Java25_Cresol_Demos`.
2. Terminal > New Terminal. Execute `java -version` e `mvn -version` (confirmar 25).
3. Suba o PostgreSQL: `docker compose up -d` (1.000.000 linhas; primeiro boot pode levar algum tempo).
4. Execute `mvn -q -DskipTests package`.
5. Execute `mvn -q exec:java "-Dexec.args=1.2"`, substituindo pelo modo de cada vídeo.
6. Para heap pequena, prefira lançar a classe empacotada com classpath explícito ou usar `MAVEN_OPTS=-Xmx256m` ao executar o plugin; essa configuração também afeta o Maven. Grave com heap suficiente para abrir a IDE e VisualVM.

## Modos e aulas
- `1.1`: JPA getResultList, MATERIALIZAÇÃO integral, risco de OOM em heap pequena (atenção: pode falhar propositalmente).
- `1.2`: duas consultas paginadas e tempo do cliente; executar também o SQL `EXPLAIN` no terminal SQL.
- `1.3`: JDBC ResultSet sequencial e fetchSize 500 (introdução).
- `2.1`: mesmo mecanismo JDBC com foco em recursos e transações; compare com fetchSize 0 em ensaio separado.
- `2.2`: Hibernate scroll + detach. `2.2-lote`: demonstra 100 + 100 + 45, sem gravar no banco.
- `2.3`: JPA getResultStream (`2.3-coletar` materializa lista para o contraste).
- `2.4`: JDBC incremental ou `2.4-retencao`; no subprojeto Quarkus, Agroal e Micrometer.

## Aula 2.4 — Quarkus/Agroal
No VS Code, abra `quarkus-agroal` em outra janela ou use o terminal da pasta:
`mvn quarkus:dev`
Acesse `http://localhost:8080/diagnostico/executar?modo=incremental&limite=1000`.
Para simular disputa por duas conexões, faça **3 requisições simultâneas** a `?modo=pool&limite=1000`.
Métricas: `http://localhost:8080/q/metrics`. Confirme os nomes efetivos das métricas Agroal no endpoint da versão utilizada.
O `Thread.sleep` é didático e NUNCA deve ser apresentado como prática de produção.

## Segurança e fidelidade experimental
- NUNCA colocar dados reais de cooperados, credenciais pessoais ou links internos na gravação.
- Credenciais do Compose são apenas locais, NÃO de produção.
- Não afirmar que OOM sempre ocorre nem que `Stream` sempre reduz memória.
- `fetchSize` não é tamanho do lote de escrita. `flush()` não equivale a `commit()`.
- Cursores não garantem snapshot consistente. Não execute commit no meio do consumo do cursor.
- Java 25, Hibernate 7.4.18.Final, pgJDBC 42.7.15 e Quarkus 3.40.2 são versões de referência a testar em conjunto e comparar com o repositório oficial.
- Os fontes foram revisados estaticamente, mas NÃO COMPILADOS/EXECUTADOS neste ambiente (Java local 21, Maven indisponível).

## Artefatos a capturar
- 1.1: `M1_L1_VisualVM_Heap_LeituraIntegral.png` e log com parâmetros de heap/volume.
- 1.2: `M1_L2_Explain_Offset.txt`, `M1_L2_Explain_Keyset.txt`.
- 2.1: `M2_L1_Heap_Incremental.png`.
- 2.2: `M2_L2_Heap_Com_Sem_Retencao.png`.
- 2.3: `M2_L3_Stream_Comparacao.png`.
- 2.4: `M2_L4_Heap_GC.png`, `M2_L4_Agroal_Metricas.txt`.
