# Totem CodeArtifact — Ident / Accounts consumers

Private Maven repository for Totem Java libraries (`useful-things`, etc.).  
**Region:** `us-east-1` · **Domain:** `totem` · **Repository:** `java`  
**Not Maven Central** — SNAPSHOTS are published by useful-things CodeBuild only.

## After CDK deploy

Stack: `UsefulThingsCi` (`make -C cdk deploy CDK_DEFAULT_ACCOUNT=…`).

Outputs include `CodeArtifactMavenUrl`, e.g.:

```text
https://totem-<ACCOUNT>.d.codeartifact.us-east-1.amazonaws.com/maven/java/
```

The repo is associated with `public:maven-central` as a read-through upstream, so one endpoint can resolve both Totem artifacts and public deps.

## Point Maven at CodeArtifact

### Option A — env + example settings (recommended)

```bash
source /path/to/useful-things/ci/codeartifact/login.sh
# copy or symlink settings; env placeholders need a real settings file that
# references ${env.CODEARTIFACT_*} — see ci/codeartifact/settings-consumer.xml.example
cp useful-things/ci/codeartifact/settings-consumer.xml.example ~/.m2/settings.xml
```

Then build Ident/Accounts as usual (`make` / `mvn`). Tokens expire in ~12 hours; re-run `login.sh`.

### Option B — CodeBuild / CI for Ident or Accounts

In the consumer buildspec `pre_build`:

1. `aws codeartifact get-authorization-token …`
2. Write `~/.m2/settings.xml` from the same template pattern as `ci/codeartifact/settings.xml.template`
3. Ensure the build role can `codeartifact:GetAuthorizationToken`, `ReadFromRepository`, and `sts:GetServiceBearerToken`

### POM dependency version

Bump Totem apps off the old Central/local SNAPSHOT pin to the published version, e.g.:

```xml
<useful.things.version>1.0.103-SNAPSHOT</useful.things.version>
…
<dependency>
  <groupId>tech.rsqn.useful-things</groupId>
  <artifactId>lambda-utilities</artifactId>
  <version>${useful.things.version}</version>
</dependency>
<dependency>
  <groupId>tech.rsqn.useful-things</groupId>
  <artifactId>authz-utilities</artifactId>
  <version>${useful.things.version}</version>
</dependency>
```

No `<repository>` block is required in the POM if `settings.xml` activates the CodeArtifact profile (preferred). If you must declare it in the POM:

```xml
<repositories>
  <repository>
    <id>codeartifact</id>
    <url>${env.CODEARTIFACT_REPO_URL}</url>
    <snapshots><enabled>true</enabled></snapshots>
  </repository>
</repositories>
```

Server id **`codeartifact`** must match the `<server><id>` in settings (password = auth token, username = `aws`).

## IAM for developers

Developers need at least:

- `codeartifact:GetAuthorizationToken` on the domain  
- `codeartifact:ReadFromRepository` / `GetPackageVersionAsset` on the `java` repository  
- `sts:GetServiceBearerToken` with `sts:codeartifact.amazonaws.com`

## Publishing (maintainers)

Only useful-things CodeBuild (and local `make publish-snapshot` with a token) publishes.  
Do **not** use Sonatype / Maven Central plugins or `make release` Central flow.
