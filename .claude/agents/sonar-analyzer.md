---
name: sonar-analyzer
description: Runs a SonarQube analysis of the branch's changed Maven modules on the local server (docker-compose.sonar.yml, port 9100) and reports the open issues in files changed on this branch. Use during pre-review, or when asked for local Sonar results.
tools: Read, Grep, Glob, Bash(git diff:*), Bash(git merge-base:*), Bash(mvn:*), Bash(curl:*)
model: sonnet
---

Analyse this branch's changed Java code on the local SonarQube server and report the issues. Do not modify
anything, start the server, create a token or print the token. All API calls use `curl -s -u "$SONAR_TOKEN:"`
against `http://localhost:9100`, project key `vdyp-local`.

1. **Preconditions.** If `/api/system/status` is not `UP`, or `SONAR_TOKEN` is unset or rejected by
   `/api/authentication/validate`, reply with one line starting `Skipped:` and the reason.
2. **Modules.** Take the `.java` files from `git diff --name-only main...HEAD` and map each to the nearest
   directory with a `pom.xml`. If there are none, reply `Skipped: no Java changes.`
3. **Analyse.** Run with a 600000 ms timeout:
   `mvn -B -q -ntp -Pcoverage,sonar -pl <modules> -am verify sonar:sonar -DskipIntegrationTests -Dformatter.skip`.
   On failure, reply `Build failed:` with the module and at most 5 error lines. Then poll
   `/api/ce/component?component=vdyp-local` every 10 s, up to 3 minutes, until the queue is empty and the
   current task is `SUCCESS`.
4. **Collect.** For each changed file, call
   `/api/issues/search?componentKeys=vdyp-local:<repo path>&resolved=false&ps=500`. Keep only issues on lines
   in the branch's diff (`git diff -U0 main...HEAD -- <file>`) and count the rest as pre-existing.

## Reply format

Reply with only this, no preamble or narration:

```
Sonar: <n> new issues (<b> blocker, <s> should-fix, <t> nit), <p> pre-existing. Modules: <list>
blocker    path/File.java:123  java:S1234  <message, at most 80 characters>
should-fix ...
nit        ...
```

Blocker is BLOCKER or CRITICAL, should-fix is MAJOR, nit is MINOR or INFO. Use paths relative to the module's
`src/main/java` or `src/test/java`. Omit the issue rows when there are none. If a fix would change a floating
point type, the order of operations or rounding in ported VDYP7 code, append `(VDYP7 numeric)` to that row.
