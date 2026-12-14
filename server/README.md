# Goblin VPN crash reporter

Простой HTTP-приемник отчетов об ошибках.

```bash
docker compose up -d
curl http://127.0.0.1:8080/health
```

Приемник сохраняет отчеты в SQLite `crash_reports.sqlite3`.
Разворачивайте его только через HTTPS и ограничьте доступ сетью/reverse proxy.
