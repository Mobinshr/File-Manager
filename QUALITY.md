# Quality Assurance Standard

This repository follows the Mobin Apps QA baseline.

## Automated checks

The **Quality Gate** workflow runs for pull requests targeting `main`, every push to `main`, and manual dispatch. The check is named **Quality Gate / quality**.

- Verify that the application version and version code are valid in the Gradle build configuration. The README is maintained as a stable product overview and is not used as release metadata.
- Run the project's unit tests, including copy preflight, version ordering, and persisted SAF grant validation.
- Compile the app and build a debug APK without using release-signing secrets.
- Run Android instrumentation tests on an API 29 (Android 10) emulator for recursive copy, cancellation/partial cleanup, ZIP round-trip, safe editor replacement, and recursive deletion.
- Verify that each release increases both versionName (MAJOR.MINOR.PATCH) and versionCode relative to the base commit.
- Verify V1, V2, and V3 signatures and the stable Mobin Apps certificate before publishing.
- The release workflow independently runs its release build, APK identity checks, and permanent signing-certificate verification before publishing.

## Project-specific automated commands

- `gradle :app:testDebugUnitTest`
- `gradle :app:compileReleaseKotlin`
- `gradle :app:assembleDebug`
- `gradle :app:connectedDebugAndroidTest`
- `python3 -m unittest discover -s .github/scripts -p "test_*.py"`

## Manual device checks still required

These checks cannot be fully simulated by GitHub-hosted CI:

- بررسی مجوز SAF و کپی/انتقال بین ارائه‌دهنده‌های واقعی حافظه (شبیه‌ساز تست‌ها را با فایل‌سیستم محلی اجرا می‌کند).
- بررسی ZIP روی پوشه‌های واقعی و فایل‌های حجیم، به‌ویژه در فضای ابری یا SD card.
- نصب و به‌روزرسانی APK روی دستگاه فیزیکی Android 10 و تأیید اثر انگشت گواهی امضا.

## Release rule

A release must not be published when the metadata check, unit tests, compilation, APK packaging, or release-signature verification fails. Passing CI does not replace testing on physical Android devices.
