# 规则模型通过反射之外的直接字段访问使用，无需 keep 规则。
# 若后续开启混淆，请保留内置规则资产文件名。
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
