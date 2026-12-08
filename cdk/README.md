# useful-things CDK — CodeArtifact + CodeBuild

Deploys in **us-east-1**:

| Resource | Name / notes |
|----------|----------------|
| CodeArtifact domain | `totem` |
| CodeArtifact Maven repo | `java` (+ `public:maven-central` read-through) |
| CodeBuild project | `useful-things-verify-publish` |
| CloudWatch logs | `/totem/useful-things/codebuild` |

CodeBuild runs `make build` (`mvn clean verify` via [`ci/buildspec.yml`](../ci/buildspec.yml)), then on **`master`** publishes **SNAPSHOT** artifacts to CodeArtifact. **No Maven Central deploy.**

There is **no GitHub Actions** workflow in this repo — CI is CodeBuild only.

## How webhook triggers work

When deployed **with** a GitHub CodeConnections ARN (`CONNECTION_ARN`), the project enables a webhook with:

| Event | Filter |
|-------|--------|
| Pull request created / updated / reopened | base branch `master` |
| Push | `refs/heads/master` |
| Push | `refs/heads/cursor/*` |

That covers finance-ledger work on branches like `cursor/finance-ledger-layer-45c9` and PRs into `master` (e.g. [#54](https://github.com/rsqn/useful-things/pull/54)). Builds report status back to GitHub (`reportBuildStatus: true`).

When deployed **without** `CONNECTION_ARN`, the project still exists for **manual** `start-build`, but **no webhook** is created (GitHub OAuth webhook create often fails in this account until CodeConnections exists — same pattern as Accounts AI review).

## Prerequisites

1. AWS account that already owns Totem / RSQN Java CI (do **not** invent a new account)
2. CDK bootstrap in `us-east-1`
3. Deployer IAM with CloudFormation / CodeBuild / CodeArtifact / CodeConnections use rights
4. For automatic PR/push builds: a **CodeConnections** connection to GitHub in `us-east-1`

## Enable automatic PR builds (console + CLI)

### 1. Create CodeConnections (once per account/region)

1. AWS Console → **Developer Tools** → **Settings** → **Connections** (or CodePipeline → Settings → Connections) in **us-east-1**
2. **Create connection** → provider **GitHub** → name e.g. `rsqn-github`
3. Complete the GitHub App install/authorize for org **`rsqn`** (include `useful-things`)
4. Wait until status is **Available**
5. Copy the connection ARN:
   `arn:aws:codeconnections:us-east-1:<ACCOUNT>:connection/<uuid>`

CLI check:

```bash
aws codeconnections list-connections --region us-east-1 \
  --query 'Connections[?ProviderType==`GitHub`].[ConnectionName,ConnectionArn,ConnectionStatus]' \
  --output table
```

### 2. Deploy / update the stack with the ARN

```bash
cd cdk
npm install
make bootstrap                                          # once per account/region
make deploy CDK_DEFAULT_ACCOUNT=<acct> \
  CONNECTION_ARN=arn:aws:codeconnections:us-east-1:<acct>:connection/<uuid>
```

Confirm:

```bash
aws codebuild batch-get-projects --names useful-things-verify-publish --region us-east-1 \
  --query 'projects[0].{name:name,webhook:webhook,source:source.type}'
aws codebuild list-webhooks --region us-east-1 2>/dev/null || true
```

GitHub → repo **Settings → Webhooks** should show an AWS CodeBuild hook after a successful connected deploy.

### 3. Trigger a build for an existing open PR

Webhooks fire on new PR events. For an already-open PR (e.g. #54), either:

- Push an empty commit / small doc tweak to the head branch, **or**
- Re-run from console / CLI:

```bash
# By branch (works with or without webhook once the project can pull GitHub)
aws codebuild start-build --region us-east-1 \
  --project-name useful-things-verify-publish \
  --source-version cursor/finance-ledger-layer-45c9

# Or by PR ref (after webhook/CodeConnections is live)
aws codebuild start-build --region us-east-1 \
  --project-name useful-things-verify-publish \
  --source-version pr/54
```

Watch:

```bash
aws codebuild list-builds-for-project --project-name useful-things-verify-publish --region us-east-1
# then:
aws logs tail /totem/useful-things/codebuild --follow --region us-east-1
```

Green means `make build` (`mvn clean verify`) succeeded. SNAPSHOT publish is skipped on non-`master` branches.

## Verify whether the stack is already live

```bash
aws cloudformation describe-stacks --stack-name UsefulThingsCi --region us-east-1
aws codebuild batch-get-projects --names useful-things-verify-publish --region us-east-1
```

If the stack is missing, run `make deploy` (with or without `CONNECTION_ARN`). If the stack exists but PRs show **no** GitHub checks/statuses, redeploy **with** `CONNECTION_ARN` and re-trigger as above.

## Local CDK commands

```bash
cd cdk
npm install
make synth CDK_DEFAULT_ACCOUNT=000000000000          # dry synth
make deploy CDK_DEFAULT_ACCOUNT=<acct> \
  CONNECTION_ARN=arn:aws:codeconnections:us-east-1:…:connection/…
```

Consumer wiring: [`../docs/codeartifact-consumers.md`](../docs/codeartifact-consumers.md).
