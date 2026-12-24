# Devcontainer

The devcontainer provides JDK 17, Maven, Node.js 22, the Cypress libraries and Docker access. It also starts PostgreSQL
(with the Liquibase migrations), MinIO, COMS and NATS from the root `docker-compose.yml`. The backend, batch service and
frontend are not started, because you run them from source.

## Prerequisites

- Docker with Compose 2.24.4 or later, and VS Code with the Dev Containers extension.
- On Windows, a clone inside the WSL 2 file system. A clone on a Windows drive works, but builds are slower.
- The local environment files, which Git ignores. Obtain them from a team member: `.env`, `backend/.env.vdypBackend`,
  `batch/.env.vdypBatch` and `frontend/.env.vdypFrontend`.

Open the repository in VS Code and run **Dev Containers: Reopen in Container**.

The devcontainer has its own database and storage volumes, separate from those of `docker compose up`. Stop any
application containers that use ports 5173 or 8080 before you run the frontend or the backend here.

## Run the applications

Run each command from the repository root, in its own terminal. Install the shared modules first:

```bash
mvn install -DskipTests
```

```bash
.devcontainer/with-env.sh backend/.env.vdypBackend mvn -f backend/pom.xml quarkus:dev -Dquarkus.http.host=0.0.0.0
```

```bash
.devcontainer/with-env.sh batch/.env.vdypBatch mvn -f batch/pom.xml spring-boot:run
```

```bash
npm run dev --prefix frontend
```

The Vite server reads its `VITE_*` settings from `frontend/.env`.

## Network access

A firewall limits outbound connections from the devcontainer. It allows only:

- The domains in [allowed-domains.txt](allowed-domains.txt), on ports 22 and 443.
- The other Compose services, such as `db` and `nats`.
- Ports 32768 to 65535 on the Docker host, which Testcontainers needs.

It rejects everything else, including other devices on your local network. The firewall does not apply to the other
Compose services, to image builds, or to a browser on your computer.

### Allow another domain

1. Find the name that was blocked. In the devcontainer, run:

   ```bash
   awk '/query\[/ {name = $(NF-2)} /REFUSED/ {print name}' /var/log/devcontainer-dns.log | sort | uniq -c
   ```

2. Add the domain to `allowed-domains.txt` on its own line, under a comment that says what needs it. Enter only the name,
   without `https://`, a port, a path or a wildcard. An entry also allows all of its subdomains, so use the most specific
   name that works.
3. Run **Dev Containers: Rebuild Container**. A restart is not enough, because the list is copied into the image.
4. Confirm the change:

   ```bash
   curl -sSI https://<domain>
   ```

5. Commit the change so that the team can review it.

If the container stops while it starts, run `docker logs nr-vdyp-devcontainer-workspace-1` on the host. An invalid entry
in the list is reported there.

To add a Compose service, add its name to `compose_services` in [init-firewall.sh](init-firewall.sh) instead.

### Limits

- The `vscode` user has no `sudo` access, because `sudo` could remove the firewall. Install system packages in the
  `Dockerfile`. For a temporary root shell, run `docker exec -u root -it nr-vdyp-devcontainer-workspace-1 bash` on the
  host.
- A process that uses the Docker engine can bypass the firewall, for example by starting another container. The firewall
  prevents accidental and routine access. It does not contain malicious code.
- Rules apply to IP addresses. Another site that shares an address with an allowed domain may be reachable.

## Notes

- The container controls the Docker engine of the host, which is equivalent to administrator access to that engine. Open
  only trusted branches in it.
- Containers that you start from inside the devcontainer resolve bind mounts on the host, not in the devcontainer. Run
  `docker compose` for the full stack from the host.
- Rebuild the container after you change a file in this directory.
