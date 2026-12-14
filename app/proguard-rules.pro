# DataStore 底层用 protobuf，靠反射按字段名访问生成类的字段（如 PreferencesProto$Value.value_）。
# AGP 的 optimization.packageScope 全程序优化会绕过库自带的 consumer rules，
# 把 value_ 重命名成 f，导致运行时 "Field value_ for ... not found" 崩溃
# （2026-12-02 真机识别导课读写 DataStore 时复现）。
# 这些 protobuf 生成类保持字段名不混淆。
-keep class androidx.datastore.preferences.PreferencesProto$** { *; }
-keep class androidx.datastore.preferences.protobuf.** { *; }

# 崩溃日志要能还原到「哪个文件第几行」。
# R8 默认会把 SourceFile / LineNumberTable 这两条调试属性裁掉，并把源文件名重命名——
# 结果 mapping.txt 只能还原出重命名后的类名，栈帧里没有行号，等于半张地图。
# 保留之后：app/build/outputs/mapping/release/mapping.txt + 这两个属性 = 可读的堆栈。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
