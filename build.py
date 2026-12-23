# -*- coding: utf-8 -*-
"""Build the Qingying (轻盈) APK without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.

Requirements: Python 3.8+, a JDK (17 recommended), Android SDK with platform android-35 and
build-tools 35.x. Set ANDROID_HOME / JAVA_HOME, or rely on PATH.
"""
import os
import shutil
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(ROOT, "build")
GEN = os.path.join(BUILD, "gen")
CLASSES = os.path.join(BUILD, "classes")
DEX = os.path.join(BUILD, "dex")
APK = os.path.join(BUILD, "qingying.apk")
VERSION_NAME = "1.1.5-fix1"
VERSION_CODE = "8"
IS_WIN = os.name == "nt"


def exe(name):
    """Resolve JDK executable names on Windows."""
    if IS_WIN and name in ("java", "javac", "jar", "keytool"):
        return name + ".exe"
    return name


def find_android_home():
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        v = os.environ.get(key)
        if v and os.path.isdir(v):
            return v
    for cand in (os.path.expanduser("~/Android/Sdk"), os.path.expanduser("~/Library/Android/sdk"),
                 os.path.expanduser("~/AppData/Local/Android/Sdk")):
        if os.path.isdir(cand):
            return cand
    sys.exit("Android SDK not found. Set ANDROID_HOME (needs platforms/android-35 and build-tools).")


def find_build_tools(sdk):
    root = os.path.join(sdk, "build-tools")
    if not os.path.isdir(root):
        sys.exit("build-tools not found under Android SDK.")
    versions = []
    for d in os.listdir(root):
        parts = d.split(".")
        try:
            key = tuple(int(x) for x in parts if x.isdigit())
        except ValueError:
            continue
        if key:
            versions.append((key, d))
    if not versions:
        sys.exit("No build-tools installed.")
    versions.sort()
    return os.path.join(root, versions[-1][1])


def find_platform_jar(sdk):
    root = os.path.join(sdk, "platforms")
    if not os.path.isdir(root):
        sys.exit("Android platforms not installed.")
    dirs = sorted(d for d in os.listdir(root) if d.startswith("android-"))
    if not dirs:
        sys.exit("No Android platform installed.")
    for want in ("android-35",):
        if want in dirs:
            return os.path.join(root, want, "android.jar")
    return os.path.join(root, dirs[-1], "android.jar")


def find_jdk_home():
    jh = os.environ.get("JAVA_HOME")
    if jh and os.path.exists(os.path.join(jh, "bin", exe("javac"))):
        return jh
    # Device-build convenience: a JDK unpacked next to the project (../tools/jdk/<ver>)
    local = os.path.abspath(os.path.join(ROOT, "..", "tools", "jdk"))
    if os.path.isdir(local):
        for d in sorted(os.listdir(local), reverse=True):
            cand = os.path.join(local, d)
            if os.path.exists(os.path.join(cand, "bin", exe("javac"))):
                return cand
    return None


def run(cmd, env, cwd=None):
    print(">>", " ".join(cmd[:4]), "..." if len(cmd) > 4 else "")
    p = subprocess.run(cmd, cwd=cwd, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    out = p.stdout.decode("utf-8", "replace")
    if out.strip():
        print(out.strip()[-6000:])
    if p.returncode != 0:
        sys.exit("FAILED (%d): %s" % (p.returncode, cmd[0]))


def main():
    sdk = find_android_home()
    bt = find_build_tools(sdk)
    android_jar = find_platform_jar(sdk)
    jdk = find_jdk_home()
    env = dict(os.environ)
    if jdk:
        env["JAVA_HOME"] = jdk
        env["PATH"] = os.path.join(jdk, "bin") + os.pathsep + env.get("PATH", "")

    def jtool(name):
        if jdk:
            return os.path.join(jdk, "bin", exe(name))
        return exe(name)

    aapt2 = os.path.join(bt, "aapt2.exe" if IS_WIN else "aapt2")
    d8 = os.path.join(bt, "d8.bat" if IS_WIN else "d8")
    zipalign = os.path.join(bt, "zipalign.exe" if IS_WIN else "zipalign")
    apksigner = os.path.join(bt, "apksigner.bat" if IS_WIN else "apksigner")

    # 1. icons
    run([sys.executable, os.path.join(ROOT, "make_icons.py")], env)

    for d in (GEN, CLASSES, DEX):
        if os.path.exists(d):
            shutil.rmtree(d)
        os.makedirs(d)

    # 2. compile resources
    res_zip = os.path.join(BUILD, "res.zip")
    run([aapt2, "compile", "--dir", os.path.join(ROOT, "res"), "-o", res_zip], env)

    # 3. link resources + manifest -> base apk + R.java
    base_apk = os.path.join(BUILD, "base.apk")
    run([aapt2, "link", "-o", base_apk,
         "-I", android_jar,
         "--manifest", os.path.join(ROOT, "AndroidManifest.xml"),
         "--java", GEN,
         "--min-sdk-version", "29",
         "--target-sdk-version", "34",
         "--version-code", VERSION_CODE,
         "--version-name", VERSION_NAME,
         "--auto-add-overlay",
         res_zip], env)

    # 4. javac
    sources = []
    src_root = os.path.join(ROOT, "src")
    for base, _, files in os.walk(src_root):
        for f in files:
            if f.endswith(".java"):
                sources.append(os.path.join(base, f))
    for base, _, files in os.walk(GEN):
        for f in files:
            if f.endswith(".java"):
                sources.append(os.path.join(base, f))
    argfile = os.path.join(BUILD, "sources.txt")
    with open(argfile, "w", encoding="utf-8") as fh:
        for s in sources:
            fh.write('"%s"\n' % s.replace("\\", "/"))
    run([jtool("javac"), "-J-Duser.language=en", "-J-Duser.country=US",
         "-encoding", "UTF-8", "-source", "11", "-target", "11", "-Xlint:none",
         "-cp", android_jar, "-d", CLASSES, "@" + argfile], env)

    # 5. jar + d8
    classes_jar = os.path.join(BUILD, "classes.jar")
    run([jtool("jar"), "cf", classes_jar, "-C", CLASSES, "."], env)
    run([d8, "--release", "--lib", android_jar, "--min-api", "29",
         "--output", DEX, classes_jar], env)

    # 6. insert classes.dex into apk
    unsigned = os.path.join(BUILD, "unsigned.apk")
    shutil.copyfile(base_apk, unsigned)
    dex_file = os.path.join(DEX, "classes.dex")
    if not os.path.exists(dex_file):
        sys.exit("classes.dex missing")
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
        z.write(dex_file, "classes.dex")
    print("dex size:", os.path.getsize(dex_file))

    # 7. zipalign
    aligned = os.path.join(BUILD, "aligned.apk")
    run([zipalign, "-f", "-p", "4", unsigned, aligned], env)

    # 8. keystore + sign (auto-generates a local debug keystore when absent)
    ks = os.environ.get("QINGYING_KEYSTORE") or os.path.join(BUILD, "debug.keystore")
    ks_pass = os.environ.get("QINGYING_KS_PASS", "android")
    key_alias = os.environ.get("QINGYING_KEY_ALIAS", "qingying")
    if not os.path.exists(ks):
        run([jtool("keytool"), "-genkeypair", "-keystore", ks, "-alias", key_alias, "-keyalg", "RSA",
             "-keysize", "2048", "-validity", "10000", "-storepass", ks_pass, "-keypass", ks_pass,
             "-dname", "CN=Qingying, OU=Dev, O=Qingying, C=CN"], env)
    if os.path.exists(APK):
        os.remove(APK)
    run([apksigner, "sign", "--ks", ks, "--ks-key-alias", key_alias,
         "--ks-pass", "pass:" + ks_pass, "--key-pass", "pass:" + ks_pass, "--out", APK, aligned], env)
    run([apksigner, "verify", "--print-certs", APK], env)
    print("APK:", APK, os.path.getsize(APK), "bytes")


if __name__ == "__main__":
    main()
