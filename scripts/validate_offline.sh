#!/usr/bin/env bash
# 离线工程静态校验：数据格式、权限声明、联网 API、规则数量。
# 用法：bash scripts/validate_offline.sh
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT" || exit 1

FAILED=0
check() {
  if [ "$1" -eq 0 ]; then
    echo "[PASS] $2"
  else
    echo "[FAIL] $2"
    FAILED=1
  fi
}

echo "== 1. 内置规则 JSON =="
python - <<'PY'
import io, json, sys
path = 'app/src/main/assets/rules/builtin_rules.json'
with io.open(path, encoding='utf-8') as f:
    data = json.load(f)
assert data.get('schemaVersion') == 1, 'schemaVersion must be 1'
rules = data.get('rules', [])
assert len(rules) >= 20, 'builtin rules too few'
assert any(r.get('generic') for r in rules), 'missing generic fallback rule'
for r in rules:
    assert r.get('id') and r.get('packages'), 'rule missing id or packages'
    assert r.get('selectors'), 'rule missing selectors'
print('rules=%d, globals_block_patterns=%d' % (len(rules), len(data['globals']['blockTextPatterns'])))
PY
check $? "内置规则 JSON 合法且包含通用回退规则"

echo "== 1b. 设备应用规则 JSON =="
python - <<'PY'
import io, json
with io.open('app/src/main/assets/rules/builtin_rules.json', encoding='utf-8') as f:
    base = json.load(f)
with io.open('app/src/main/assets/rules/device_rules.json', encoding='utf-8') as f:
    device = json.load(f)
assert device.get('schemaVersion') == 1, 'device schemaVersion must be 1'
rules = device.get('rules', [])
assert rules, 'device rules empty'
for r in rules:
    assert r.get('id', '').startswith('dev_'), 'bad device rule id: ' + r.get('id', '')
    assert r.get('packages') and r.get('selectors'), 'incomplete device rule: ' + r.get('id', '')
    assert r.get('minDwellMs') == 0, 'device rule must be instant: ' + r.get('id', '')
print('device rules=%d, total=%d' % (len(rules), len(rules) + len(base['rules'])))
PY
check $? "设备规则 JSON 合法且全部为发现即点规则"

echo "== 2. 权限声明 =="
# 只匹配真正的 XML 声明行；注释中的说明文字不算声明。
grep -R -n -E "^[[:space:]]*<uses-permission" app/src/main >/dev/null 2>&1
check $((1 - $?)) "Manifest 未声明任何 uses-permission"

echo "== 3. 联网/设备敏感 API =="
grep -R -n -E "java\.net|HttpURLConnection|OkHttpClient|Socket\(|new URL\(|WebView|loadUrl\(|ConnectivityManager|WifiManager|TelephonyManager|LocationManager|BluetoothAdapter" app/src/main >/dev/null 2>&1
check $((1 - $?)) "主源码未出现联网或敏感硬件 API"

echo "== 4. 源码中的绝对 URL =="
# Android XML 的 xmlns:android 命名空间是固定值，不属于网络地址。
URLS="$(grep -R -n -E "https?://" app/src/main 2>/dev/null | grep -v "xmlns:android" || true)"
if [ -n "$URLS" ]; then
  echo "$URLS"
  check 1 "主源码未硬编码网络地址"
else
  check 0 "主源码未硬编码网络地址"
fi

echo "== 5. 可选单元测试 =="
if command -v java >/dev/null 2>&1 && [ -f gradlew ]; then
  bash ./gradlew test --offline
  check $? "Gradle JVM 单元测试"
else
  echo "[SKIP] 未检测到 Java 或未生成 Gradle Wrapper；请在 Android Studio 中执行 gradlew test"
fi

if [ "$FAILED" -ne 0 ]; then
  echo "校验未通过"
  exit 1
fi
echo "全部静态校验通过（运行时仍需安装到设备验证）"
