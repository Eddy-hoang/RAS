# Application Protocol Specifications (SRAP Protocol v1)

## 1. 12-Byte Fixed Binary Header
```text
┌──────────────┬──────────────┬──────────────┬────────────────────────┐
│ MAGIC / VER  │ PAYLOAD SIZE │ TYPE / CHAN  │        PAYLOAD         │
│   4 bytes    │   4 bytes    │   4 bytes    │  N bytes (0 <= N <=16M)│
└──────────────┴──────────────┴──────────────┴────────────────────────┘
```

- **MAGIC (2 bytes)**: `0x5352` ("SR")
- **VERSION (1 byte)**: `0x01`
- **RESERVED (1 byte)**: `0x00`
- **PAYLOAD SIZE (4 bytes)**: Big-endian integer specifying exact payload length N. Max limit: 16 MB.
- **FRAME TYPE (2 bytes)**: High 16 bits = `CONTROL` (`0x0001`), `DATA` (`0x0002`), `HEARTBEAT` (`0x0003`), `CLOSE` (`0x0004`).
- **COMMAND TYPE (2 bytes)**: Low 16 bits specifying RPC command opcode.

## 2. Channel Architecture
- **Control Channel**: TCP/TLS connection carrying JSON payloads for authentication, heartbeats, process management, and file metadata.
- **Data Channel**: TCP/TLS connection carrying raw binary payloads bound to a session token for file chunks and 64x64 screen delta tiles.

## 3. Session State Machine
`CONNECTING` → `AUTHENTICATED` → `ACTIVE` → `STALE` → `CLOSED`

## 4. History on PostgreSQL

Use PostgreSQL 18 on Windows. In psql as an administrator, run these commands once for a dedicated database.

```sql
CREATE ROLE ras LOGIN;
\password ras
CREATE DATABASE ras OWNER ras;
```

Start the packaged server in PowerShell. The server applies the idempotent history.sql on startup.
Only the server needs database credentials. Without RAS_DB_URL the file audit remains available and History is disabled.

```powershell
$env:RAS_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/ras'
$env:RAS_DB_USER = 'ras'
$env:RAS_DB_PASSWORD = (Get-Credential -UserName ras -Message 'PostgreSQL').GetNetworkCredential().Password
try { java -jar server/target/server-1.0-SNAPSHOT.jar }
finally { Remove-Item Env:RAS_DB_PASSWORD }
```

Deploy server first, then console and agent. Older peers can continue using existing frames.
The new history messages use JSON over the existing TCP framing.

- HISTORY_REQUEST (0x0601) opens a separate loopback connection with one CONTROL frame. The query carries client (literal substring), category (All, Connection, Application or Console), from (inclusive), until (exclusive) in epoch milliseconds and beforeId (exclusive).
- HISTORY_RESPONSE (0x0602) returns up to 101 events by descending insertion ID. The console displays 100 and uses the last displayed ID as the next cursor. ERROR_RESPONSE indicates unavailable storage. Any local process can query this endpoint.
- APPLICATION_USAGE (0x0603) is a DATA frame from a connected agent with app (executable basename) and durationMs. Choose the running process locally and press Start timer. Stop and share or process exit sends one report. Closing the window cancels. Duration measures elapsed runtime of the selected process. The date filter uses the time the server received the report.
- Connection rows record observed connect and disconnect events. Console rows describe routing outcomes. Forwarded indicates successful dispatch. Agent names are self-reported. Abrupt server termination can leave a connection without a disconnect event. Failed database writes are logged and skipped.

To disable persistence, unset RAS_DB_URL and restart the server. Existing rows stay in ras_history.
For integration tests use a separate RAS_TEST_DB_URL with the same credential variables and run mvn -pl server -am test.
