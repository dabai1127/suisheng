"""Build with Android SDK 34, NDK 29, JDK 17 and Python 3."""
import os
from pathlib import Path
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parent
SRC = ROOT / "app/src/main"
OUT = ROOT / "build"
SDK = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
TOOLS = SDK / "build-tools"
BT = max((p for p in TOOLS.iterdir() if (p / "lib/d8.jar").exists()),
         key=lambda p: tuple(int(x) for x in p.name.split("-")[0].split(".")))
PLATFORM = SDK / "platforms/android-34/android.jar"
JAVA = Path(os.environ["JAVA_HOME"]) / "bin"
APK = ROOT / "随声提词.apk"
EXT = ".exe" if os.name == "nt" else ""


def run(*args):
    subprocess.run([str(a) for a in args], check=True, cwd=OUT)


def build_native():
    ndk = SDK / "ndk/29.0.14206865/toolchains/llvm/prebuilt"
    clang = next(ndk.glob("*/bin/clang" + EXT))
    targets = {"arm64-v8a": "aarch64", "armeabi-v7a": "armv7a", "x86": "i686", "x86_64": "x86_64"}
    for abi, arch in targets.items():
        target = arch + "-linux-android" + ("eabi" if arch == "armv7a" else "") + "29"
        folder = Path("../app/src/main/jniLibs") / abi
        run(clang, "--target=" + target, "-O2", "-shared", "-fPIC", "-Wl,--no-undefined",
            "-Wl,-z,max-page-size=16384", "-Wl,-soname,libprompt.so", "-Wl,-s",
            "../app/src/main/cpp/prompt.c", "-L" + str(folder), "-lsherpa-onnx-c-api",
            "-o", folder / "libprompt.so")


def main():
    OUT.mkdir(exist_ok=True)
    build_native()
    for name in ["classes", "generated", "dex", "test"]:
        path = OUT / name
        if path.exists():
            shutil.rmtree(path)
        path.mkdir()
    javac = JAVA / ("javac" + EXT)
    java = JAVA / ("java" + EXT)
    package = "cn.suisheng.prompt"
    run(javac, "-encoding", "UTF-8", "-d", "test", SRC / "java/cn/suisheng/prompt/Script.java",
        ROOT / "tests/ScriptTest.java")
    run(java, "-cp", "test", package + ".ScriptTest")
    xml = (SRC / "AndroidManifest.xml").read_text(encoding="utf-8")
    (OUT / "AndroidManifest.xml").write_text(xml.replace("<manifest ",
        '<manifest package="' + package + '" ', 1), encoding="utf-8")
    aapt = BT / ("aapt2" + EXT)
    run(aapt, "compile", "--dir", "../app/src/main/res", "-o", "resources.zip")
    run(aapt, "link", "-o", "base.apk", "-I", PLATFORM, "--manifest", "AndroidManifest.xml",
        "--min-sdk-version", "29", "--target-sdk-version", "34", "--version-code", "5",
        "--version-name", "3.0", "--java", "generated", "resources.zip")
    run(javac, "-encoding", "UTF-8", "-source", "8", "-target", "8", "-bootclasspath",
        os.pathsep.join(map(str, [PLATFORM, BT / "core-lambda-stubs.jar"])), "-cp", "../app/libs/bzip2.jar", "-d", "classes",
        *(SRC / "java").rglob("*.java"), *(OUT / "generated").rglob("*.java"))
    run(JAVA / ("jar" + EXT), "cf", "classes.jar", "-C", "classes", ".")
    run(java, "-cp", BT / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "29",
        "--lib", PLATFORM, "--output", "dex", "classes.jar", "../app/libs/bzip2.jar")
    with zipfile.ZipFile(OUT / "base.apk", "a", compression=zipfile.ZIP_DEFLATED) as apk:
        for dex in (OUT / "dex").glob("*.dex"):
            apk.write(dex, dex.name)
        for subdir, dest in [("assets", "assets"), ("jniLibs", "lib")]:
            for path in sorted((SRC / subdir).rglob("*")):
                if path.is_file():
                    apk.write(path, Path(dest) / path.relative_to(SRC / subdir))
    align = BT / ("zipalign" + EXT)
    run(align, "-f", "4", "base.apk", "aligned.apk")
    keystore = OUT / "debug.keystore"
    if not keystore.exists():
        run(JAVA / ("keytool" + EXT), "-genkeypair", "-keystore", keystore,
            "-storepass", "android", "-keypass", "android", "-alias", "androiddebugkey",
            "-dname", "CN=Android Debug,O=Android,C=US", "-keyalg", "RSA",
            "-keysize", "2048", "-validity", "10000")
    signer = (java, "-jar", BT / "lib/apksigner.jar")
    run(*signer, "sign", "--ks", keystore, "--ks-pass", "pass:android",
        "--out", "signed.apk", "aligned.apk")
    run(*signer, "verify", "--verbose", "signed.apk")
    run(align, "-c", "4", "signed.apk")
    shutil.copyfile(OUT / "signed.apk", APK)
    print(APK)


if __name__ == "__main__":
    main()
