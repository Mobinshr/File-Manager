import unittest

from check_release_metadata import (
    parse_release_metadata,
    validate_release_input_changes,
    validate_version_bump,
)


class ReleaseMetadataTests(unittest.TestCase):
    def test_reads_version_and_code(self):
        self.assertEqual(
            ("1.0.2", 31),
            parse_release_metadata('versionCode = 31\nversionName = "1.0.2"'),
        )

    def test_rejects_non_semantic_version_name(self):
        with self.assertRaises(ValueError):
            parse_release_metadata('versionCode = 31\nversionName = "release-latest"')

    def test_requires_both_version_fields_to_increase(self):
        validate_version_bump(("1.0.2", 31), ("1.0.1", 30))
        with self.assertRaises(ValueError):
            validate_version_bump(("1.0.2", 30), ("1.0.1", 30))
        with self.assertRaises(ValueError):
            validate_version_bump(("1.0.1", 31), ("1.0.1", 30))

    def test_app_source_change_without_bump_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "without a version bump"):
            validate_release_input_changes(
                ("1.1.3", 36),
                ("1.1.3", 36),
                {"app/src/main/java/com/mobin/filemanager/MainActivity.kt"},
            )

    def test_gradle_change_without_bump_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "without a version bump"):
            validate_release_input_changes(
                ("1.1.3", 36),
                ("1.1.3", 36),
                {"gradle/libs.versions.toml"},
            )

    def test_documentation_and_workflow_changes_allow_unchanged_version(self):
        self.assertEqual(
            [],
            validate_release_input_changes(
                ("1.1.3", 36),
                ("1.1.3", 36),
                {
                    "README.md",
                    "QUALITY.md",
                    ".github/workflows/qa.yml",
                    ".github/scripts/check_release_metadata.py",
                },
            ),
        )

    def test_valid_bump_for_app_change_is_accepted(self):
        self.assertEqual(
            ["app/src/main/res/values/strings.xml"],
            validate_release_input_changes(
                ("1.1.4", 37),
                ("1.1.3", 36),
                {"app/src/main/res/values/strings.xml"},
            ),
        )

    def test_app_change_without_previous_metadata_fails_closed(self):
        with self.assertRaisesRegex(ValueError, "previous release metadata"):
            validate_release_input_changes(
                ("1.1.4", 37),
                None,
                {"app/src/main/AndroidManifest.xml"},
            )


if __name__ == "__main__":
    unittest.main()
