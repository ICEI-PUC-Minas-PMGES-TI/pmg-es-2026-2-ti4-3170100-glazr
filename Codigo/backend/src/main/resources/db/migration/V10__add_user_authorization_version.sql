ALTER TABLE users
    ADD COLUMN authorization_version BIGINT NOT NULL DEFAULT 0;

-- O principal serializado passa a carregar a versão de autorização.
-- Sessões antigas são encerradas no upgrade para exigir uma autenticação compatível.
DELETE FROM spring_session;
