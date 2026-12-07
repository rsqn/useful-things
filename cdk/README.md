# useful-things CDK — CodeArtifact + CodeBuild

Deploys in **us-east-1**:

| Resource | Name / notes |
|----------|----------------|
| CodeArtifact domain | `totem` |
| CodeArtifact Maven repo | `java` (+ `public:maven-central` read-through) |
| CodeBuild project | `useful-things-verify-publish` |

CodeBuild runs `make build` (`mvn clean verify`), then on **`master`** publishes **SNAPSHOT** artifacts to CodeArtifact. **No Maven Central deploy.**

## Prerequisites

1. CDK bootstrap in `us-east-1`
2. Optional: CodeConnections GitHub ARN (same pattern as Accounts AI review)
3. Deployer IAM with CloudFormation / CodeBuild / CodeArtifact create rights

## Commands

```bash
cd cdk
npm install
make synth CDK_DEFAULT_ACCOUNT=000000000000          # dry synth
make deploy CDK_DEFAULT_ACCOUNT=<acct> \
  CONNECTION_ARN=arn:aws:codeconnections:us-east-1:…:connection/…
```

Consumer wiring: [`../docs/codeartifact-consumers.md`](../docs/codeartifact-consumers.md).
