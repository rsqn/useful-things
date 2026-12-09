# useful-things

Utilities that support RSQN / Totem open source Java projects.

## Build

```bash
make build          # mvn clean verify
make clean-install  # mvn clean install
```

Java **21**, Spring Framework **6.2.x** / Boot BOM **3.4.x**, AWS SDK **v2**.

## Publish (private CodeArtifact — not Maven Central)

SNAPSHOTS are published by **AWS CodeBuild** to a Totem **CodeArtifact** Maven repo in **us-east-1** (`totem` / `java`).

| Piece | Location |
|-------|----------|
| CDK (domain, repo, CodeBuild) | [`cdk/`](cdk/) |
| Buildspec | [`ci/buildspec.yml`](ci/buildspec.yml) |
| Consumer settings / login | [`docs/codeartifact-consumers.md`](docs/codeartifact-consumers.md) |

```bash
make -C cdk deploy CDK_DEFAULT_ACCOUNT=<acct> CONNECTION_ARN=arn:aws:codeconnections:us-east-1:…
```

PR/push builds need that `CONNECTION_ARN` (CodeConnections in us-east-1). Without it the project still supports manual `start-build`. Full enablement steps: [`cdk/README.md`](cdk/README.md).

Local publish (after `source ci/codeartifact/login.sh`): `make publish-snapshot`.

## Modules (Ident / Accounts focus)

- **`lambda-utilities`** / **`authz-utilities`** — primary for Totem Ident & Accounts
- Also: `application-utilities`, `storage-utilities`, `kms-helper`, `simple-utilities`, …

## Ledger disk compression

Optional streaming Zstd for `DiskPersistenceDriver` (opt-in, default plain JSONL): see [`simple-utilities/src/main/java/tech/rsqn/useful/things/ledger/README.md`](simple-utilities/src/main/java/tech/rsqn/useful/things/ledger/README.md).
