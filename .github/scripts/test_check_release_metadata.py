import unittest

from check_release_metadata import parse_release_metadata, validate_version_bump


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

    def test_unchanged_release_metadata_does_not_require_a_version_bump(self):
        current = parse_release_metadata('versionCode = 31\\nversionName = "1.0.2"')
        previous = parse_release_metadata('versionCode = 31\\nversionName = "1.0.2"')
        self.assertEqual(current, previous)


if __name__ == "__main__":
    unittest.main()
