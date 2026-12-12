package br.com.exemplo.cresol;

import jakarta.persistence.*;
import org.hibernate.*;
import org.hibernate.query.SelectionQuery;
import java.sql.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Stream;

/** Material educacional independente. Não contém dados reais de cooperados. */
public final class Demonstracoes {
    private static final String URL = System.getenv().getOrDefault("DB_URL",
            "jdbc:postgresql://localhost:5432/cresol_demo");
    private static final String USER = System.getenv().getOrDefault("DB_USER", "demo");
    private static final String PASS = System.getenv().getOrDefault("DB_PASSWORD", "demo_local");
    private static final int FETCH = 500;

    record OperacaoDto(long id, BigDecimal valor) {
    }

    public static void main(String[] args) throws Exception {
        String modo = args.length == 0 ? "ajuda" : args[0];
        System.out.println("Java=" + System.getProperty("java.version") + " | demonstração=" + modo);
        switch (modo) {
            case "1.1" -> integral();
            case "1.2" -> paginar();
            case "1.3" -> jdbcIncremental1();
            case "2.1" -> jdbcIncremental2();
            case "2.2" -> hibernateScroll();
            case "2.2-lote" -> lotes();
            case "2.3" -> jpaStream(false);
            case "2.3-coletar" -> jpaStream(true);
            case "2.4-retencao" -> reterNaMemoria();
            case "2.4" -> jdbcIncremental3();
            default ->
                System.out.println("Modos: 1.1, 1.2, 1.3, 2.1, 2.2, 2.2-lote, 2.3, 2.3-coletar, 2.4, 2.4-retencao");
        }
    }

    static EntityManagerFactory emf() {
        Map<String, Object> p = new HashMap<>();
        p.put("jakarta.persistence.jdbc.url", URL);
        p.put("jakarta.persistence.jdbc.user", USER);
        p.put("jakarta.persistence.jdbc.password", PASS);
        p.put("jakarta.persistence.jdbc.driver", "org.postgresql.Driver");
        return Persistence.createEntityManagerFactory("cresol-demo", p);
    }
    // static void integral(){
    // try(EntityManagerFactory factory=emf(); EntityManager
    // em=factory.createEntityManager()){
    // long t=System.nanoTime();
    // List<Operacao> resultados=em.createQuery("select o from Operacao o order by
    // o.id",Operacao.class).getResultList();
    // System.out.printf("Materializados: %,d | %.2f
    // s%n",resultados.size(),(System.nanoTime()-t)/1e9);
    // System.out.println("Primeira operação fictícia:
    // "+resultados.getFirst().getId());
    // System.out.println("Heap utilizada aproximada:
    // "+((Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1048576)+"
    // MiB");
    // }
    // }

    static void integral() {

        System.out.println();
        System.out.println("=== LICAO 1.1 ===");
        System.out.println("Materializacao integral com JPA");
        System.out.println();

        System.out.println(
                "Java: " + System.getProperty("java.version"));

        System.out.println(
                "Heap maxima: " +
                        Runtime.getRuntime().maxMemory() / 1048576 +
                        " MiB");

        System.out.println(
                "PID: " + ProcessHandle.current().pid());

        // Pausa para conectar o VisualVM.
        System.out.println();
        System.out.println(
                "Aguardando 20 segundos para o VisualVM...");

        try {
            Thread.sleep(20000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                    "Demonstracao interrompida", e);
        }

        try (
                EntityManagerFactory factory = emf();
                EntityManager em = factory.createEntityManager()) {

            System.out.println();
            System.out.println(
                    "Iniciando consulta com getResultList()...");

            long inicio = System.nanoTime();

            // Materializa o resultado inteiro.
            List<Operacao> resultados = em.createQuery(
                    "SELECT o FROM Operacao o ORDER BY o.id",
                    Operacao.class).getResultList();

            double duracao = (System.nanoTime() - inicio) / 1e9;

            System.out.printf(
                    "Registros materializados: %,d%n",
                    resultados.size());

            System.out.printf(
                    "Duracao: %.2f segundos%n",
                    duracao);

            long heapUtilizada = Runtime.getRuntime().totalMemory()
                    - Runtime.getRuntime().freeMemory();

            System.out.println(
                    "Heap utilizada: " +
                            heapUtilizada / 1048576 +
                            " MiB");

            if (!resultados.isEmpty()) {
                System.out.println(
                        "Primeira operacao ficticia: " +
                                resultados.getFirst().getId());
            }
        }
    }

    static void paginar() throws Exception {
        try (Connection c = DriverManager.getConnection(URL, USER, PASS)) {
            testarPagina(c, "OFFSET", "select id,valor from operacoes order by id limit 50 offset 100000");
            testarPagina(c, "KEYSET", "select id,valor from operacoes where id > 100000 order by id limit 50");
            try (Statement st = c.createStatement();
                    ResultSet rs = st.executeQuery(
                            "select id,criado_em from operacoes order by criado_em,id limit 1 offset 8000")) {
                if (rs.next())
                    System.out.println("Chave composta de exemplo: " + rs.getTimestamp(2) + " / " + rs.getLong(1));
            }
        }
    }

    static void testarPagina(Connection c, String nome, String sql) throws SQLException {
        long t = System.nanoTime();
        long n = 0, last = 0;
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                n++;
                last = rs.getLong(1);
            }
        }
        System.out.printf("%s: %,d linhas, último ID %d, %.3f ms%n", nome, n, last, (System.nanoTime() - t) / 1e6);
    }

    static void jdbcIncremental1() throws Exception {
        long t = System.nanoTime(), total = 0;
        try (Connection c = DriverManager.getConnection(URL, USER, PASS)) {
            c.setReadOnly(true);
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("select id,valor from operacoes order by id",
                        ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
                    ps.setFetchSize(FETCH);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            OperacaoDto dto = new OperacaoDto(rs.getLong(1), rs.getBigDecimal(2));
                            if (dto.valor() == null)
                                throw new IllegalStateException("Valor ausente");
                            total++;
                            if (total % 200000 == 0) {

                                Runtime runtime = Runtime.getRuntime();

                                long heapUsada = runtime.totalMemory()
                                        - runtime.freeMemory();

                                System.out.printf(
                                        "Lidas: %,d | Heap: %.2f MB%n",
                                        total,
                                        heapUsada / (1024.0 * 1024.0));
                            }
                        }
                    }
                }
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                throw ex;
            }
        }
        System.out.printf("JDBC incremental: %,d linhas | %.2f s%n", total, (System.nanoTime() - t) / 1e9);
    }

    static void jdbcIncremental2() throws Exception {

        System.out.println();
        System.out.println("=== LICAO 2.1 ===");
        System.out.println("Cursor JDBC - leitura incremental");

        System.out.println(
                "Java: " + System.getProperty("java.version"));

        System.out.println(
                "PID: " + ProcessHandle.current().pid());

        System.out.println("FetchSize: " + FETCH);

        System.out.println(
                "Heap maxima: " +
                        Runtime.getRuntime().maxMemory() / 1048576 +
                        " MiB");

        // Pausa antes de abrir a conexao.
        // Exclusiva para monitoramento no VisualVM.
        System.out.println(
                "Aguardando 15 segundos para o VisualVM...");

        Thread.sleep(15000);

        long inicio = System.nanoTime();
        long total = 0;

        try (Connection c = DriverManager.getConnection(URL, USER, PASS)) {

            // Configuracao da conexao.
            c.setReadOnly(true);
            c.setAutoCommit(false);

            System.out.println("Conexao estabelecida.");
            System.out.println(
                    "AutoCommit: " + c.getAutoCommit());

            try {

                String sql = """
                        SELECT id, valor
                        FROM operacoes
                        ORDER BY id
                        """;

                // Consulta sequencial, somente leitura.
                try (PreparedStatement ps = c.prepareStatement(
                        sql,
                        ResultSet.TYPE_FORWARD_ONLY,
                        ResultSet.CONCUR_READ_ONLY)) {

                    ps.setFetchSize(FETCH);

                    System.out.println(
                            "Iniciando leitura com cursor...");

                    // Resultado fechado automaticamente.
                    try (ResultSet rs = ps.executeQuery()) {

                        while (rs.next()) {

                            OperacaoDto dto = new OperacaoDto(
                                    rs.getLong(1),
                                    rs.getBigDecimal(2));

                            // Processamento sem lista acumuladora.
                            if (dto.valor() == null) {
                                throw new IllegalStateException(
                                        "Valor ausente na operacao "
                                                + dto.id());
                            }

                            total++;

                            if (total % 200000 == 0) {

                                Runtime runtime = Runtime.getRuntime();

                                long heapUsada = runtime.totalMemory()
                                        - runtime.freeMemory();

                                System.out.printf(
                                        "Lidas: %,d | Heap: %.2f MiB%n",
                                        total,
                                        heapUsada / 1048576.0);
                            }
                        }
                    }
                }

                // O cursor ja foi fechado.
                c.commit();

                System.out.println(
                        "Transacao finalizada com commit.");

            } catch (Exception ex) {

                try {
                    c.rollback();

                    System.out.println(
                            "Transacao finalizada com rollback.");

                } catch (SQLException erroRollback) {
                    ex.addSuppressed(erroRollback);
                }

                throw ex;
            }
        }

        double duracao = (System.nanoTime() - inicio) / 1e9;

        System.out.println();
        System.out.println("=== RESULTADO FINAL ===");

        System.out.printf(
                "Total processado: %,d registros%n",
                total);

        System.out.printf(
                "Tempo de execucao: %.2f segundos%n",
                duracao);

        System.out.println(
                "ResultSet, PreparedStatement e Connection encerrados.");
    }

    static void jdbcIncremental3() throws Exception {

        System.out.println();
        System.out.println("=== LICAO 2.4 ===");
        System.out.println("Diagnostico: leitura incremental");

        System.out.println(
                "PID: " + ProcessHandle.current().pid());

        System.out.println("FetchSize: " + FETCH);

        System.out.println(
                "Heap maxima: " +
                        Runtime.getRuntime().maxMemory() / 1048576 +
                        " MiB");

        // Pausa somente para conectar o VisualVM.
        Thread.sleep(15000);

        long inicio = System.nanoTime();
        long total = 0;

        try (Connection c = DriverManager.getConnection(URL, USER, PASS)) {

            c.setReadOnly(true);
            c.setAutoCommit(false);

            try {

                String sql = """
                        SELECT id, valor
                        FROM operacoes
                        ORDER BY id
                        """;

                try (PreparedStatement ps = c.prepareStatement(
                        sql,
                        ResultSet.TYPE_FORWARD_ONLY,
                        ResultSet.CONCUR_READ_ONLY)) {

                    ps.setFetchSize(FETCH);

                    try (ResultSet rs = ps.executeQuery()) {

                        while (rs.next()) {

                            OperacaoDto dto = new OperacaoDto(
                                    rs.getLong(1),
                                    rs.getBigDecimal(2));

                            if (dto.valor() == null) {
                                throw new IllegalStateException(
                                        "Valor ausente: " + dto.id());
                            }

                            total++;

                            if (total % 200000 == 0) {

                                Runtime r = Runtime.getRuntime();

                                double heap = (r.totalMemory()
                                        - r.freeMemory())
                                        / 1048576.0;

                                System.out.printf(
                                        "Processadas: %,d | Heap: %.2f MiB%n",
                                        total, heap);
                            }
                        }
                    }
                }

                c.commit();

            } catch (Exception ex) {

                try {
                    c.rollback();
                } catch (SQLException erroRollback) {
                    ex.addSuppressed(erroRollback);
                }

                throw ex;
            }
        }

        double duracao = (System.nanoTime() - inicio) / 1e9;

        System.out.printf(
                "Total: %,d | Tempo: %.2f s%n",
                total, duracao);

        System.out.println(
                "Conexao e transacao encerradas.");
    }

    static void hibernateScroll() {
        try (EntityManagerFactory factory = emf();
                Session session = factory.unwrap(SessionFactory.class).openSession()) {
            Transaction tx = session.beginTransaction();
            long n = 0;
            try {
                SelectionQuery<Operacao> q = session.createSelectionQuery("select o from Operacao o order by o.id",
                        Operacao.class);
                q.setReadOnly(true);
                q.setFetchSize(FETCH);
                try (ScrollableResults<Operacao> cursor = q.scroll(ScrollMode.FORWARD_ONLY)) {
                    while (cursor.next()) {
                        Operacao o = cursor.get();
                        if (o.getValor() == null)
                            throw new IllegalStateException();
                        session.detach(o);
                        n++;
                        if (n % 200000 == 0)
                            System.out.println("Processadas: " + n);
                    }
                }

                // // Exemplo conceitual de escrita em lotes.
                // // Executar em uma rotina de escrita separada.

                // session.persist(novaOperacao);

                // if (pendentes == 100) {
                // session.flush();
                // session.clear();
                // pendentes = 0;
                // }

                // // Ao final, sincronizar registros residuais.
                // if (pendentes > 0) {
                // session.flush();
                // session.clear();
                // }
                tx.commit();
                System.out.println("ScrollableResults: " + n);
            } catch (RuntimeException ex) {
                if (tx.isActive())
                    tx.rollback();
                throw ex;
            }
        }
    }

    static void jpaStream(boolean coletar) {

        System.out.println();
        System.out.println("=== LICAO 2.3 ===");
        System.out.println("JPA Stream com Hibernate");

        System.out.println(
                "Modo: " + (coletar ? "toList()" : "forEach()"));

        System.out.println(
                "Java: " + System.getProperty("java.version"));

        System.out.println(
                "PID: " + ProcessHandle.current().pid());

        System.out.println("FetchSize: " + FETCH);

        System.out.println(
                "Heap maxima: " +
                        Runtime.getRuntime().maxMemory() / 1048576 +
                        " MiB");

        // Limite de seguranca somente para a demonstracao.
        final int LIMITE_COLETA = 50_000;

        System.out.println(
                "Aguardando 12 segundos para o VisualVM...");

        try {
            Thread.sleep(12000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                    "Demonstracao interrompida", e);
        }

        long inicio = System.nanoTime();

        try (
                EntityManagerFactory factory = emf();
                EntityManager em = factory.createEntityManager()) {

            EntityTransaction tx = em.getTransaction();
            tx.begin();

            try {

                // Hibernate como provedor JPA.
                Session session = em.unwrap(Session.class);

                SelectionQuery<Operacao> query = session.createSelectionQuery(
                        "SELECT o FROM Operacao o ORDER BY o.id",
                        Operacao.class);

                query.setReadOnly(true);
                query.setFetchSize(FETCH);

                if (coletar) {

                    // Limita a lista apenas para a gravacao.
                    query.setMaxResults(LIMITE_COLETA);
                }

                try (Stream<Operacao> stream = query.getResultStream()) {

                    if (coletar) {

                        System.out.println(
                                "Materializando resultados com toList()...");

                        List<Operacao> lista = stream.toList();

                        System.out.printf(
                                "Lista materializada: %,d entidades%n",
                                lista.size());

                        exibirHeapJpa();

                    } else {

                        System.out.println(
                                "Processando com forEach()...");

                        long[] total = { 0 };

                        stream.forEach(operacao -> {

                            if (operacao.getValor() == null) {
                                throw new IllegalStateException(
                                        "Valor ausente: " +
                                                operacao.getId());
                            }

                            // Remove a entidade do contexto.
                            em.detach(operacao);

                            total[0]++;

                            if (total[0] % 200000 == 0) {

                                System.out.printf(
                                        "Processadas: %,d%n",
                                        total[0]);

                                exibirHeapJpa();
                            }
                        });

                        System.out.printf(
                                "Stream processado: %,d registros%n",
                                total[0]);
                    }
                }

                // Fecha o Stream antes do commit.
                tx.commit();

                System.out.println(
                        "Transacao finalizada com commit.");

            } catch (RuntimeException e) {

                if (tx.isActive()) {
                    try {
                        tx.rollback();
                    } catch (RuntimeException erroRollback) {
                        e.addSuppressed(erroRollback);
                    }
                }

                throw e;
            }
        }

        double segundos = (System.nanoTime() - inicio) / 1e9;

        System.out.printf(
                "Tempo total: %.2f segundos%n",
                segundos);

        System.out.println(
                "Stream, EntityManager e recursos encerrados.");
    }

    private static void exibirHeapJpa() {

        Runtime runtime = Runtime.getRuntime();

        long heapUsada = runtime.totalMemory() - runtime.freeMemory();

        System.out.printf(
                "Heap utilizada: %.2f MiB%n",
                heapUsada / 1048576.0);
    }

    static void lotes() {
        // Demonstra a lógica do lote residual sem gravar dados no banco.
        // Para escrita real, usar Session persist/flush/clear em transação separada.
        int tamanho = 100, processados = 0;
        List<Integer> pendentes = new ArrayList<>();
        for (int id = 1; id <= 245; id++) {
            pendentes.add(id);
            if (pendentes.size() == tamanho) {
                processados += pendentes.size();
                System.out.println("Lote cheio: " + pendentes.size());
                pendentes.clear();
            }
        }
        if (!pendentes.isEmpty()) {
            processados += pendentes.size();
            System.out.println("Lote residual: " + pendentes.size());
            pendentes.clear();
        }
        System.out.println("Total processado: " + processados);
    }

    static void reterNaMemoria() throws Exception {

        System.out.println();
        System.out.println("=== LICAO 2.4 ===");
        System.out.println("Diagnostico: retencao de objetos");

        System.out.println(
                "PID: " + ProcessHandle.current().pid());

        System.out.println(
                "Heap maxima: " +
                        Runtime.getRuntime().maxMemory() / 1048576
                        + " MiB");

        final int LIMITE = 200_000;

        List<OperacaoDto> todos = new ArrayList<>();

        System.out.println(
                "Aguardando 15 segundos para o VisualVM...");

        Thread.sleep(15000);

        long inicio = System.nanoTime();

        try (Connection c = DriverManager.getConnection(URL, USER, PASS)) {

            c.setReadOnly(true);
            c.setAutoCommit(false);

            try {
                String sql = """
                        SELECT id, valor
                        FROM operacoes
                        ORDER BY id
                        LIMIT ?
                        """;

                try (PreparedStatement ps = c.prepareStatement(
                        sql,
                        ResultSet.TYPE_FORWARD_ONLY,
                        ResultSet.CONCUR_READ_ONLY)) {

                    ps.setInt(1, LIMITE);
                    ps.setFetchSize(FETCH);

                    try (ResultSet rs = ps.executeQuery()) {

                        while (rs.next()) {

                            todos.add(
                                    new OperacaoDto(
                                            rs.getLong(1),
                                            rs.getBigDecimal(2)));

                            if (todos.size() % 50000 == 0) {

                                Runtime r = Runtime.getRuntime();

                                double heap = (r.totalMemory()
                                        - r.freeMemory())
                                        / 1048576.0;

                                System.out.printf(
                                        "Retidos: %,d | Heap: %.2f MiB%n",
                                        todos.size(), heap);
                            }
                        }
                    }
                }

                c.commit();

            } catch (Exception ex) {
                try {
                    c.rollback();
                } catch (SQLException erroRollback) {
                    ex.addSuppressed(erroRollback);
                }
                throw ex;
            }
        }

        double duracao = (System.nanoTime() - inicio) / 1e9;

        System.out.printf(
                "Objetos retidos: %,d%n",
                todos.size());

        System.out.printf(
                "Tempo de leitura: %.2f segundos%n",
                duracao);

        // Mantem a colecao acessivel durante a observacao.
        System.out.println(
                "Observando memoria por 15 segundos...");

        Thread.sleep(15000);

        // Uso da lista impede sua eliminacao prematura.
        System.out.println(
                "Verificacao final: " + todos.size());

        System.out.println(
                "Recursos JDBC encerrados.");
    }
}
