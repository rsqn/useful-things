#!/usr/bin/env node
import * as cdk from 'aws-cdk-lib';
import { UsefulThingsCiStack } from '../lib/useful-things-ci-stack';

const app = new cdk.App();

// Totem Java libs CI/publish — us-east-1 (N. Virginia) for cost.
const region = 'us-east-1';
const account =
  process.env.CDK_DEFAULT_ACCOUNT ||
  process.env.CDK_SYNTH_ACCOUNT ||
  '000000000000';

const connectionArn = app.node.tryGetContext('githubConnectionArn') as
  | string
  | undefined;
const githubOwner =
  (app.node.tryGetContext('githubOwner') as string | undefined) || 'rsqn';
const githubRepo =
  (app.node.tryGetContext('githubRepo') as string | undefined) ||
  'useful-things';
const domainName =
  (app.node.tryGetContext('codeArtifactDomain') as string | undefined) ||
  'totem';
const repositoryName =
  (app.node.tryGetContext('codeArtifactRepository') as string | undefined) ||
  'java';

const stack = new UsefulThingsCiStack(app, 'UsefulThingsCi', {
  env: { account, region },
  description:
    'useful-things — CodeArtifact (private Maven) + CodeBuild verify/publish SNAPSHOTS (us-east-1)',
  githubOwner,
  githubRepo,
  githubConnectionArn: connectionArn,
  codeArtifactDomainName: domainName,
  codeArtifactRepositoryName: repositoryName,
});

cdk.Tags.of(stack).add('Service', 'useful-things');
cdk.Tags.of(stack).add('Component', 'ci-codeartifact');
cdk.Tags.of(stack).add('Region', region);

app.synth();
