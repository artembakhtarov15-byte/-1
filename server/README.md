# Goblin VPN crash reporter

Простой HTTP-приемник отчетов об ошибках.

```bash
docker compose up -d
curl http://127.0.0.1:8080/health
```

Production:

```bash
docker compose -f docker-compose.yml up -d
```

Обязательно ставьте reverse proxy c HTTPS и заголовками:

- `Authorization: Bearer <token>`;
- `CRASH_REPORT_TOKEN=<token>`;
- `CRASH_REPORT_RATE_LIMIT=30`;
- не сохраняйте `source_ip`;
- ограничьте доступ к SQLite и Docker socket.

Приемник сохраняет отчеты в SQLite `crash_reports.sqlite3`.
Разворачивайте его только через HTTPS и ограничьте доступ сетью/reverse proxy.
