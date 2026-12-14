# Staging server runbook

Staging deployment feature (design: `planning/sprint08-hardening/staging-deployment/design.md`, §5.1–§5.7).
The owner runs these steps; Claude never receives a server password, private key or application secret. After each
step, paste the output of its **Check** block into the conversation (it shows no secret).

Placeholders: `<host>` = the server's IPv4 address, `<you>` = your sudo user name, `<sha>` = a full 40-character
commit SHA on `main`.

Staging has no domain for now (owner decision 2026-12-11): the site is `https://<host>/` with a Let's Encrypt
certificate for the IP address. When a domain is bought later, set `STAGING_HOST` to the host name, add a DNS `A`
record to `<host>`, and recreate the web container (step 10); nothing else changes.

Never run `docker compose down -v` on the server: it deletes the database (design §5.7, owner hard rule 3).

---

## 0. Before paying (task T08)

On the VinaHost Cheap-SSD4 order page (decision D-1), check and note in the conversation:

- Ubuntu 24.04 LTS is offered as the operating system, on KVM, `x86_64`.
- The data-centre city (must be in Vietnam, OD-32).
- What an individual has to provide to sign up.

No domain to buy (owner decision 2026-12-11). The server needs a public IPv4 address that stays the same (the
certificate is issued for it).

**Check:** the order confirmation shows one fixed public IPv4 address; note it in the conversation as `<host>`.

## 1. First login and a named sudo user

```bash
# On your machine (WSL), once: a personal key for logging in (not the CI key of step 7).
ssh-keygen -t ed25519 -C "faircourt-staging-admin" -f ~/.ssh/faircourt_staging_admin

# Log in with what the provider gave you, then on the server:
adduser <you>
usermod -aG sudo <you>
install -d -m 700 -o <you> -g <you> /home/<you>/.ssh
# paste the content of ~/.ssh/faircourt_staging_admin.pub into:
nano /home/<you>/.ssh/authorized_keys
chown <you>:<you> /home/<you>/.ssh/authorized_keys && chmod 600 /home/<you>/.ssh/authorized_keys
timedatectl set-timezone Asia/Ho_Chi_Minh
```

In a **second** terminal, check that `ssh -i ~/.ssh/faircourt_staging_admin <you>@<host>` and `sudo -v` work before
going on. Keep the first session open until step 2 is checked.

## 2. SSH by key only

```bash
sudo tee /etc/ssh/sshd_config.d/10-faircourt.conf > /dev/null <<'EOF'
# FairCourt staging (RUNBOOK step 2). Files in sshd_config.d are read in name order and the first value wins,
# so this file comes before any 50-cloud-init.conf from the provider's image.
PermitRootLogin no
PasswordAuthentication no
KbdInteractiveAuthentication no
EOF
sudo sshd -t && sudo systemctl reload ssh
```

**Check:** `sudo sshd -T | grep -E '^(permitrootlogin|passwordauthentication|kbdinteractiveauthentication) '`
→ `permitrootlogin no`, `passwordauthentication no`, `kbdinteractiveauthentication no`. Then log in again with the key
in a new terminal.

## 3. Firewall

```bash
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw allow 443/udp
sudo ufw enable
```

Docker's published ports are not filtered by `ufw`; the real protection is that only the `web` (Caddy) container
publishes ports (design §5.1, AC-02).

**Check:** `sudo ufw status verbose` → `22/tcp (OpenSSH)`, `80/tcp`, `443/tcp`, `443/udp` allowed, nothing else.

## 4. Automatic security updates and reboot at 04:00

```bash
sudo apt update && sudo apt install -y unattended-upgrades
sudo tee /etc/apt/apt.conf.d/52faircourt-reboot > /dev/null <<'EOF'
// FairCourt staging (RUNBOOK step 4): reboot after updates that need it, at 04:00 Vietnam time.
Unattended-Upgrade::Automatic-Reboot "true";
Unattended-Upgrade::Automatic-Reboot-Time "04:00";
EOF
```

**Check:** `apt-config dump | grep -E 'Automatic-Reboot'` → `"true"` and `"04:00"`;
`systemctl is-enabled unattended-upgrades` → `enabled`; `timedatectl | grep 'Time zone'` → `Asia/Ho_Chi_Minh`.

## 5. Docker Engine and the Compose plugin

Install from Docker's own apt repository, following <https://docs.docker.com/engine/install/ubuntu/> exactly as the
page says on the day you do it (packages `docker-ce`, `docker-ce-cli`, `containerd.io`, `docker-buildx-plugin`,
`docker-compose-plugin`). Do not use the `docker.io` package from Ubuntu or a convenience script.

**Check:** `docker version --format '{{.Server.Version}}'`, `docker compose version`, `uname -m` (must be `x86_64`).
The versions are recorded in `implement.md`.

## 6. Docker log rotation

```bash
sudo tee /etc/docker/daemon.json > /dev/null <<'EOF'
{
  "log-driver": "json-file",
  "log-opts": { "max-size": "10m", "max-file": "5" }
}
EOF
sudo systemctl restart docker
```

This also sets how long the host-action audit lines are kept (Security baseline §5.5): until rotated out.

**Check:** `docker info --format '{{.LoggingDriver}}'` → `json-file`; `cat /etc/docker/daemon.json`.

## 7. The `deploy` user and the CI key

```bash
# On your machine (WSL): a key made only for GitHub Actions. No passphrase (CI cannot type one).
ssh-keygen -t ed25519 -N '' -C "faircourt-ci-deploy" -f ~/.ssh/faircourt_ci_deploy
```

On the server:

```bash
sudo adduser --disabled-password --gecos "" deploy
sudo usermod -aG docker deploy      # note: the docker group is equivalent to root on this machine
sudo install -d -m 700 -o deploy -g deploy /home/deploy/.ssh
# One line: the forced command, then the content of ~/.ssh/faircourt_ci_deploy.pub
sudo tee /home/deploy/.ssh/authorized_keys > /dev/null <<'EOF'
command="/opt/faircourt/deploy.sh",restrict ssh-ed25519 AAAA...paste...the...public...key... faircourt-ci-deploy
EOF
sudo chown deploy:deploy /home/deploy/.ssh/authorized_keys && sudo chmod 600 /home/deploy/.ssh/authorized_keys
```

The private key `~/.ssh/faircourt_ci_deploy` goes into the GitHub environment `staging` in task T11, and nowhere else.

**Check** (after step 9, when `deploy.sh` exists), from WSL:
`ssh -i ~/.ssh/faircourt_ci_deploy deploy@<host>` and `ssh -i ~/.ssh/faircourt_ci_deploy deploy@<host> 'id'` →
both print `deploy.sh: refused. …` and close; no shell.

## 8. Folders and secrets

```bash
sudo install -d -m 770 -o root -g deploy /opt/faircourt
sudo install -d -m 755 -o root -g root /opt/faircourt/initdb
sudo install -d -m 750 -o root -g deploy /opt/faircourt/secrets
sudo install -d -m 700 -o deploy -g deploy /var/backups/faircourt

# Everything inside one root shell: your own user cannot open the secrets folder.
sudo sh -c '
  set -e
  cd /opt/faircourt/secrets
  umask 077
  for name in postgres_password \
      fc_auth_app_password fc_auth_migrate_password fc_player_app_password fc_player_migrate_password \
      fc_playmatch_app_password fc_playmatch_migrate_password fc_rating_app_password fc_rating_migrate_password \
      internal_token_secret demo_password; do
    [ -e "$name" ] || openssl rand -base64 48 > "$name"
  done
  chown root:deploy ./*
  chmod 444 ./*
'
```

Why `444`: a secret file is mounted into the container with the same permission bits, and the containers read it as
different users (the services as `10001`, Postgres's role script as `postgres`). The folder (`750`, group `deploy`)
keeps every other user of the server out.

Copy each value into your password manager (`sudo cat /opt/faircourt/secrets/<name>`). `demo_password` is the
password of the demo accounts on staging (`host@faircourt.local`, `player1…8@faircourt.local`); the others are only
needed to recover the server. None of them ever goes into GitHub, a chat or a file in the repository.

**Check:** `sudo ls -l /opt/faircourt/secrets` → 11 files, `-r--r--r-- root deploy`, each 65 bytes;
`stat -c '%a %U:%G' /opt/faircourt/secrets` → `750 root:deploy`.

## 9. Files from the repository

From WSL, in the repository at the commit you are deploying:

```bash
scp -i ~/.ssh/faircourt_staging_admin deploy/staging/compose.yaml deploy/staging/env.example \
  deploy/staging/deploy.sh deploy/staging/backup.sh deploy/staging/restore-test.sh \
  postgres/init/02-service-roles.sh <you>@<host>:/tmp/
```

On the server:

```bash
cd /tmp
sudo install -m 644 -o root -g root compose.yaml /opt/faircourt/compose.yaml
sudo install -m 755 -o root -g root deploy.sh backup.sh restore-test.sh /opt/faircourt/
sudo install -m 755 -o root -g root 02-service-roles.sh /opt/faircourt/initdb/02-service-roles.sh
sudo install -m 640 -o deploy -g deploy env.example /opt/faircourt/.env
sudo -u deploy nano /opt/faircourt/.env      # STAGING_HOST=<host>, IMAGE_TAG=<sha>, uncomment ACME_CA
rm compose.yaml env.example deploy.sh backup.sh restore-test.sh 02-service-roles.sh
```

Repeat this step whenever one of these files changes in the repository (deploys change only images).

**Check:** `sudo ls -l /opt/faircourt /opt/faircourt/initdb` and
`sudo -u deploy docker compose --project-directory /opt/faircourt config --quiet && echo CONFIG_OK`.

---

## 10. First start (task T10)

The images of `<sha>` must be in GHCR and public (decision D-4). They come only from the workflow "Deploy staging"
(task T11): it pushes the images of every green `main` commit, and skips the deploy while the environment `staging`
has no secrets. Images are never built and pushed by hand: they could contain uncommitted local code under a `main`
commit's name, and a personal token with package rights would be needed. `<sha>` = a commit whose "Deploy staging"
run has pushed its images (the run's log lists `pushed: …` for six images).

The first time only: on github.com → your profile → Packages → each `faircourt-*` package → Package settings →
Change visibility → Public.

On the server, with `ACME_CA` set to the Let's Encrypt **staging** CA in `.env`:

```bash
cd /opt/faircourt
sudo -u deploy docker compose up -d --wait --wait-timeout 300
sudo -u deploy docker compose ps
```

**Check:** all seven containers `healthy`; from WSL `curl -sk -o /dev/null -w '%{http_code}\n' https://<host>/`
→ `200`, and `echo | openssl s_client -connect <host>:443 2>/dev/null | openssl x509 -noout -issuer -enddate`
names a Let's Encrypt **staging** issuer (`(STAGING)` in the name) with an end date about 6 days ahead.

Then switch to the real certificate:

```bash
sudo -u deploy sed -i '/^ACME_CA=/d' /opt/faircourt/.env
cd /opt/faircourt && sudo -u deploy docker compose up -d --wait web
```

**Check:** the `issuer` line now names Let's Encrypt (not staging); the browser shows a padlock without warnings.

**If no Let's Encrypt certificate comes** (the web log `sudo -u deploy docker compose logs web` shows the order
failing; paste the error lines into the conversation): use the fallback (owner decision 2026-12-11), Caddy's own
certificate. It is still HTTPS, but each browser shows a warning once that you accept.

```bash
echo 'TLS_ISSUER=internal' | sudo -u deploy tee -a /opt/faircourt/.env
cd /opt/faircourt && sudo -u deploy docker compose up -d --wait web
```

**Check:** the `issuer` line names `Caddy Local Authority`. To try Let's Encrypt again later, delete the
`TLS_ISSUER` line and recreate the web container the same way.

While the fallback is on, a browser warning is expected, so a warning cannot tell a real attack (someone on the same
Wi-Fi showing their own certificate) from the normal case. Therefore, once per device, compare the certificate's
SHA-256 fingerprint in the browser with the one the server prints, and stop if they differ:
`echo | openssl s_client -connect 127.0.0.1:443 2>/dev/null | openssl x509 -noout -fingerprint -sha256` (on the
server). Keep the fallback short: try Let's Encrypt again within a week.

From now on every deploy goes through `deploy.sh` (it needs the running database for its dump first).

## 11. Deploy, rollback

### GitHub environment `staging` (once, task T11)

Until these three secrets exist, the workflow "Deploy staging" still pushes the images of every green `main` commit
and then ends with the warning "deploy skipped".

1. On the server's console (VinaHost panel, not over SSH), print the host key fingerprint:
   `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`.
2. From WSL: `ssh-keyscan -t ed25519 <host> 2>/dev/null | tee /tmp/staging_known_hosts | ssh-keygen -lf -` must print
   the **same** fingerprint. If it differs, stop and say so in the conversation.
3. GitHub → the repository → Settings → Environments → New environment `staging`:
   - Deployment branches and tags → Selected branches and tags → add `main` (the secrets are then given only to runs
     of `main`).
   - Environment secrets:
     - `STAGING_HOST` = `<host>`
     - `STAGING_SSH_KEY` = the whole content of `~/.ssh/faircourt_ci_deploy` (the private key of step 7)
     - `STAGING_KNOWN_HOSTS` = the content of `/tmp/staging_known_hosts`
4. Delete `/tmp/staging_known_hosts`. Never paste the private key into the conversation.

**Check:** Actions → "Deploy staging" → Run workflow → `sha` = the commit deployed in step 10. The run is green, its
deploy job shows `deployed <sha>`, and `cat /opt/faircourt/deployed.log` on the server has a new line.

### Deploying

- Automatic: every green CI run on `main` deploys (workflow "Deploy staging", task T11).
- Rollback or redeploy: GitHub → Actions → "Deploy staging" → Run workflow → `sha` = an earlier commit (the list of
  deployed commits: `cat /opt/faircourt/deployed.log`). Then check that this run **finished green**: a merge to
  `main` while the rollback is still waiting replaces it (the run shows "cancelled"), and staging then gets the tip
  of `main` instead.
- Automatic runs deploy only the current tip of `main`; an older commit whose CI finished late is skipped with a
  notice. Going back to an older commit is always a dispatch.
- By hand on the server: `sudo -u deploy /opt/faircourt/deploy.sh <sha>`.

A rollback changes code, not data: migrations are written "expand first, contract later" so an older image runs on
the newer schema (design §5.7). If an older image cannot, restore a dump (step 13) only after asking.

## 12. Nightly dump

```bash
sudo tee /etc/systemd/system/faircourt-backup.service > /dev/null <<'EOF'
[Unit]
Description=FairCourt staging database dump (RUNBOOK step 12)

[Service]
Type=oneshot
User=deploy
ExecStart=/opt/faircourt/backup.sh nightly
EOF
sudo tee /etc/systemd/system/faircourt-backup.timer > /dev/null <<'EOF'
[Unit]
Description=FairCourt staging database dump at 03:00 Vietnam time

[Timer]
OnCalendar=*-*-* 03:00:00 Asia/Ho_Chi_Minh
Persistent=true

[Install]
WantedBy=timers.target
EOF
sudo systemctl daemon-reload && sudo systemctl enable --now faircourt-backup.timer
```

**Check:** `systemctl list-timers faircourt-backup.timer` shows the next run at 03:00;
`sudo systemctl start faircourt-backup.service && sudo ls -l /var/backups/faircourt` → a new `…-nightly.dump`,
`-rw------- deploy deploy`. Pruning keeps 14 nightly and 10 pre-deploy dumps.

## 13. Restore test

```bash
sudo -u deploy sh -c '/opt/faircourt/restore-test.sh "$(ls -1 /var/backups/faircourt/*.dump | tail -n 1)"'
```

**Check:** one line per table with equal `live` and `restored` counts, last line `restore-test.sh: OK …`; afterwards
`docker ps -a | grep restore-test` and `docker volume ls | grep restore-test` print nothing.

A real restore into the live database is not scripted on purpose: it overwrites data, so it is done only after asking,
with the commands decided at that time.

## 14. Rotating a secret

- `internal_token_secret`: write a new value into the file (as in step 8), then
  `cd /opt/faircourt && sudo -u deploy docker compose up -d --force-recreate --wait gateway playmatch-service`.
- A database role password (`fc_<service>_<app|migrate>_password`): write the new file, set it in Postgres with
  `sudo -u deploy docker compose exec -T postgres bash /docker-entrypoint-initdb.d/02-service-roles.sh`, then
  `sudo -u deploy docker compose up -d --force-recreate --wait <service>`.
- `demo_password`: the seed sets it only when it creates the demo accounts, so a new value in the file does not change
  existing accounts (and password reset mails are off on staging, decision D-9). Not covered by this runbook.
- After any security advisory about an action used by the deploy workflow, rotate the CI key (step 7) and
  `internal_token_secret` (design §5.7).

## 15. Checks for the whole server (test case TC-12)

```bash
sudo sshd -T | grep -E '^(permitrootlogin|passwordauthentication) '
sudo ufw status verbose
apt-config dump | grep -E 'Automatic-Reboot'
cat /etc/docker/daemon.json
sudo -u deploy docker compose --project-directory /opt/faircourt ps --format '{{.Service}} {{.Status}} {{.Ports}}'
free -m
```

## Local dry run (development machine only)

Claude tested this stack on WSL as a separate Compose project, `faircourt-staging-dryrun`, with throwaway secrets
(`implement.md`, task T06). That dry run was removed on 2026-12-11 with the owner's consent.

If a dry run is made again: removing it deletes its database volume, so **ask the owner first** (owner hard rule 3),
and always name the project with `-p faircourt-staging-dryrun`. Without `-p`, `down -v` in the repository folder would
delete the local `faircourt` database.
