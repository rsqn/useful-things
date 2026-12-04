import * as cdk from 'aws-cdk-lib';
import { Duration, Stack, StackProps } from 'aws-cdk-lib';
import * as codeartifact from 'aws-cdk-lib/aws-codeartifact';
import * as codebuild from 'aws-cdk-lib/aws-codebuild';
import * as iam from 'aws-cdk-lib/aws-iam';
import * as logs from 'aws-cdk-lib/aws-logs';
import * as cr from 'aws-cdk-lib/custom-resources';
import { Construct } from 'constructs';

export interface UsefulThingsCiStackProps extends StackProps {
  githubOwner: string;
  githubRepo: string;
  /**
   * AWS CodeConnections ARN for GitHub (optional).
   * When set, CodeBuild source auth uses CODECONNECTIONS.
   */
  githubConnectionArn?: string;
  /** CodeArtifact domain name (default totem). */
  codeArtifactDomainName: string;
  /** CodeArtifact Maven repository name (default java). */
  codeArtifactRepositoryName: string;
}

/**
 * Private Maven home for Totem Java libs:
 * - CodeArtifact domain + repository in us-east-1
 * - CodeBuild: make/mvn verify, then publish SNAPSHOTS to CodeArtifact
 *
 * Does NOT publish to Maven Central.
 */
export class UsefulThingsCiStack extends Stack {
  public readonly project: codebuild.Project;
  public readonly domain: codeartifact.CfnDomain;
  public readonly repository: codeartifact.CfnRepository;

  constructor(scope: Construct, id: string, props: UsefulThingsCiStackProps) {
    super(scope, id, props);

    const region = Stack.of(this).region;
    const account = Stack.of(this).account;

    this.domain = new codeartifact.CfnDomain(this, 'TotemDomain', {
      domainName: props.codeArtifactDomainName,
    });

    this.repository = new codeartifact.CfnRepository(this, 'JavaRepository', {
      domainName: this.domain.attrName,
      domainOwner: account,
      repositoryName: props.codeArtifactRepositoryName,
      description:
        'Totem Java snapshots and releases (useful-things and sibling libs)',
    });
    this.repository.addDependency(this.domain);

    // Read-through to Maven Central so consumers can use one repo for deps + Totem artifacts.
    const associateCentral = new cr.AwsCustomResource(
      this,
      'AssociateMavenCentral',
      {
        onCreate: {
          service: 'CodeArtifact',
          action: 'associateExternalConnection',
          parameters: {
            domain: this.domain.attrName,
            domainOwner: account,
            repository: this.repository.attrName,
            externalConnection: 'public:maven-central',
          },
          physicalResourceId: cr.PhysicalResourceId.of(
            `${props.codeArtifactDomainName}-${props.codeArtifactRepositoryName}-maven-central`,
          ),
        },
        onDelete: {
          service: 'CodeArtifact',
          action: 'disassociateExternalConnection',
          parameters: {
            domain: this.domain.attrName,
            domainOwner: account,
            repository: this.repository.attrName,
            externalConnection: 'public:maven-central',
          },
        },
        policy: cr.AwsCustomResourcePolicy.fromSdkCalls({
          resources: cr.AwsCustomResourcePolicy.ANY_RESOURCE,
        }),
        installLatestAwsSdk: false,
      },
    );
    associateCentral.node.addDependency(this.repository);

    const repoEndpoint = `${props.codeArtifactDomainName}-${account}.d.codeartifact.${region}.amazonaws.com`;
    const mavenRepoUrl = `https://${repoEndpoint}/maven/${props.codeArtifactRepositoryName}/`;

    const prFilters = codebuild.FilterGroup.inEventOf(
      codebuild.EventAction.PULL_REQUEST_CREATED,
      codebuild.EventAction.PULL_REQUEST_UPDATED,
      codebuild.EventAction.PULL_REQUEST_REOPENED,
    ).andBaseBranchIs('master');

    const pushMaster = codebuild.FilterGroup.inEventOf(
      codebuild.EventAction.PUSH,
    ).andHeadRefIs('^refs/heads/master$');

    const pushCursor = codebuild.FilterGroup.inEventOf(
      codebuild.EventAction.PUSH,
    ).andHeadRefIs('^refs/heads/cursor/.*$');

    this.project = new codebuild.Project(this, 'VerifyPublishProject', {
      projectName: 'useful-things-verify-publish',
      description:
        'useful-things — mvn/make verify; publish SNAPSHOTS to CodeArtifact (not Maven Central)',
      source: codebuild.Source.gitHub({
        owner: props.githubOwner,
        repo: props.githubRepo,
        reportBuildStatus: true,
        // Without CodeConnections, GitHub webhook create often fails; deploy
        // the project for manual start-build and enable webhook with CONNECTION_ARN.
        webhook: !!props.githubConnectionArn,
        webhookFilters: props.githubConnectionArn
          ? [prFilters, pushMaster, pushCursor]
          : undefined,
      }),
      buildSpec: codebuild.BuildSpec.fromSourceFilename('ci/buildspec.yml'),
      environment: {
        buildImage: codebuild.LinuxBuildImage.AMAZON_LINUX_2023_5,
        computeType: codebuild.ComputeType.MEDIUM,
        privileged: false,
      },
      environmentVariables: {
        AWS_DEFAULT_REGION: { value: region },
        CODEARTIFACT_DOMAIN: { value: props.codeArtifactDomainName },
        CODEARTIFACT_DOMAIN_OWNER: { value: account },
        CODEARTIFACT_REPOSITORY: { value: props.codeArtifactRepositoryName },
        CODEARTIFACT_REPO_URL: { value: mavenRepoUrl },
        // Publish SNAPSHOTS only from master (and optional manual override).
        PUBLISH_ON_BRANCH: { value: 'master' },
      },
      timeout: Duration.minutes(45),
      cache: codebuild.Cache.local(codebuild.LocalCacheMode.CUSTOM),
      logging: {
        cloudWatch: {
          logGroup: new logs.LogGroup(this, 'VerifyPublishLogs', {
            logGroupName: '/totem/useful-things/codebuild',
            retention: logs.RetentionDays.ONE_MONTH,
            removalPolicy: cdk.RemovalPolicy.DESTROY,
          }),
        },
      },
    });

    if (props.githubConnectionArn) {
      const cfn = this.project.node.defaultChild as codebuild.CfnProject;
      const source = cfn.source as codebuild.CfnProject.SourceProperty;
      cfn.source = {
        ...source,
        auth: {
          type: 'CODECONNECTIONS',
          resource: props.githubConnectionArn,
        },
      };
      this.project.addToRolePolicy(
        new iam.PolicyStatement({
          sid: 'UseCodeConnections',
          actions: [
            'codeconnections:GetConnectionToken',
            'codeconnections:GetConnection',
            'codestar-connections:GetConnectionToken',
            'codestar-connections:GetConnection',
            'codestar-connections:UseConnection',
          ],
          resources: [props.githubConnectionArn],
        }),
      );
    }

    this.project.addToRolePolicy(
      new iam.PolicyStatement({
        sid: 'CodeArtifactAuthToken',
        actions: [
          'codeartifact:GetAuthorizationToken',
          'sts:GetServiceBearerToken',
        ],
        resources: ['*'],
      }),
    );

    this.project.addToRolePolicy(
      new iam.PolicyStatement({
        sid: 'CodeArtifactPublishAndRead',
        actions: [
          'codeartifact:PublishPackageVersion',
          'codeartifact:PutPackageMetadata',
          'codeartifact:ReadFromRepository',
          'codeartifact:GetRepositoryEndpoint',
          'codeartifact:DescribeRepository',
          'codeartifact:DescribeDomain',
          'codeartifact:ListPackages',
          'codeartifact:ListPackageVersions',
          'codeartifact:GetPackageVersionReadme',
          'codeartifact:GetPackageVersionAsset',
        ],
        resources: [
          this.domain.attrArn,
          this.repository.attrArn,
          `arn:aws:codeartifact:${region}:${account}:package/${props.codeArtifactDomainName}/${props.codeArtifactRepositoryName}/*`,
        ],
      }),
    );

    new cdk.CfnOutput(this, 'CodeArtifactDomain', {
      value: props.codeArtifactDomainName,
    });
    new cdk.CfnOutput(this, 'CodeArtifactRepository', {
      value: props.codeArtifactRepositoryName,
    });
    new cdk.CfnOutput(this, 'CodeArtifactMavenUrl', {
      value: mavenRepoUrl,
      description: 'Maven repository URL for settings.xml / distributionManagement',
    });
    new cdk.CfnOutput(this, 'CodeBuildProjectName', {
      value: this.project.projectName,
    });
  }
}
