#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""扫描已连接设备的用户应用和可启动系统应用，生成本地规则库。

只读取 adb 输出，不访问网络。生成结果写入 assets/rules/device_rules.json。
"""
import io
import json
import os
import re
import subprocess
import sys
import datetime

ADB = os.environ.get("ADB", "adb")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "rules", "device_rules.json")
SELF = "com.offlineadskip.app"

# 常见应用的中文名；未收录的应用使用包名作为名称（不影响匹配）。
NAMES = {
    "com.tencent.mm": "微信", "com.tencent.mobileqq": "QQ",
    "com.taobao.taobao": "淘宝", "com.tmall.wireless": "天猫",
    "com.jingdong.app.mall": "京东", "com.ss.android.ugc.aweme": "抖音",
    "com.smile.gifmaker": "快手", "com.sina.weibo": "微博",
    "tv.danmaku.bili": "哔哩哔哩", "com.autonavi.minimap": "高德地图",
    "com.baidu.netdisk": "百度网盘", "cn.wps.moffice_eng": "WPS Office",
    "com.zhihu.android": "知乎", "com.xingin.xhs": "小红书",
    "com.xunmeng.pinduoduo": "拼多多", "com.sankuai.meituan": "美团",
    "ctrip.android.view": "携程旅行", "com.eg.android.AlipayGphone": "支付宝",
    "com.ss.android.article.news": "今日头条", "com.quark.browser": "夸克浏览器",
    "com.tencent.mtt": "QQ浏览器", "com.UCMobile": "UC浏览器",
    "com.taobao.idlefish": "闲鱼", "com.netease.cloudmusic": "网易云音乐",
    "com.tencent.qqmusic": "QQ音乐", "com.kugou.android": "酷狗音乐",
    "com.suning.mobile.ebuy": "苏宁易购", "com.smzdm.client.android": "什么值得买",
    "com.xiachufang": "下厨房", "com.didi.oil": "滴滴加油",
    "com.sdu.didi.psnger": "滴滴出行", "com.heytap.headset": "耳机助手",
    "com.tencent.hunyuan.app.chat": "腾讯元宝", "com.deepseek.chat": "DeepSeek",
    "com.moonshot.kimichat": "Kimi", "com.aliyun.tongyi": "通义千问",
    "com.microsoft.emmx": "Edge 浏览器", "com.twitter.android": "X",
    "org.telegram.messenger": "Telegram", "com.coolapk.market": "酷安",
    "com.apkpure.aegon": "APKPure", "bin.mt.plus": "MT管理器",
    "com.absinthe.libchecker": "LibChecker", "mark.via": "Via 浏览器",
    "com.quark.browser": "夸克浏览器", "com.cctv.yangshipin.app.androidp": "央视频",
    "com.cmb.pb": "招商银行", "com.chinamworld.main": "建设银行",
    "com.icbc": "工商银行", "com.unionpay": "云闪付",
    "com.jd.jrapp": "京东金融", "com.tencent.wework": "企业微信",
    "com.tencent.workbuddy.app": "WorkBuddy", "com.tencent.ima": "ima",
    "com.baidu.tieba": "百度贴吧", "com.cubic.autohome": "汽车之家",
    "com.jin10": "金十数据", "com.xueqiu.android": "雪球",
    "com.huawei.health": "华为运动健康", "com.mi.health": "小米运动健康",
    "com.xiaomi.smarthome": "米家", "com.roborock.smart": "米家机器人",
    "com.ninebot.ninebot": "九号出行", "com.twitter.android": "X",
}

TEXT_PATTERNS = [
    "^\\s*跳过(\\s*\\d+\\s*[sS秒])?\\s*$",
    "^\\s*跳过广告\\s*$",
    "跳过\\s*\\d+\\s*[sS秒]",
    "^\\s*关闭广告\\s*$",
    "^\\s*[sS]kip\\s*(ad|ads)?\\s*\\d*\\s*$",
    "\\d+\\s*[sS秒]\\s*后跳过",
]
DESC_PATTERNS = ["跳过广告", "关闭广告", "skip ad", "跳过"]
ID_PATTERNS = ["skip", "btn_skip", "close_ad", "ad_close", "jump"]


def run(args):
    p = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if p.returncode != 0:
        return ""
    return p.stdout.decode("utf-8", "replace")


def main():
    raw = run([ADB, "shell", "pm", "list", "packages", "-3", "-f"])
    packages = []
    for line in raw.splitlines():
        line = line.strip()
        if not line.startswith("package:"):
            continue
        body = line[len("package:"):]
        if "=" in body:
            pkg = body.rsplit("=", 1)[1].strip()
        else:
            pkg = body.strip()
        if pkg and pkg != SELF and pkg not in packages:
            packages.append(pkg)

    # 补齐带桌面启动入口的系统应用；-3 清单只包含用户安装的第三方应用。
    launcher_output = run([
        ADB, "shell", "cmd", "package", "query-activities", "--brief",
        "-a", "android.intent.action.MAIN",
        "-c", "android.intent.category.LAUNCHER",
    ])
    for line in launcher_output.splitlines():
        line = line.strip()
        if "/" not in line or line.startswith("priority="):
            continue
        pkg = line.split("/", 1)[0].strip()
        if pkg and pkg != SELF and pkg not in packages:
            packages.append(pkg)
    packages.sort()

    rules = []
    for pkg in packages:
        safe_id = "dev_" + re.sub(r"[^A-Za-z0-9]", "_", pkg)
        rule = {
            "id": safe_id,
            "name": NAMES.get(pkg, pkg),
            "enabled": True,
            "priority": 90,
            "packages": [pkg],
            # 开屏广告常由独立 Splash/广告 Activity 展示，按包名匹配避免漏掉。
            "activities": [],
            "minDwellMs": 0,
            "maxClicks": 2,
            "generic": False,
            "selectors": [{
                "id": "instant-skip",
                "textPatterns": TEXT_PATTERNS,
                "descPatterns": DESC_PATTERNS,
                "resourceIdPatterns": ID_PATTERNS,
                "classPatterns": [],
                "regions": ["ANY"],
                "maxWidthRatio": 0.45,
                "maxHeightRatio": 0.22,
                "score": 90,
            }],
        }
        rules.append(rule)

    doc = {
        "schemaVersion": 1,
        "generatedAt": datetime.date.today().isoformat(),
        "source": "本机用户应用与可启动系统应用扫描（adb 只读，无网络）",
        "note": "每个扫描到的应用一条本地规则；按包名匹配，避免广告 Splash Activity 与启动 Activity 不同造成漏跳。",
        "rules": rules,
    }
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with io.open(OUT, "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("packages=%d rules=%d out=%s" % (len(packages), len(rules), OUT))
    for r in rules[:8]:
        print("  %-42s %s" % (r["id"], r["name"]))


if __name__ == "__main__":
    main()
