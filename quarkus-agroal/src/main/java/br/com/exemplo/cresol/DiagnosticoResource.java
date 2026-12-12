package br.com.exemplo.cresol;

import io.agroal.api.AgroalDataSource;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import java.sql.*;
import java.util.*;
import io.agroal.api.AgroalDataSource;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

@Path("/diagnostico")
@Produces(MediaType.TEXT_PLAIN)
public class DiagnosticoResource {
    @Inject
    AgroalDataSource dataSource;

    @GET
    @Blocking
    @Path("/executar")
    public String executar(@QueryParam("modo") @DefaultValue("incremental") String modo,
            @QueryParam("limite") @DefaultValue("1000") int limite) throws Exception {
        if (!Set.of("incremental", "acumular", "pool").contains(modo))
            throw new BadRequestException("modo inválido");
        if (limite < 1 || limite > 1000000)
            throw new BadRequestException("limite fora do intervalo");
        List<Long> retidos = "acumular".equals(modo) ? new ArrayList<>() : null;
        long total = 0;
        try (Connection c = dataSource.getConnection()) {
            c.setReadOnly(true);
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("select id from operacoes order by id limit ?",
                        ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
                    ps.setFetchSize(500);
                    ps.setInt(1, limite);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            long id = rs.getLong(1);
                            if (retidos != null)
                                retidos.add(id);
                            total++;
                        }
                    }
                }
                if ("pool".equals(modo))
                    Thread.sleep(3000); // laboratório: mantém conexão ocupada intencionalmente
                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        }
        return "modo=" + modo + "; registros=" + total + "; retidos=" + (retidos == null ? 0 : retidos.size());
    }

    @GET
    @Path("/pool-status")
    public String poolStatus() {

        var metricas = dataSource.getMetrics();

        return String.format(
                "ativas=%d; disponiveis=%d; aguardando=%d",
                metricas.activeCount(),
                metricas.availableCount(),
                metricas.awaitingCount());
    }
}
