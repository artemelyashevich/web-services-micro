CREATE DATABASE identity;
CREATE USER identity_ms WITH ENCRYPTED PASSWORD 'identity_ms_pass';
GRANT ALL PRIVILEGES ON DATABASE identity TO identity_ms;
\c identity
GRANT ALL ON SCHEMA public TO identity_ms;

CREATE DATABASE communication;
CREATE USER communication_ms WITH ENCRYPTED PASSWORD 'communication_ms_pass';
GRANT ALL PRIVILEGES ON DATABASE communication TO communication_ms;
\c communication
GRANT ALL ON SCHEMA public TO communication_ms;
