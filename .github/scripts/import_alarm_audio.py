import pathlib
import re
import zipfile

archive_path = pathlib.Path("Alarms-TimeMade.zip")
raw = pathlib.Path("app/src/main/res/raw")
raw.mkdir(parents=True, exist_ok=True)

if not archive_path.exists():
    raise SystemExit("Alarms-TimeMade.zip not found")

with zipfile.ZipFile(archive_path) as archive:
    extracted = []
    for item in archive.infolist():
        if item.is_dir() or not item.filename.lower().endswith(".mp3"):
            continue
        original = pathlib.PurePosixPath(item.filename).name
        stem = pathlib.Path(original).stem.lower()
        safe = re.sub(r"[^a-z0-9_]", "_", stem)
        safe = re.sub(r"_+", "_", safe).strip("_")
        if not safe:
            continue
        target = raw / (safe + ".mp3")
        with archive.open(item) as source, target.open("wb") as output:
            output.write(source.read())
        extracted.append(target.name)

if not extracted:
    raise SystemExit("No MP3 tracks found in Alarms-TimeMade.zip")

for old in raw.glob("*.mp3"):
    if old.name not in extracted:
        old.unlink()

print("Installed replacement alarm tracks:", ", ".join(sorted(extracted)))
