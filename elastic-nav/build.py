#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""轻盈 Qingying 2.0.2 界面改造补丁 —— 一键构建

依赖：Python 3.8+、JDK 11+（javac / keytool）、Android SDK build-tools 35.0.0（d8 / zipalign / apksigner）

用法：先设置环境变量，再执行 `python build.py`

    QY_APK        原版 2.0.2 APK 路径（必填）
    ANDROID_SDK   Android SDK 根目录（默认 %LOCALAPPDATA%\\Android\\Sdk）
    JAVA_HOME     JDK 目录（可选，默认用 PATH 中的 javac / keytool）
    KS_PATH       签名 keystore（可选；不填则用 build/debug.keystore 自签，仅供自测；
                  要覆盖安装正式版，必须使用与原版 2.0.2 一致的发布签名）
    KS_ALIAS      默认 qingying（自签时为 debug）
    KS_PASS       默认 android

产物：out/qingying-2.0.2-elastic-nav-{VERSION}.apk
"""
import os
import shutil
import subprocess
import sys
import zipfile

VERSION = "v5"
ROOT = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(ROOT, "build")
OUT = os.path.join(ROOT, "out")

sys.path.insert(0, os.path.join(ROOT, "tools"))
try:
    import axml_patch
except Exception as exc:  # pragma: no cover
    raise SystemExit("找不到 tools/axml_patch.py：%s" % exc)

IS_WIN = os.name == "nt"


def env_or(name, default):
    v = os.environ.get(name)
    return v if v else default


def bin_name(name):
    return name + (".exe" if IS_WIN else "")


def jdk_tool(name):
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        p = os.path.join(java_home, "bin", bin_name(name))
        if os.path.exists(p):
            return p
    return shutil.which(name) or name


def sdk_tool(bt_dir, name):
    if IS_WIN:
        bat = os.path.join(bt_dir, name + ".bat")
        if os.path.exists(bat):
            return bat
    p = os.path.join(bt_dir, bin_name(name))
    return p if os.path.exists(p) else (shutil.which(name) or name)


def run(cmd, cwd=None):
    print(">>", " ".join(str(c) for c in cmd))
    shell = IS_WIN and str(cmd[0]).lower().endswith((".bat", ".cmd"))
    p = subprocess.run(cmd, cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, shell=shell)
    out = p.stdout.decode("utf-8", "replace")
    if out.strip():
        print(out.strip())
    if p.returncode != 0:
        raise SystemExit("命令失败（%d）：%s" % (p.returncode, cmd[0]))


def find_android_jar(sdk):
    direct = os.path.join(sdk, "platforms", "android-35", "android.jar")
    if os.path.exists(direct):
        return direct
    platforms = os.path.join(sdk, "platforms")
    if os.path.isdir(platforms):
        cands = sorted(d for d in os.listdir(platforms) if os.path.exists(
            os.path.join(platforms, d, "android.jar")))
        if cands:
            return os.path.join(platforms, cands[-1], "android.jar")
    raise SystemExit("找不到 android.jar，请检查 ANDROID_SDK")


def find_build_tools(sdk):
    root = os.path.join(sdk, "build-tools")
    if os.path.isdir(root):
        cands = sorted(d for d in os.listdir(root)
                       if os.path.isdir(os.path.join(root, d)))
        if cands:
            return os.path.join(root, cands[-1])
    raise SystemExit("找不到 Android SDK build-tools，请检查 ANDROID_SDK")


def main():
    src_apk = env_or("QY_APK", "")
    if not src_apk or not os.path.exists(src_apk):
        raise SystemExit("请设置环境变量 QY_APK 指向原版 2.0.2 APK（当前：%r）" % src_apk)
    sdk = env_or("ANDROID_SDK", os.path.join(env_or("LOCALAPPDATA", ""), "Android", "Sdk"))
    android_jar = find_android_jar(sdk)
    bt = find_build_tools(sdk)
    d8 = sdk_tool(bt, "d8")
    zipalign = sdk_tool(bt, "zipalign")
    apksigner = sdk_tool(bt, "apksigner")
    javac = jdk_tool("javac")
    keytool = jdk_tool("keytool")

    shutil.rmtree(BUILD, ignore_errors=True)
    os.makedirs(os.path.join(BUILD, "classes"))
    os.makedirs(os.path.join(BUILD, "dex"))
    os.makedirs(OUT, exist_ok=True)

    # 1) 编译补丁源码（src + 编译桩 stubs）
    java_files = []
    for base in ("src", "stubs"):
        for dirpath, _, files in os.walk(os.path.join(ROOT, base)):
            for f in files:
                if f.endswith(".java"):
                    java_files.append(os.path.join(dirpath, f))
    argfile = os.path.join(BUILD, "sources.txt")
    with open(argfile, "w", encoding="utf-8") as fh:
        for p in java_files:
            fh.write('"%s"\n' % p.replace("\\", "\\\\"))
    classes_dir = os.path.join(BUILD, "classes")
    run([javac, "-encoding", "UTF-8", "-source", "11", "-target", "11", "-Xlint:none",
         "-cp", android_jar, "-d", classes_dir, "@" + argfile])

    # 2) 去掉编译桩（运行时使用原版 dex 中的真实类）
    stub_dir = os.path.join(classes_dir, "dev", "yingji", "app")
    for name in ("MainActivity.class", "Place.class", "SimState.class", "SimState$Listener.class"):
        p = os.path.join(stub_dir, name)
        if os.path.exists(p):
            os.remove(p)

    # 3) 打包 classes.jar 并生成 classes2.dex
    classes_jar = os.path.join(BUILD, "classes.jar")
    with zipfile.ZipFile(classes_jar, "w", zipfile.ZIP_DEFLATED) as zf:
        for dirpath, _, files in os.walk(classes_dir):
            for f in files:
                full = os.path.join(dirpath, f)
                zf.write(full, os.path.relpath(full, classes_dir).replace("\\", "/"))
    run([d8, "--release", "--lib", android_jar, "--min-api", "29",
         "--output", os.path.join(BUILD, "dex"), classes_jar], cwd=BUILD)
    dex_bytes = open(os.path.join(BUILD, "dex", "classes.dex"), "rb").read()

    # 4) 把清单里的启动入口换成 MainNavActivity（继承自 MainActivity，逻辑不变）
    with zipfile.ZipFile(src_apk) as zin:
        manifest = zin.read("AndroidManifest.xml")
    patched = None
    hits = 0
    for old_name, new_name in (("dev.yingji.app.MainActivity", "dev.yingji.app.MainNavActivity"),
                               (".MainActivity", ".MainNavActivity")):
        try:
            patched, hits = axml_patch.patch(manifest, old_name, new_name)
            break
        except SystemExit:
            patched = None
    if patched is None:
        raise SystemExit("清单中未找到 MainActivity 入口，无法替换")
    print("manifest patched: %d 处" % hits)

    # 5) 以原 APK 为底重新打包：替换 AndroidManifest.xml，追加 classes2.dex
    unsigned = os.path.join(BUILD, "unsigned.apk")
    with zipfile.ZipFile(src_apk) as zin, zipfile.ZipFile(unsigned, "w") as zout:
        for info in zin.infolist():
            name = info.filename
            if name.startswith("META-INF/") or name in ("AndroidManifest.xml", "classes2.dex"):
                continue
            zi = zipfile.ZipInfo(name, date_time=info.date_time)
            zi.compress_type = info.compress_type
            zi.external_attr = info.external_attr
            zout.writestr(zi, zin.read(name))
        zi = zipfile.ZipInfo("AndroidManifest.xml", date_time=(2026, 1, 1, 0, 0, 0))
        zi.compress_type = zipfile.ZIP_DEFLATED
        zout.writestr(zi, patched)
        zi = zipfile.ZipInfo("classes2.dex", date_time=(2026, 1, 1, 0, 0, 0))
        zi.compress_type = zipfile.ZIP_DEFLATED
        zout.writestr(zi, dex_bytes)

    # 6) zipalign + 签名
    aligned = os.path.join(BUILD, "aligned.apk")
    run([zipalign, "-f", "-p", "4", unsigned, aligned])

    ks_path = env_or("KS_PATH", "")
    ks_alias = env_or("KS_ALIAS", "")
    ks_pass = env_or("KS_PASS", "android")
    if not ks_path:
        ks_path = os.path.join(BUILD, "debug.keystore")
        ks_alias = ks_alias or "debug"
        run([keytool, "-genkeypair", "-keystore", ks_path, "-alias", ks_alias,
             "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
             "-storepass", ks_pass, "-keypass", ks_pass, "-dname", "CN=Debug, OU=Dev, O=Local"])
    else:
        ks_alias = ks_alias or "qingying"
        if not os.path.exists(ks_path):
            raise SystemExit("keystore 不存在：%s" % ks_path)

    out_apk = os.path.join(OUT, "qingying-2.0.2-elastic-nav-%s.apk" % VERSION)
    if os.path.exists(out_apk):
        os.remove(out_apk)
    run([apksigner, "sign", "--ks", ks_path, "--ks-key-alias", ks_alias,
         "--ks-pass", "pass:" + ks_pass, "--key-pass", "pass:" + ks_pass,
         "--out", out_apk, aligned])
    run([apksigner, "verify", "--verbose", "--print-certs", out_apk])
    print("\nOUT:", out_apk, os.path.getsize(out_apk), "bytes")


if __name__ == "__main__":
    main()
