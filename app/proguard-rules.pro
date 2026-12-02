# DataStore 底层用 protobuf，靠反射按字段名访问生成类的字段（如 PreferencesProto$Value.value_）。
# AGP 的 optimization.packageScope 全程序优化会绕过库自带的 consumer rules，
# 把 value_ 重命名成 f，导致运行时 "Field value_ for ... not found" 崩溃
# （2026-12-02 真机识别导课读写 DataStore 时复现）。
# 这些 protobuf 生成类保持字段名不混淆。
-keep class androidx.datastore.preferences.PreferencesProto$** { *; }
-keep class androidx.datastore.preferences.protobuf.** { *; }
