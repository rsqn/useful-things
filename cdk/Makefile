.PHONY: help install clean build synth diff deploy bootstrap list doctor

DEFAULT: help

CDK?=npx cdk
NPM?=npm
AWS_REGION?=us-east-1
CONNECTION_ARN?=
CDK_DEFAULT_ACCOUNT?=
CODEARTIFACT_DOMAIN?=totem
CODEARTIFACT_REPOSITORY?=java
GITHUB_OWNER?=rsqn
GITHUB_REPO?=useful-things

help: ## Show targets
	@grep -E '^[a-zA-Z_.-]+:.*?## .*$$' $(MAKEFILE_LIST) | sort | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-16s\033[0m %s\n", $$1, $$2}'

install: ## npm install CDK deps
	$(NPM) install

clean: ## Remove cdk.out / dist
	rm -rf cdk.out dist

build: ## Compile TypeScript
	$(NPM) run build

synth: ## cdk synth UsefulThingsCi
	CDK_DEFAULT_REGION=$(AWS_REGION) \
	CDK_DEFAULT_ACCOUNT=$(or $(CDK_DEFAULT_ACCOUNT),000000000000) \
	$(CDK) synth UsefulThingsCi \
		-c codeArtifactDomain=$(CODEARTIFACT_DOMAIN) \
		-c codeArtifactRepository=$(CODEARTIFACT_REPOSITORY) \
		-c githubOwner=$(GITHUB_OWNER) \
		-c githubRepo=$(GITHUB_REPO) \
		$(if $(CONNECTION_ARN),-c githubConnectionArn=$(CONNECTION_ARN),)

diff: ## cdk diff
	CDK_DEFAULT_REGION=$(AWS_REGION) CDK_DEFAULT_ACCOUNT=$(CDK_DEFAULT_ACCOUNT) \
	$(CDK) diff UsefulThingsCi \
		-c codeArtifactDomain=$(CODEARTIFACT_DOMAIN) \
		-c codeArtifactRepository=$(CODEARTIFACT_REPOSITORY) \
		-c githubOwner=$(GITHUB_OWNER) \
		-c githubRepo=$(GITHUB_REPO) \
		$(if $(CONNECTION_ARN),-c githubConnectionArn=$(CONNECTION_ARN),)

deploy: ## cdk deploy UsefulThingsCi (CodeArtifact + CodeBuild)
	@test -n "$(CDK_DEFAULT_ACCOUNT)" || (echo "Set CDK_DEFAULT_ACCOUNT to the real AWS account id" >&2; exit 1)
	CDK_DEFAULT_REGION=$(AWS_REGION) CDK_DEFAULT_ACCOUNT=$(CDK_DEFAULT_ACCOUNT) \
	$(CDK) deploy UsefulThingsCi \
		-c codeArtifactDomain=$(CODEARTIFACT_DOMAIN) \
		-c codeArtifactRepository=$(CODEARTIFACT_REPOSITORY) \
		-c githubOwner=$(GITHUB_OWNER) \
		-c githubRepo=$(GITHUB_REPO) \
		$(if $(CONNECTION_ARN),-c githubConnectionArn=$(CONNECTION_ARN),) \
		--require-approval never

bootstrap: ## cdk bootstrap us-east-1
	CDK_DEFAULT_REGION=$(AWS_REGION) $(CDK) bootstrap aws://$$(aws sts get-caller-identity --query Account --output text)/$(AWS_REGION)

list: ## list stacks
	CDK_DEFAULT_REGION=$(AWS_REGION) $(CDK) list

doctor: ## cdk doctor
	$(CDK) doctor
