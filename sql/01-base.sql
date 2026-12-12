CREATE TABLE IF NOT EXISTS operacoes (
 id BIGINT PRIMARY KEY,
 valor NUMERIC(15,2) NOT NULL,
 criado_em TIMESTAMP NOT NULL
);

INSERT INTO operacoes(id,valor,criado_em)
SELECT gs, ((gs % 10000)+100)::numeric(15,2),
 TIMESTAMP '2026-01-01' + (gs % 1000)*INTERVAL '1 second'
FROM generate_series(1,1000000) gs
ON CONFLICT (id) DO NOTHING;

CREATE INDEX IF NOT EXISTS idx_operacoes_criado_em_id ON operacoes(criado_em,id);
ANALYZE operacoes;
