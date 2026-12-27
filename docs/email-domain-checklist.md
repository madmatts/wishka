# Email domain checklist (`wishka.pl`, OVH mail, D-29)

Mail goes out from `no-reply@wishka.pl` through OVH's SMTP. Setup of the mailbox: `early-access-runbook.md` §2.0, §2.3.

| Check | Command or place | Expected |
|---|---|---|
| MX | `dig +short MX wishka.pl` | OVH servers |
| SPF | `dig +short TXT wishka.pl` | exactly **one** `v=spf1` record, with `include:mx.ovh.com` |
| DKIM | OVH panel → Emails → the domain | on; a delivered message shows `dkim=pass` |
| DMARC | `dig +short TXT _dmarc.wishka.pl` | `v=DMARC1; p=none; rua=mailto:<your address>` |
| Return-Path | source of a delivered message | an address on `wishka.pl`, so SPF counts for DMARC |

## Test
1. Get an address from mail-tester.com and register an account with it, so that a real verification email is scored.
   The goal is at least 9/10. Delete the test account afterwards.
2. Send one to Gmail and one to a Polish mailbox (WP, Onet or Interia): inbox, not spam.
3. In Gmail "Show original": `spf=pass`, `dkim=pass`, `dmarc=pass`.

## Tightening DMARC
1. `p=none` for 2 to 4 weeks. Read the reports: only OVH should send for the domain, and all of it should pass.
2. `p=quarantine; pct=25`, a week later `pct=100`.
3. `p=reject` is optional, when the reports stay clean.
