# AWS Deployment & Scaling Guide — BuzzerX

## Recommended Production Topology

- **Compute**: 1–2x AWS EC2 (`t3.medium` or `c6i.large`) running Docker Compose or ECS Fargate behind an **Application Load Balancer (ALB)** with ACM TLS certificate (HTTPS/WSS).
- **Database**: **AWS RDS MySQL 8.0** (Multi-AZ for HA, automated backups enabled, encrypted at rest, `max_connections >= 300`).
- **Real-Time State**: **AWS ElastiCache Redis 7** (cluster/replication group) with `APP_REDIS_ENABLED=true`.
- **Backups**: RDS automated snapshots + optional daily `deploy/aws/backup-db.sh` export to S3 with AES-256 encryption.
- **Monitoring**: Spring Actuator `/actuator/health` & `/actuator/metrics` wired to CloudWatch Agent or Prometheus/Grafana.

## Security Checklist

1. Set a cryptographically random `JWT_SECRET` (64+ characters) in AWS Secrets Manager / `.env`.
2. Change `ADMIN_PASSWORD` before first launch.
3. Place RDS and ElastiCache in **private subnets** allowing ingress only from the EC2/backend security group.
4. Restrict EC2 security group ingress to `443` (HTTPS), `80` (redirect), and restricted SSH (`22`).
5. Set `CORS_ALLOWED_ORIGINS` strictly to your production domain (e.g. `https://buzzerx.yourdomain.com`).
6. Keep `DB_URL` using SSL/TLS to RDS (`useSSL=true&requireSSL=true`).
