#!/usr/bin/env python3
"""Prepare checked build inputs and a self-contained model bundle on Linux."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tarfile

TOOLS = Path(__file__).resolve().parent
MODULE = TOOLS.parent
LOCK = json.loads((TOOLS / "dependencies.json").read_text())
HF = "https://huggingface.co"
GITHUB = "https://github.com"
CODELOAD = "https://codeload.github.com"


def run(*args):
    subprocess.run([str(arg) for arg in args], check=True)


def checked(path, sha256, size=None):
    if size is not None and path.stat().st_size != size:
        raise ValueError(f"Unexpected size: {path}")
    with path.open("rb") as stream:
        if hashlib.file_digest(stream, "sha256").hexdigest() != sha256:
            raise ValueError(f"Unexpected SHA-256: {path}")


def fetch(url, path, sha256, size=None):
    if not path.exists():
        temporary = path.with_suffix(path.suffix + ".part")
        run("curl", "--fail", "--location", "--retry", "2", "--output", temporary, url)
        checked(temporary, sha256, size)
        temporary.replace(path)
        return
    checked(path, sha256, size)


def extract(archive, workspace, directory):
    wanted = workspace / directory
    if not wanted.is_dir():
        temporary = workspace / f"extract-{directory}"
        temporary.mkdir()
        try:
            with tarfile.open(archive) as tar:
                members = (member for member in tar if member.isfile() or member.isdir())
                tar.extractall(temporary, members=members, filter="data")
            (temporary / directory).rename(wanted)
        finally:
            shutil.rmtree(temporary)
    return wanted


def install(path, destination):
    if destination.exists():
        destination.unlink()
    os.link(path, destination)


def build(args):
    work = args.work.resolve()
    work.mkdir(parents=True, exist_ok=True)
    bundle = work / args.profile
    models = bundle / "assets/models"
    libraries = bundle / "jni/arm64-v8a"
    models.mkdir(parents=True, exist_ok=True)
    libraries.mkdir(parents=True, exist_ok=True)
    sdk = args.sdk.resolve()
    ndk = sdk / "ndk" / LOCK["tools"]["androidNdk"]
    cmake_bin = sdk / "cmake" / LOCK["tools"]["cmake"] / "bin"
    cmake = cmake_bin / "cmake"
    quantization = {"combined": "q8_0", "combined-q4_0": "q4_0"}.get(
        args.profile, args.profile.removeprefix("whisper-"))
    whisper = args.profile != "zipformer"
    zipformer = args.profile in ("combined", "combined-q4_0", "zipformer")
    properties = []
    flags = []
    if whisper:
        runtime = LOCK["whisperRuntime"]
        archive = work / "whisper-src.tar.gz"
        fetch(f'{CODELOAD}/ggml-org/whisper.cpp/tar.gz/refs/tags/{runtime["tag"]}',
              archive, runtime["sourceArchiveSha256"])
        source = extract(archive, work, f'whisper.cpp-{runtime["tag"][1:]}')
        flags.append(f"-DWHISPER_SOURCE={source}")
        spec = LOCK["whisper"]
        ggml_file = work / "whisper-original.bin"
        fetch(f'{HF}/{spec["repo"]}/resolve/{spec["revision"]}/{spec["file"]}?download=true',
              ggml_file, spec["sha256"], spec["size"])
        weights = work / f"whisper-{quantization}.bin"
        if not weights.exists():
            host = work / "whisper-host"
            run(cmake, "-G", "Ninja", f"-DCMAKE_MAKE_PROGRAM={cmake_bin / 'ninja'}",
                "-S", source, "-B", host, "-DCMAKE_BUILD_TYPE=Release",
                "-DWHISPER_BUILD_TESTS=OFF", "-DGGML_OPENMP=OFF", "-DBUILD_SHARED_LIBS=OFF")
            run(cmake, "--build", host, "--parallel", args.jobs, "--target", "whisper-quantize")
            temporary_weights = weights.with_suffix(".part")
            run(host / "bin/whisper-quantize", ggml_file, temporary_weights, quantization)
            checked(temporary_weights, **spec["quantized"][quantization])
            temporary_weights.replace(weights)
        metadata = spec["quantized"][quantization]
        checked(weights, **metadata)
        (models / "whisper").mkdir(exist_ok=True)
        install(weights, models / "whisper/model.bin")
        properties += [
            f'whisper.configuration=ivrit.ai Large V3 Turbo {quantization.upper()}',
            f'whisper.bytes={metadata["size"]}',
            f'whisper/model.bin={metadata["size"]},{metadata["sha256"]}',
        ]
    if zipformer:
        runtime = LOCK["sherpaRuntime"]
        tag = runtime["tag"]
        archive = work / "sherpa-src.tar.gz"
        fetch(f"{CODELOAD}/k2-fsa/sherpa-onnx/tar.gz/refs/tags/{tag}", archive,
              runtime["sourceArchiveSha256"])
        source = extract(archive, work, f"sherpa-onnx-{tag[1:]}")
        android = f"sherpa-onnx-{tag}-android.tar.bz2"
        archive = work / android
        fetch(f"{GITHUB}/k2-fsa/sherpa-onnx/releases/download/{tag}/{android}", archive,
              runtime["androidArchiveSha256"])
        binaries = extract(archive, work, "jniLibs") / "arm64-v8a"
        flags += [f"-DSHERPA_SOURCE={source}", f"-DSHERPA_LIBS={binaries}"]
        for file in ("libonnxruntime.so", "libsherpa-onnx-c-api.so"):
            install(binaries / file, libraries / file)
        spec = LOCK["zipformer"]
        download = work / "zipformer-files"
        download.mkdir(exist_ok=True)
        (models / "zipformer").mkdir(exist_ok=True)
        total = sum(metadata["size"] for metadata in spec["files"].values())
        properties += ["zipformer.configuration=ivrit.ai Zipformer2 66M INT8", f"zipformer.bytes={total}"]
        for file, metadata in spec["files"].items():
            local = download / file
            fetch(f'{HF}/{spec["repo"]}/resolve/{spec["revision"]}/sherpa-onnx/{file}?download=true',
                  local, **metadata)
            install(local, models / "zipformer" / file)
            properties.append(f'zipformer/{file}={metadata["size"]},{metadata["sha256"]}')

    native = work / f"native-{args.profile}"
    run(cmake, "-G", "Ninja", f"-DCMAKE_MAKE_PROGRAM={cmake_bin / 'ninja'}",
        "-S", MODULE / "src/main/cpp", "-B", native, "-DCMAKE_BUILD_TYPE=Release",
        f"-DCMAKE_TOOLCHAIN_FILE={ndk / 'build/cmake/android.toolchain.cmake'}",
        "-DANDROID_ABI=arm64-v8a", "-DANDROID_PLATFORM=26", "-DANDROID_STL=c++_static",
        *flags)
    run(cmake, "--build", native, "--parallel", args.jobs)
    strip = ndk / "toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"
    for library in native.glob("libheb_*.so"):
        destination = libraries / library.name
        shutil.copyfile(library, destination)
        run(strip, "--strip-unneeded", destination)
    (models / "manifest.properties").write_text("\n".join(properties) + "\n")
    print(bundle)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    profiles = ["combined", "combined-q4_0", "zipformer"] + [f"whisper-{q}" for q in LOCK["whisper"]["quantized"]]
    parser.add_argument("profile", choices=profiles)
    parser.add_argument("--work", required=True, type=Path)
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    parser.add_argument("--sdk", type=Path, default=sdk, required=not sdk)
    parser.add_argument("--jobs", type=int, default=4)
    build(parser.parse_args())


if __name__ == "__main__":
    main()
