# Quality Assurance Standard

This repository follows the Mobin Apps QA baseline.

## Automated checks

The **Quality Gate** workflow runs for pull requests targeting main, every push to main, and manual dispatch. The check is named **Quality Gate / quality**.

- Verify that the application version and version code are valid in the Gradle build configuration. The README is maintained as a stable product overview and is not used as release metadata.
- Require both versionName and versionCode to increase whenever an app or build input changes, including source, resources, manifest, Gradle configuration, and dependencies.
- Allow documentation-only, QA-script-only, and workflow-only changes without forcing an application version bump.
- Run the project's unit tests, including copy preflight, version ordering, and persisted SAF grant validation.
- Compile the app and build a debug APK without using release-signing secrets.
- Run Android instrumentation tests on an API 29 (Android 10) emulator for recursive copy, cancellation/partial cleanup, ZIP round-trip, safe editor replacement, and recursive deletion.
- Verify V1, V2, and V3 signatures and the stable Mobin Apps certificate before publishing.

## Release workflow

The **File Manager Android Release** workflow is separate from the Quality Gate and runs only for pushes to main that change APK/build inputs (app directory, Gradle files, or Gradle wrapper inputs). Documentation, QA scripts, and workflow-only changes do not publish an APK.

- A release is built only after the app/build input version bump is validated.
- Every release uses the canonical single asset app-release.apk, the existing com.mobin.tigerfiles package identity, Android 10 minimum (API 29), and the permanent Mobin Apps V1/V2/V3 signing certificate.
- An existing vMAJOR.MINOR.PATCH release is immutable. A duplicate run validates its asset and skips re-uploading it; a pre-existing tag without a release or any API error other than HTTP 404 stops publication instead of moving or replacing a tag.
- Retain the newest **three stable releases**. When a fourth stable release is published, delete the oldest release and its tag.

## Project-specific automated commands

- gradle :app:testDebugUnitTest
- gradle :app:compileReleaseKotlin
- gradle :app:assembleDebug
- gradle :app:connectedDebugAndroidTest
- python3 -m unittest discover -s .github/scripts -p "test_*.py"

## Manual device checks still required

These checks cannot be fully simulated by GitHub-hosted CI:

- بررسی مجوز SAF و کپی/انتقال بین ارائه‌دهنده‌های واقعی حافظه (شبیه‌ساز تست‌ها را با فایل‌سیستم محلی اجرا می‌کند).
- بررسی ZIP روی پوشه‌های واقعی و فایل‌های حجیم، به‌ویژه در فضای ابری یا SD card.
- نصب و به‌روزرسانی APK روی دستگاه فیزیکی Android 10 و تأیید اثر انگشت گواهی امضا.

## Release rule

A release must not be published when the metadata check, unit tests, compilation, APK packaging, or release-signature verification fails. Passing CI does not replace testing on physical Android devices.
