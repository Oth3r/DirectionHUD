# JiuJiuCoordinates 1.8.4.3+26.2

基于 Oth3r/DirectionHUD 50a912d，保留上游许可及作者信息。当前分支交付 Paper / Folia 26.2 版，仅使用 common 和 paper 模块，非 Fabric 构建。本地提交 c2c4029 为本分支的通用修复基线。

使用 JDK 25。在工程根目录执行下列 PowerShell 命令。源码交付 ZIP 已附编译所需的原版 OtterLib，GitHub 仓库需先下载。

```powershell
New-Item -ItemType Directory -Force paper26/libs | Out-Null
if (!(Test-Path paper26/libs/OtterLib.jar)) {
    Invoke-WebRequest 'https://cdn.modrinth.com/data/zVVpzurY/versions/3UwHuXqT/paper-0.4.0.0%2B26.2-paper-all.jar' -OutFile paper26/libs/OtterLib.jar
}
if ((Get-FileHash paper26/libs/OtterLib.jar -Algorithm SHA512).Hash -ne 'e8e1da51b5984de5657dfe173c93586c94772383d842bf315fc3119b0005c11b52b84c2a34a519cc709dde567f92add750c3b497b482b47c80a95d047a4ac9c3') { throw 'OtterLib checksum mismatch' }
.\gradlew.bat -p paper26 clean build
```

输出 paper26/build/libs/JiuJiuCoordinates.jar。Gradle 首次构建需要联网获取 Paper API 与依赖。命令 /jjcoor，原 directionhud.* 权限及通信频道保持兼容。
