#!/usr/bin/env python3
"""Build NeGasni.apk without Gradle or Android Studio.

Windows. Needs Python 3, a JDK 17+ (javac, keytool) and two pieces of the Android SDK
in SDK_DIR (taken from NEGASNI_SDK, ANDROID_HOME or ANDROID_SDK_ROOT):
  build-tools 36.1  (https://dl.google.com/android/repository/build-tools_r36.1_windows.zip)
  platform 36       (https://dl.google.com/android/repository/platform-36_r02.zip)

Steps: unit test -> aapt2 (resources) -> javac -> d8 (dex) -> zipalign -> apksigner.
Run:   python build.py
The first build creates a signing key in keystore/ (kept out of git): keep it, updates
must be signed with the same key to install over an older version.
"""
import glob
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
SDK_DIR = pathlib.Path(os.environ.get("NEGASNI_SDK") or os.environ.get("ANDROID_HOME")
                       or os.environ.get("ANDROID_SDK_ROOT")
                       or r"C:\Users\Administrator\AndroidBuild\sdk")
BUILD_TOOLS = SDK_DIR / "build-tools" / "36.1.0"   # unpacked build-tools_r36.1 (folder "android-16")
ANDROID_JAR = SDK_DIR / "platforms" / "android-36" / "android.jar"

MIN_SDK, TARGET_SDK = 30, 36
VERSION_CODE, VERSION_NAME = 3, "1.2"

KEYSTORE = HERE / "keystore" / "negasni.jks"
KS_PASS = "negasni-local"   # a local signing key for a home-made app, not a secret
KEY_ALIAS = "negasni"
OUT_APK = HERE / "NeGasni.apk"


def run(cmd, cwd=None):
    print("  >", " ".join(str(c) for c in cmd[:3]), "...")
    r = subprocess.run([str(c) for c in cmd], cwd=cwd, capture_output=True, text=True,
                       encoding="utf-8", errors="replace")
    if r.stdout.strip():
        print(r.stdout.strip())
    if r.stderr.strip():
        print(r.stderr.strip())
    if r.returncode != 0:
        sys.exit(f"FAILED ({r.returncode}): {cmd[0]}")


def jdk_tool(name):
    found = shutil.which(name)
    if found:
        return found
    for pattern in (os.path.join(os.environ.get("JAVA_HOME", ""), "bin", name + ".exe"),
                    r"C:\Program Files\Java\jdk*\bin\%s.exe" % name):
        hits = sorted(glob.glob(pattern))
        if hits:
            return hits[-1]
    sys.exit(f"{name} not found: install a JDK (17 or newer)")


def main():
    for stream in (sys.stdout, sys.stderr):
        try:
            stream.reconfigure(encoding="utf-8", errors="replace")
        except AttributeError:
            pass
    for p in (BUILD_TOOLS / "aapt2.exe", ANDROID_JAR):
        if not p.exists():
            sys.exit(f"Missing {p}. See the header of build.py.")
    javac, java, keytool = jdk_tool("javac"), jdk_tool("java"), jdk_tool("keytool")

    # Android tools dislike non-ASCII paths, so build in an ASCII temp folder.
    work = pathlib.Path(tempfile.mkdtemp(prefix="negasni-build-"))
    try:
        shutil.copytree(HERE / "app", work / "app")
        shutil.copytree(HERE / "test", work / "test")
        src = work / "app" / "src"

        print("1/6 unit test of the detection logic")
        tcls = work / "test-classes"
        run([javac, "-encoding", "UTF-8", "--release", "17", "-d", tcls,
             src / "ru" / "negasni" / "DimTapDetector.java",
             work / "test" / "DimTapDetectorTest.java"])
        run([java, "-cp", tcls, "DimTapDetectorTest"])

        print("2/6 resources (aapt2)")
        compiled = work / "res.zip"
        run([BUILD_TOOLS / "aapt2.exe", "compile", "--dir", work / "app" / "res", "-o", compiled])
        gen = work / "gen"
        base_apk = work / "base.apk"
        run([BUILD_TOOLS / "aapt2.exe", "link", "-o", base_apk, "-I", ANDROID_JAR,
             "--manifest", work / "app" / "AndroidManifest.xml", "--java", gen,
             "--min-sdk-version", MIN_SDK, "--target-sdk-version", TARGET_SDK,
             "--version-code", VERSION_CODE, "--version-name", VERSION_NAME, compiled])

        print("3/6 java -> class files (javac)")
        classes = work / "classes"
        sources = [str(p) for p in src.rglob("*.java")] + [str(p) for p in gen.rglob("*.java")]
        run([javac, "-encoding", "UTF-8", "--release", "17", "-Xlint:deprecation",
             "-classpath", ANDROID_JAR, "-d", classes] + sources)

        print("4/6 class files -> classes.dex (d8)")
        dex_dir = work / "dex"
        dex_dir.mkdir()
        class_files = [str(p) for p in classes.rglob("*.class")]
        run([BUILD_TOOLS / "d8.bat", "--release", "--min-api", MIN_SDK, "--lib", ANDROID_JAR,
             "--output", dex_dir] + class_files)
        unaligned = work / "unaligned.apk"
        shutil.copy(base_apk, unaligned)
        with zipfile.ZipFile(unaligned, "a", zipfile.ZIP_DEFLATED) as z:
            z.write(dex_dir / "classes.dex", "classes.dex")

        print("5/6 zipalign")
        aligned = work / "aligned.apk"
        run([BUILD_TOOLS / "zipalign.exe", "-f", "4", unaligned, aligned])

        print("6/6 sign (apksigner)")
        if not KEYSTORE.exists():
            KEYSTORE.parent.mkdir(parents=True, exist_ok=True)
            tmp_ks = work / "negasni.jks"
            run([keytool, "-genkeypair", "-keystore", tmp_ks, "-storetype", "PKCS12",
                 "-alias", KEY_ALIAS, "-keyalg", "RSA", "-keysize", "2048",
                 "-validity", "10000", "-storepass", KS_PASS, "-keypass", KS_PASS,
                 "-dname", "CN=NeGasni"])
            shutil.copy(tmp_ks, KEYSTORE)
        ks = work / "ks.jks"
        shutil.copy(KEYSTORE, ks)
        signed = work / "NeGasni.apk"
        run([BUILD_TOOLS / "apksigner.bat", "sign", "--ks", ks, "--ks-pass", "pass:" + KS_PASS,
             "--key-pass", "pass:" + KS_PASS, "--ks-key-alias", KEY_ALIAS,
             "--out", signed, aligned])
        run([BUILD_TOOLS / "apksigner.bat", "verify", "--verbose", signed])

        shutil.copy(signed, OUT_APK)
        print(f"\nDONE: {OUT_APK}  ({OUT_APK.stat().st_size // 1024} KB)")
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main()
