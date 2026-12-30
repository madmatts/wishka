# ADR 0002: Cloudflare Tunnel for a server without its own IPv4

- Status: proposed (accepted when the author merges it)
- Date: 2026-12-30
- Context: decision A (`early-access-runbook.md` §2.1) assumed a mikr.us VPS with its own public IPv4. mikr.us doesn't
  sell one: servers share an IPv4 with a few forwarded high ports and have their own IPv6. Let's Encrypt over port 80 and
  visitors with IPv4 only therefore can't reach the server directly.

## Decision

For the family test, Wishka runs on the author's existing mikr.us server (1 vCPU, 2 GB, Finland) behind a Cloudflare
Tunnel: one extra container, `cloudflared`, connects out to Cloudflare, which serves `https://wishka.pl`. It is an
optional overlay (`deploy/docker-compose.tunnel.yml`); the setup for a VPS with its own IPv4 is unchanged.

## Consequences

- **Privacy:** HTTPS ends at Cloudflare, so Cloudflare technically processes all traffic decrypted, passwords and
  reservations included. The privacy policy says so (`0.10.1`). This replaces "No Cloudflare proxy" in decision B.
- DNS moves from OVH to Cloudflare, with the mail records copied. Mail itself stays at OVH.
- No open web ports and no certificate on the server.
- Cloudflare must not cache anything: nginx sends `Cloudflare-CDN-Cache-Control: no-store`, otherwise deleted photos
  could stay in its cache.
- nginx takes the visitor's address from `CF-Connecting-IP`, so its port must never be published in this setup.
- One server shared with n8n: a break-in or lack of memory there also affects Wishka.

## Rejected

- **Cloudflare proxy to the server's IPv6:** needs IPv6 in Docker, open ports and an origin certificate.
- **Another VPS with its own IPv4:** simpler and more private, and the target before a public launch; not worth the cost
  for a family test.
