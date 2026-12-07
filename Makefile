JAVA_HOME ?= /opt/homebrew/opt/openjdk@21
export JAVA_HOME
GRADLE := cd android && ./gradlew --no-daemon -q

.PHONY: check format device-test screenshots debug install release

check:
	$(GRADLE) ktlintCheck lintDebug testDebugUnitTest verifyRoborazziDebug

format:
	$(GRADLE) ktlintFormat

device-test:
	$(GRADLE) connectedDebugAndroidTest

screenshots:
	$(GRADLE) recordRoborazziDebug

debug:
	$(GRADLE) assembleDebug

install:
	$(GRADLE) installDebug

release:
	@test -n "$(VERSION)" || { echo "usage: make release VERSION=0.1.0"; exit 1; }
	scripts/release.sh $(VERSION)
