import argparse
import hashlib
import json
import os
from pathlib import Path
import zipfile


def archive(project, data, destination):
    destination.parent.mkdir(parents=True, exist_ok=True)
    entries = []
    for name in ("docs", "tools", "app/src", "gradle", "assets"):
        folder = project / name
        if folder.exists():
            entries.extend((path, "project/" + path.relative_to(project).as_posix()) for path in folder.rglob("*") if path.is_file() and "__pycache__" not in path.parts and path.suffix != ".pyc")
    for name in ("README.md", "AGENTS.md", ".gitignore", "build.gradle.kts", "app/build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat"):
        path = project / name
        if path.is_file():
            entries.append((path, "project/" + name))
    for name in ("analysis", "alpha-fixtures", "lighting-fixtures", "measurement-fixtures", "raw-fixtures", "swatch-fixtures"):
        folder = data / name
        if folder.exists():
            entries.extend((path, "private-data/" + path.relative_to(data).as_posix()) for path in folder.rglob("*") if path.is_file())
    records = []
    with zipfile.ZipFile(destination, "x", compression=zipfile.ZIP_STORED, allowZip64=True) as package:
        for path, name in sorted(entries, key=lambda entry: entry[1]):
            allowed = project if name.startswith("project/") else data
            if not path.resolve().is_relative_to(allowed.resolve()):
                raise ValueError("Source escapes archive roots")
            digest = hashlib.sha256()
            size = 0
            with path.open("rb") as source, package.open(name, "w", force_zip64=True) as target:
                while chunk := source.read(1024 * 1024):
                    target.write(chunk)
                    digest.update(chunk)
                    size += len(chunk)
            records.append({"path": name, "bytes": size, "sha256": digest.hexdigest()})
        manifest = {"purpose": "Paused color-recovery investigation before label-photo app pivot, November 7, 2026. Originals retained in place. Private local archive; do not publish.", "files": records}
        package.writestr("manifest.json", json.dumps(manifest, indent=2))
        package.writestr("RESTORE.txt", "Private color-recovery archive. project/ contains reports, research tools, source, tests and build configuration. private-data/ contains saved originals, ROIs, numeric references, experiments, requests and responses. manifest.json lists SHA256 and byte size for every source file. Extract to a separate folder, not over the current app. Tooling and Python environments are excluded; dependencies are recorded in project/. Originals have not been moved or deleted. No successful general color recovery is claimed.\n")
    with zipfile.ZipFile(destination) as package:
        for record in records:
            digest = hashlib.sha256()
            with package.open(record["path"]) as source:
                while chunk := source.read(1024 * 1024):
                    digest.update(chunk)
            if digest.hexdigest() != record["sha256"]:
                raise ValueError("Archive verification failed: " + record["path"])
    destination.with_suffix(".manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"archive": str(destination), "files": len(records), "bytes": sum(record["bytes"] for record in records), "verification": "Every archived file re-read and SHA256 verified"}), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--project", type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument("--data", type=Path, default=Path(os.environ["LOCALAPPDATA"]) / "SpoolLabeler")
    parser.add_argument("--destination", type=Path, required=True)
    args = parser.parse_args()
    archive(args.project, args.data, args.destination)
