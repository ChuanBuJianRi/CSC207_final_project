"""Download pinned local search assets; Python is only needed for this setup step."""
import argparse
import hashlib
import platform
import shutil
import tarfile
import tempfile
import urllib.request
from pathlib import Path

REVISION = "614241f622f53c4eeff9890bdc4f31cfecc418b3"
MODEL_ROOT = f"https://huggingface.co/intfloat/multilingual-e5-small/resolve/{REVISION}/onnx"
VEC_VERSION = "0.1.9"
ARCHIVES = {
    ("Darwin", "arm64"): ("macos-aarch64", "dylib", "8282126333399ddfe98bbbcc7a1936e7252625aac49df056a98be602e46bfd29"),
    ("Linux", "x86_64"): ("linux-x86_64", "so", "b959baa1d8dc88861b1edb337b8587178cdcb12d60b4998f9d10b6a82052d5d7"),
    ("Linux", "aarch64"): ("linux-aarch64", "so", "ea03d39541e478fab5974253c461e1cb5d77742f69e40cf96e3fad5bc309a37c"),
    ("Windows", "amd64"): ("windows-x86_64", "dll", "51581189d52066b4dfc6631f6d7a3eab7dedc2260656ab09ca97ab3fb8165983"),
}


def digest(path):
    checksum = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            checksum.update(chunk)
    return checksum.hexdigest()


def download(url, destination, expected):
    if destination.is_file() and digest(destination) == expected:
        print(f"Verified {destination.name}", flush=True)
        return
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_name(destination.name + ".part")
    print(f"Downloading {destination.name}...", flush=True)
    try:
        with urllib.request.urlopen(url, timeout=120) as source, temporary.open("wb") as output:
            shutil.copyfileobj(source, output)
        if digest(temporary) != expected:
            raise ValueError(f"Checksum mismatch: {destination.name}")
        temporary.replace(destination)
    finally:
        temporary.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, default=Path("database/local-search"))
    args = parser.parse_args()
    key = (platform.system(), platform.machine().lower())
    if key not in ARCHIVES:
        parser.error(f"No bundled sqlite-vec download for {key}")
    target, suffix, checksum = ARCHIVES[key]
    directory = args.directory.resolve()
    directory.mkdir(parents=True, exist_ok=True)
    archive = f"sqlite-vec-{VEC_VERSION}-loadable-{target}.tar.gz"
    with tempfile.TemporaryDirectory() as temporary:
        archive_path = Path(temporary) / archive
        download(f"https://github.com/asg017/sqlite-vec/releases/download/v{VEC_VERSION}/{archive}",
                 archive_path, checksum)
        with tarfile.open(archive_path) as bundle:
            member = next(m for m in bundle.getmembers()
                          if m.isfile() and Path(m.name).name == f"vec0.{suffix}")
            # Extract only the expected regular file; do not trust archive paths.
            with bundle.extractfile(member) as source, (directory / f"vec0.{suffix}").open("wb") as output:
                shutil.copyfileobj(source, output)
    download(f"{MODEL_ROOT}/model_qint8_avx512_vnni.onnx", directory / "model.onnx",
             "dd476dd0c2514e9b9be83aeb3853fac0763e0bdf4a71645407587d77c48a2d88")
    download(f"{MODEL_ROOT}/tokenizer.json", directory / "tokenizer.json",
             "0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39")
    print(f"Local search assets ready: {directory}", flush=True)


if __name__ == "__main__":
    main()
