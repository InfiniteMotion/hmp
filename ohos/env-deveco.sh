# ── DevEco Studio / HarmonyOS SDK（装在外部磁盘 /Volumes/F）──
# SDK: HarmonyOS 26.0.1 Release (version 26.0.1.130, apiVersion 26)
#
# 追加于 2026-12-05。撤销方式：删除 ~/.zshrc 末尾本段，
# 或恢复 ~/.zshrc.bak-before-deveco。
#
# 路径实测（2026-12-05）：
#   DevEco 根   /Volumes/F/Applications/DevEco-Studio.app
#   SDK 根      Contents/sdk            （下有 default/{hms,openharmony,sdk-pkg.json}）
#   NDK         Contents/sdk/default/openharmony/native
#   hdc         Contents/sdk/default/openharmony/toolchains/hdc
#   hvigorw     Contents/tools/hvigor/bin/hvigorw
#   ohpm        Contents/tools/ohpm/bin/ohpm

export DEVECO_SDK_HOME="/Volumes/F/Applications/DevEco-Studio.app/Contents/sdk"
export OHOS_NDK_HOME="$DEVECO_SDK_HOME/default/openharmony/native"

# hdc（设备调试 / 推包）
export PATH="$DEVECO_SDK_HOME/default/openharmony/toolchains:$PATH"
# hvigorw（DevEco 构建）/ ohpm（包管理）
export PATH="/Volumes/F/Applications/DevEco-Studio.app/Contents/tools/hvigor/bin:$PATH"
export PATH="/Volumes/F/Applications/DevEco-Studio.app/Contents/tools/ohpm/bin:$PATH"
