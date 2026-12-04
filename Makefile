# useful-things — Make drives Maven. SNAPSHOTS publish to private CodeArtifact (not Maven Central).

.PHONY: build ensure-snapshot help clean compile test package install deploy site dependency-tree bump-patch publish-snapshot

help:
	@echo "Targets:"
	@echo "  make clean              - mvn clean"
	@echo "  make compile            - mvn compile"
	@echo "  make test               - mvn test"
	@echo "  make package            - mvn package"
	@echo "  make install            - mvn install"
	@echo "  make deploy             - mvn deploy (CodeArtifact; requires CODEARTIFACT_* env)"
	@echo "  make site               - mvn site"
	@echo "  make dependency-tree    - mvn dependency:tree"
	@echo "  make build              - mvn clean verify"
	@echo "  make clean-install      - mvn clean install (single reactor)"
	@echo "  make bump-patch         - bump to next patch -SNAPSHOT"
	@echo "  make publish-snapshot   - verify + deploy SNAPSHOT to CodeArtifact"
	@echo "  make -C cdk deploy …    - provision CodeArtifact + CodeBuild (see cdk/README.md)"
	@echo ""
	@echo "Do NOT publish to Maven Central. See docs/codeartifact-consumers.md"

CURRENT_VERSION := $(shell mvn help:evaluate -Dexpression=project.version -q -DforceStdout 2>/dev/null || echo "unknown")

ensure-snapshot:
	@if ! echo "$(CURRENT_VERSION)" | grep -q SNAPSHOT; then \
		echo "Adding -SNAPSHOT to version $(CURRENT_VERSION)..."; \
		mvn versions:set -DnewVersion=$(CURRENT_VERSION)-SNAPSHOT -DgenerateBackupPoms=false; \
	else \
		echo "Version $(CURRENT_VERSION) is already a SNAPSHOT"; \
	fi

bump-patch:
	@echo "Current version: $(CURRENT_VERSION)"
	@BASE_VERSION=$$(echo "$(CURRENT_VERSION)" | sed 's/-SNAPSHOT//'); \
	MAJOR=$$(echo "$$BASE_VERSION" | cut -d. -f1); \
	MINOR=$$(echo "$$BASE_VERSION" | cut -d. -f2); \
	PATCH=$$(echo "$$BASE_VERSION" | cut -d. -f3); \
	NEW_PATCH=$$((PATCH + 1)); \
	NEW_VERSION="$$MAJOR.$$MINOR.$$NEW_PATCH-SNAPSHOT"; \
	echo "Bumping version to $$NEW_VERSION..."; \
	mvn versions:set -DnewVersion=$$NEW_VERSION -DgenerateBackupPoms=false

clean:
	mvn clean

compile:
	mvn compile

test:
	mvn test

package:
	mvn package

install:
	mvn install

deploy:
	@test -n "$$CODEARTIFACT_REPO_URL" || (echo "Set CODEARTIFACT_REPO_URL (source ci/codeartifact/login.sh)" >&2; exit 1)
	@test -n "$$CODEARTIFACT_AUTH_TOKEN" || (echo "Set CODEARTIFACT_AUTH_TOKEN (source ci/codeartifact/login.sh)" >&2; exit 1)
	mvn deploy

site:
	mvn site

dependency-tree:
	mvn dependency:tree

build:
	mvn clean verify

clean-install:
	mvn clean install

# Local / manual SNAPSHOT publish to CodeArtifact (same path as CodeBuild on master)
publish-snapshot: ensure-snapshot build
	@test -n "$$CODEARTIFACT_REPO_URL" || (echo "Set CODEARTIFACT_REPO_URL (source ci/codeartifact/login.sh)" >&2; exit 1)
	@test -n "$$CODEARTIFACT_AUTH_TOKEN" || (echo "Set CODEARTIFACT_AUTH_TOKEN (source ci/codeartifact/login.sh)" >&2; exit 1)
	@echo "Publishing $(CURRENT_VERSION) to CodeArtifact — not Maven Central"
	mvn deploy -DskipTests
